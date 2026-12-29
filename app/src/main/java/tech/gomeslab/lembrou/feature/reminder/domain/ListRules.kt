@file:UseSerializers(LocalTimeSerializer::class)

package tech.gomeslab.lembrou.feature.reminder.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import tech.gomeslab.lembrou.core.data.LocalTimeSerializer
import tech.gomeslab.lembrou.feature.calendar.domain.Holiday
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

enum class Section { LATE, TODAY, TOMORROW, WEEK, LATER }

/** Uma linha da lista. */
sealed interface ListItem {
    data class Note(val reminder: Reminder) : ListItem
    data class DayOff(val holiday: Holiday) : ListItem
}

private fun LocalDate.section(today: LocalDate): Section = when {
    this == today -> Section.TODAY
    this == today.plusDays(1) -> Section.TOMORROW
    this <= today.plusDays(7) -> Section.WEEK
    else -> Section.LATER
}

/** Só as seções que têm algo, na ordem da tela. O feriado abre o dia dele. */
fun sections(reminders: List<Reminder>, holidays: List<Holiday>, now: LocalDateTime): Map<Section, List<ListItem>> {
    val today = now.toLocalDate()
    val off = holidays.map { Triple(it.date.section(today), it.date.atStartOfDay(), ListItem.DayOff(it)) }
    val notes = reminders.sortedBy { it.id }.map { Triple(if (it.isLate(now)) Section.LATE else it.ringsAt.toLocalDate().section(today), it.ringsAt, ListItem.Note(it)) }
    return (off + notes).sortedBy { it.second }.groupBy({ it.first }, { it.third }).toSortedMap()
}

/** O que "cedo", "à tarde" e "à noite" querem dizer para a pessoa. */
@Serializable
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

/** Com um dia mais adiante já escolhido, os botões trocam só a hora dele. */
fun createOptions(now: LocalDateTime, times: DayTimes, day: LocalDate? = null): List<TimeOption> =
    if (day != null && day > now.toLocalDate().plusDays(1)) listOf(
        TimeOption("Cedo", day.atTime(times.morning)), TimeOption("À tarde", day.atTime(times.afternoon)), TimeOption("À noite", day.atTime(times.evening)),
    )
    else listOf(TimeOption("Em 1 hora", now.minute().plusHours(1))) + dayOptions(now, times)

fun snoozeOptions(now: LocalDateTime, times: DayTimes): List<TimeOption> = listOf(
    TimeOption("30 min", now.minute().plusMinutes(30)),
    TimeOption("1 hora", now.minute().plusHours(1)),
    TimeOption("3 horas", now.minute().plusHours(3)),
) + dayOptions(now, times).filter { it.label != "Hoje à tarde" }
