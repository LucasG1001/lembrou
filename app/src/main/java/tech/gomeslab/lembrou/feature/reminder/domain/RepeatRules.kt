package tech.gomeslab.lembrou.feature.reminder.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** 1 a 5: a posição do dia da semana dentro do mês. */
val LocalDate.weekOrdinal: Int get() = (dayOfMonth - 1) / 7 + 1

/** Primeira data que obedece à regra em `from` ou depois. O intervalo só passa a contar dela em diante. */
fun Repeat.firstDate(from: LocalDate): LocalDate? = copy(every = 1).dateOnOrAfter(from, from)

/** Primeira data da série em `from` ou depois, ou null se a série já terminou. */
fun Repeat.dateOnOrAfter(start: LocalDate, from: LocalDate): LocalDate? {
    val target = maxOf(start, from)
    val date = when (unit) {
        RepeatUnit.DAY -> {
            val days = ChronoUnit.DAYS.between(start, target)
            start.plusDays((days + every - 1) / every * every)
        }
        RepeatUnit.WEEK -> {
            val monday = start.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val days = weekdays.ifEmpty { setOf(start.dayOfWeek) }.sorted()
            firstOf(target, ChronoUnit.WEEKS.between(monday, target)) { step ->
                days.map { monday.plusWeeks(step).plusDays(it.value - 1L) }
            }
        }
        RepeatUnit.MONTH -> {
            val month = YearMonth.from(start)
            firstOf(target, ChronoUnit.MONTHS.between(month, YearMonth.from(target))) { step ->
                listOf(dayIn(month.plusMonths(step), start))
            }
        }
        RepeatUnit.YEAR -> firstOf(target, (target.year - start.year).toLong()) { step -> listOf(start.plusYears(step)) }
    }
    return date.takeIf { until == null || it <= until }
}

private inline fun Repeat.firstOf(target: LocalDate, elapsed: Long, dates: (step: Long) -> List<LocalDate>): LocalDate {
    var step = elapsed / every * every
    while (true) {
        dates(step).firstOrNull { it >= target }?.let { return it }
        step += every
    }
}

private fun Repeat.dayIn(month: YearMonth, start: LocalDate): LocalDate = when {
    monthDay == MonthDay.SAME_DAY -> month.atDay(minOf(start.dayOfMonth, month.lengthOfMonth()))
    monthDay == MonthDay.LAST_DAY -> month.atEndOfMonth()
    // Quinta posição não existe em todo mês, então vale como a última.
    monthDay == MonthDay.LAST_WEEKDAY || start.weekOrdinal > 4 ->
        month.atDay(1).with(TemporalAdjusters.lastInMonth(start.dayOfWeek))
    else -> month.atDay(1).with(TemporalAdjusters.dayOfWeekInMonth(start.weekOrdinal, start.dayOfWeek))
}

/** Próxima vez depois de `moment`, ou null quando não há outra. */
fun Reminder.nextAfter(moment: LocalDateTime): LocalDateTime? {
    val time = start.toLocalTime()
    val from = moment.toLocalDate().let { if (moment.toLocalTime() < time) it else it.plusDays(1) }
    return repeat?.dateOnOrAfter(start.toLocalDate(), from)?.atTime(time)
}
