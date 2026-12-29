package tech.gomeslab.lembrou

import org.junit.Assert.assertTrue
import org.junit.Test
import tech.gomeslab.lembrou.feature.alert.domain.AlertKind
import tech.gomeslab.lembrou.feature.alert.domain.AlertPrefs
import tech.gomeslab.lembrou.feature.alert.domain.afterQuiet
import tech.gomeslab.lembrou.feature.alert.domain.planRound
import tech.gomeslab.lembrou.feature.reminder.domain.Draft
import tech.gomeslab.lembrou.feature.reminder.domain.Reminder
import tech.gomeslab.lembrou.feature.reminder.domain.Repeat
import tech.gomeslab.lembrou.feature.reminder.domain.RepeatUnit
import tech.gomeslab.lembrou.feature.reminder.domain.advance
import tech.gomeslab.lembrou.feature.reminder.domain.problem
import tech.gomeslab.lembrou.feature.reminder.domain.ringsAt
import tech.gomeslab.lembrou.feature.reminder.domain.snooze
import tech.gomeslab.lembrou.feature.reminder.domain.toDraft
import tech.gomeslab.lembrou.feature.reminder.domain.toReminder
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.stream.IntStream
import kotlin.random.Random

/**
 * Semanas de uso ao acaso. O tempo só anda até o próximo alarme armado ou até a pessoa mexer em algo: se uma
 * rodada esquecesse de armar o seguinte, o lembrete se perderia aqui também.
 */
class AlertSimulationTest {
    private data class Occasion(val id: Long, val due: LocalDateTime, val snoozed: LocalDateTime?)

    /** O que já tocou nesta vez do lembrete. */
    private data class Heard(val early: MutableList<Instant> = mutableListOf(), var due: Instant? = null, var last: Instant? = null)

    private class Phone(private val seed: Int) {
        private val random = Random(seed)
        private val prefs = AlertPrefs(listOf(5, 10, 15, 30, 60).random(random), quietOn = random.nextInt(4) > 0)
        private var now = instant("2026-12-20T10:00")
        private val local get() = LocalDateTime.ofInstant(now, SP)
        private val open = mutableMapOf<Long, Reminder>()
        private val since = mutableMapOf<Occasion, Instant>()
        private val history = mutableMapOf<Occasion, Heard>()
        private val off = mutableListOf<ClosedRange<Instant>>()
        private var next: Instant? = null
        private var lastId = 0L
        val counts = mutableMapOf<AlertKind, Int>()

        private val Reminder.occasion get() = Occasion(id, dueAt, snoozedUntil)
        private val Reminder.ring get() = ringsAt.atZone(SP).toInstant()
        /** Desligado na hora, o aviso sai quando o celular volta. */
        private fun reachable(at: Instant) = off.firstOrNull { at in it }?.endInclusive ?: at

        /** Repetição só toca com o celular ligado e fora da pausa da noite. */
        private fun audible(at: Instant): Instant {
            val later = reachable(prefs.afterQuiet(at, SP))
            return if (later == at) at else audible(later)
        }

        private fun must(ok: Boolean, problem: () -> String) = assertTrue("celular $seed, $local: ${problem()}", ok)

        private fun put(reminder: Reminder) {
            if (reminder.completedAt != null) { open -= reminder.id; return }
            open[reminder.id] = reminder
            since[reminder.occasion] = now
        }

        /** O mesmo que `AlertSync` faz com o banco. */
        private fun sync() {
            open.replaceAll { _, it -> it.copy(handledAt = minOf(it.handledAt, now.toEpochMilli())) }
            val round = planRound(open.values.toList(), now, prefs, SP)
            round.alerts.forEach {
                hear(it.reminder, it.kind)
                counts.merge(it.kind, 1, Int::plus)
                open[it.reminder.id] = it.reminder.copy(handledAt = now.toEpochMilli())
            }
            next = listOfNotNull(round.nextNew, round.nextNag).minOrNull()
            must(next?.let { it > now } != false) { "o próximo alarme já passou: $next" }
            open.values.forEach(::check)
        }

        /** Cada toque é conferido na hora em que toca. */
        private fun hear(reminder: Reminder, kind: AlertKind) {
            val heard = history.getOrPut(reminder.occasion, ::Heard)
            fun fail(problem: String) = { "$problem. $reminder, $heard" }
            if (kind == AlertKind.EARLY) {
                must(now < reminder.ring, fail("antecipado depois da hora"))
                heard.early += now
                return
            }
            val last = heard.last
            if (kind == AlertKind.DUE) {
                must(last == null, fail("tocou duas vezes como novo"))
                must(now in reminder.ring..reachable(reminder.ring) + DELAY, fail("tocou fora da hora"))
                heard.due = now
            } else {
                must(last != null, fail("repetiu sem ter tocado na hora"))
                must(Duration.between(last, now) >= Duration.ofSeconds(prefs.nagMinutes * 30L), fail("repetiu cedo demais"))
                must(prefs.afterQuiet(now, SP) == now, fail("repetiu na pausa da noite"))
            }
            heard.last = now
        }

