package tech.gomeslab.lembrou.feature.reminder.domain

import java.time.LocalDateTime
import java.time.LocalTime

enum class Section { LATE, TODAY, TOMORROW, WEEK, LATER }

fun Reminder.section(now: LocalDateTime): Section {
    val today = now.toLocalDate()
    val day = ringsAt.toLocalDate()
    return when {
        isLate(now) -> Section.LATE
        day == today -> Section.TODAY
        day == today.plusDays(1) -> Section.TOMORROW
        day <= today.plusDays(7) -> Section.WEEK
        else -> Section.LATER
    }
}

/** Só as seções que têm algo, na ordem da tela. */
fun sections(reminders: List<Reminder>, now: LocalDateTime): Map<Section, List<Reminder>> =
    reminders.sortedWith(compareBy({ it.ringsAt }, { it.id })).groupBy { it.section(now) }.toSortedMap()

/** O que "cedo", "à tarde" e "à noite" querem dizer para a pessoa. */
data class DayTimes(
    val morning: LocalTime = LocalTime.of(8, 0),
    val afternoon: LocalTime = LocalTime.of(14, 0),
    val evening: LocalTime = LocalTime.of(20, 0),
)

data class TimeOption(val label: String, val at: LocalDateTime)

private fun LocalDateTime.minute(): LocalDateTime = withSecond(0).withNano(0)

private fun dayOptions(now: LocalDateTime, times: DayTimes): List<TimeOption> {
    val today = now.toLocalDate()
    return listOf(
        // De madrugada, "amanhã cedo" seria só no outro dia: quem ainda não dormiu quer dizer hoje.
        TimeOption("Hoje cedo", today.atTime(times.morning)),
        TimeOption("Hoje à tarde", today.atTime(times.afternoon)),
        TimeOption("Hoje à noite", today.atTime(times.evening)),
        TimeOption("Amanhã cedo", today.plusDays(1).atTime(times.morning)),
    ).filter { it.at > now }
}

fun createOptions(now: LocalDateTime, times: DayTimes): List<TimeOption> =
    listOf(TimeOption("Em 1 hora", now.minute().plusHours(1))) + dayOptions(now, times)

fun snoozeOptions(now: LocalDateTime, times: DayTimes): List<TimeOption> = listOf(
    TimeOption("30 min", now.minute().plusMinutes(30)),
    TimeOption("1 hora", now.minute().plusHours(1)),
    TimeOption("3 horas", now.minute().plusHours(3)),
) + dayOptions(now, times).filter { it.label != "Hoje à tarde" }
