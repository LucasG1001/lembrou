@file:UseSerializers(LocalTimeSerializer::class)

package tech.gomeslab.lembrou.feature.alert.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import tech.gomeslab.lembrou.core.data.LocalTimeSerializer
import tech.gomeslab.lembrou.feature.calendar.domain.Holiday
import tech.gomeslab.lembrou.feature.calendar.domain.holidaysBetween
import tech.gomeslab.lembrou.feature.reminder.domain.Reminder
import tech.gomeslab.lembrou.feature.reminder.domain.ringsAt
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

@Serializable
data class AlertPrefs(
    val nagMinutes: Int = 10,
    val quietOn: Boolean = true,
    val quietStart: LocalTime = LocalTime.of(22, 0),
    val quietEnd: LocalTime = LocalTime.of(7, 0),
)

/** EARLY: antecipado, toca uma vez. DUE: chegou a hora. NAG: ninguém respondeu ainda. */
enum class AlertKind { EARLY, DUE, NAG }

/** `at` é quando devia tocar; comparado com agora, dá o atraso. */
data class Alert(val reminder: Reminder, val kind: AlertKind, val at: Instant)

/**
 * O que toca agora e quando acordar de novo. Avisos novos e repetições têm alarmes separados: um atraso
 * na repetição, que é o alarme menos garantido, não pode segurar o próximo lembrete.
 */
data class Round(val alerts: List<Alert>, val nextNew: Instant?, val nextNag: Instant?)

private data class Next(val at: Instant, val kind: AlertKind)

/** A pausa da noite segura só as repetições. */
fun AlertPrefs.afterQuiet(at: Instant, zone: ZoneId): Instant {
    if (!quietOn || quietStart == quietEnd) return at
    val local = at.atZone(zone)
    val time = local.toLocalTime()
    val overnight = quietStart > quietEnd
    val quiet = if (overnight) time >= quietStart || time < quietEnd else time >= quietStart && time < quietEnd
    if (!quiet) return at
    val day = if (overnight && time >= quietStart) local.toLocalDate().plusDays(1) else local.toLocalDate()
    return day.atTime(quietEnd).atZone(zone).toInstant()
}

private fun Reminder.next(handled: Instant, now: Instant, prefs: AlertPrefs, zone: ZoneId): Next {
    val ring = ringsAt.atZone(zone).toInstant()
    if (ring <= handled) {
        val nag = prefs.afterQuiet(handled.plusSeconds(prefs.nagMinutes * 60L), zone)
        val awake = prefs.afterQuiet(now, zone)
        // Venceu com o celular desligado e ele voltou de madrugada: também espera a manhã.
        return Next(if (nag <= now && awake > now) awake else nag, AlertKind.NAG)
    }
    val early = if (snoozedUntil != null) null else early.map { ring.minusSeconds(it * 60L) }.filter { it > handled }.minOrNull()
    return if (early != null && early < ring) Next(early, AlertKind.EARLY) else Next(ring, AlertKind.DUE)
}

fun planRound(reminders: List<Reminder>, now: Instant, prefs: AlertPrefs, zone: ZoneId): Round {
    val open = reminders.filter { it.completedAt == null }
    // Relógio atrasado pela pessoa: o que foi tratado "no futuro" conta como tratado agora.
    val next = open.associateWith { it.next(minOf(Instant.ofEpochMilli(it.handledAt), now), now, prefs, zone) }
    val sounding = next.values.any { it.at <= now }
    // Com o som já tocando, a repetição que viria logo depois entra na mesma rodada, para não tocar picado.
    val soon = if (sounding && prefs.afterQuiet(now, zone) == now) now.plusSeconds(prefs.nagMinutes * 30L) else now

    val alerts = next.mapNotNull { (reminder, step) ->
        val ring = reminder.ringsAt.atZone(zone).toInstant()
        when {
            step.kind == AlertKind.NAG -> Alert(reminder, AlertKind.NAG, step.at).takeIf { step.at <= soon }
            step.at > now -> null
            // Celular desligado durante o antecipado e a hora: só interessa que já venceu.
            ring <= now -> Alert(reminder, AlertKind.DUE, ring)
            else -> Alert(reminder, step.kind, step.at)
        }
    }
    val sounded = alerts.map { it.reminder }.toSet()
    val after = open.map { if (it in sounded) it.next(now, now, prefs, zone) else next.getValue(it) }
    return Round(
        alerts.sortedBy { it.reminder.ringsAt },
        after.filter { it.kind != AlertKind.NAG }.minOfOrNull { it.at },
        after.filter { it.kind == AlertKind.NAG }.minOfOrNull { it.at },
    )
}

/** O feriado a avisar agora e quando avisar do seguinte. */
data class HolidayRound(val alert: Holiday?, val next: LocalDateTime?)

/** Um aviso por feriado, na véspera. Celular desligado na véspera ainda avisa no próprio dia. */
fun planHoliday(now: LocalDateTime, told: LocalDate?, time: LocalTime): HolidayRound {
    val today = now.toLocalDate()
    val ahead = holidaysBetween(today, today.plusYears(1)).filter { told == null || it.date > told }.distinctBy { it.date }
    fun Holiday.notice() = date.minusDays(1).atTime(time)
    val alert = ahead.firstOrNull()?.takeIf { it.notice() <= now }
    return HolidayRound(alert, ahead.firstOrNull { it != alert }?.notice())
}
