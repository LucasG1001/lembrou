package tech.gomeslab.lembrou.feature.calendar.domain

import tech.gomeslab.lembrou.feature.reminder.domain.Reminder
import tech.gomeslab.lembrou.feature.reminder.domain.nextAfter
import tech.gomeslab.lembrou.feature.reminder.domain.ringsAt
import java.time.LocalDate
import java.time.LocalDateTime

/** As vezes do lembrete que caem no período. A atual vale pelo horário adiado; as seguintes, pela série. */
fun Reminder.momentsBetween(from: LocalDate, to: LocalDate): List<LocalDateTime> {
    val after = maxOf(ringsAt, dueAt, from.atStartOfDay().minusNanos(1))
    val later = generateSequence(nextAfter(after)) { nextAfter(it) }.takeWhile { it.toLocalDate() <= to }
    return listOf(ringsAt).filter { it.toLocalDate() in from..to } + later
}