        private fun check(reminder: Reminder) {
            val heard = history[reminder.occasion] ?: Heard()
            fun fail(problem: String) = { "$problem. $reminder, $heard" }
            val last = heard.last
            if (reminder.ring > now) {
                must(last == null, fail("tocou antes da hora"))
                checkEarly(reminder, heard.early)
            } else {
                must(last != null && heard.due != null, fail("venceu e não tocou"))
                // Repetição das 21:59 entregue às 22:00 já caiu na pausa e fica para a manhã.
                must(now <= audible(last!!.plusSeconds(prefs.nagMinutes * 60L) + DELAY) + DELAY, fail("parou de cobrar"))
            }
        }

        private fun checkEarly(reminder: Reminder, rang: List<Instant>) {
            val times = if (reminder.snoozedUntil != null) emptyList() else reminder.early.map { reminder.ring.minusSeconds(it * 60L) }
            must(rang.size <= times.count { it <= now }) { "antecipado a mais: $reminder, $rang" }
            times.filter { it > since.getValue(reminder.occasion) && it <= now && reachable(it) == it }.forEach { time ->
                must(rang.any { it in time..time + DELAY }) { "antecipado perdido: $reminder, $rang" }
            }
        }

        private fun act() {
            val chosen = open.values.randomOrNull(random)
            when (random.nextInt(100)) {
                in 0..<40 -> if (open.size < 12) create()
                in 40..<65 -> chosen?.let { put(it.advance(local, now.toEpochMilli())) }
                in 65..<78 -> chosen?.let { put(it.snooze(local.truncatedTo(ChronoUnit.MINUTES).plusMinutes(listOf(30L, 60L, 180L).random(random)), now.toEpochMilli())) }
                in 78..<83 -> chosen?.let { open -= it.id }
                in 83..<90 -> chosen?.let { put(it.toDraft().copy(title = "Outro nome").toReminder(local, now.toEpochMilli(), it)) }
                in 90..<94 -> {
                    val from = now
                    now = now.plus(Duration.ofMinutes(random.nextLong(5, 20 * 60)))
                    off += from..now
                }
            }
        }

        private fun create() {
            val at = local.plusMinutes(random.nextLong(1, 3 * 24 * 60)).truncatedTo(ChronoUnit.MINUTES)
            val repeat = listOf(
                null, null, null, Repeat(RepeatUnit.DAY), Repeat(RepeatUnit.DAY, 2, until = at.toLocalDate().plusDays(5)),
                Repeat(RepeatUnit.WEEK, weekdays = DayOfWeek.entries.filter { random.nextBoolean() }.toSet()), Repeat(RepeatUnit.MONTH),
            ).random(random)
            val draft = Draft("Lembrete", date = at.toLocalDate(), time = at.toLocalTime(), repeat = repeat, early = listOf(10, 30, 60, 1440).filter { random.nextInt(3) == 0 })
            if (draft.problem(local) == null) put(draft.toReminder(local, now.toEpochMilli()).copy(id = ++lastId))
        }

        fun live(days: Long) {
            val end = now.plus(Duration.ofDays(days))
            var touch = now
            while (now < end) {
                val alarm = next
                if (alarm != null && alarm <= touch) {
                    now = alarm.plusSeconds(random.nextLong(DELAY.seconds))
                } else {
                    now = maxOf(now, touch)
                    act()
                    touch = now.plusSeconds(random.nextLong(60, 7 * 3600))
                }
                sync()
            }
        }

        private companion object {
            /** Atraso de um alarme entregue pelo Android. */
            val DELAY: Duration = Duration.ofSeconds(20)
        }
    }

    @Test(timeout = 60_000)
    fun `nenhum lembrete se perde em semanas de uso`() {
        val phones = IntStream.range(0, 100).parallel().mapToObj { Phone(it).apply { live(21) }.counts }.toList()
        val total = AlertKind.entries.associateWith { kind -> phones.sumOf { it[kind] ?: 0 } }
        assertTrue("Poucos avisos para provar algo: $total", total.values.all { it > 1_000 })
    }
}
