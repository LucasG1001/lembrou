package tech.gomeslab.lembrou.feature.reminder.domain

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

private val WEEKDAYS = listOf("segunda", "terça", "quarta", "quinta", "sexta", "sábado", "domingo")
private val MONTHS = listOf(
    "janeiro", "fevereiro", "março", "abril", "maio", "junho",
    "julho", "agosto", "setembro", "outubro", "novembro", "dezembro",
)

val DayOfWeek.text: String get() = WEEKDAYS[value - 1]
private val DayOfWeek.masculine: Boolean get() = this >= DayOfWeek.SATURDAY

fun String.capitalized(): String = replaceFirstChar { it.titlecase() }

private fun List<String>.joined(): String = if (size < 2) joinToString() else dropLast(1).joinToString() + " e " + last()

fun LocalTime.text(): String = "%d:%02d".format(hour, minute)

/** "1º de janeiro". O ano só entra quando a data está longe o bastante para confundir. */
fun LocalDate.dayText(today: LocalDate): String {
    val day = if (dayOfMonth == 1) "1º" else "$dayOfMonth"
    val far = year != today.year && abs(ChronoUnit.DAYS.between(today, this)) > 60
    return "$day de ${MONTHS[monthValue - 1]}" + if (far) " de $year" else ""
}

/** "hoje", "amanhã", "ontem" ou "sexta, 1º de janeiro". */
fun LocalDate.text(today: LocalDate): String = when (this) {
    today -> "hoje"
    today.plusDays(1) -> "amanhã"
    today.minusDays(1) -> "ontem"
    else -> fullText(today)
}

fun LocalDate.fullText(today: LocalDate): String = "${dayOfWeek.text}, ${dayText(today)}"

fun YearMonth.text(): String = "${MONTHS[monthValue - 1]} de $year"

fun LocalDateTime.text(today: LocalDate): String = "${toLocalDate().text(today)}, ${toLocalTime().text()}"

fun plural(count: Long, one: String, many: String) = if (count == 1L) "1 $one" else "$count $many"

private fun span(from: LocalDateTime, to: LocalDateTime): String {
    val minutes = Duration.between(from, to).toMinutes()
    val days = ChronoUnit.DAYS.between(from.toLocalDate(), to.toLocalDate())
    return when {
        minutes < 60 -> "$minutes min"
        minutes < 24 * 60 -> plural(minutes / 60, "hora", "horas")
        else -> plural(days, "dia", "dias")
    }
}

/** "daqui a 3 dias" */
fun aheadText(at: LocalDateTime, now: LocalDateTime): String =
    if (Duration.between(now, at).toMinutes() < 1) "agora" else "daqui a ${span(now, at)}"

/** "era às 9:00" ou "era ontem, 9:00" */
fun wasText(at: LocalDateTime, today: LocalDate): String =
    if (at.toLocalDate() == today) "era ${if (at.hour == 1) "à" else "às"} ${at.toLocalTime().text()}" else "era ${at.text(today)}"

/** "era às 9:00, há 20 min" ou "era ontem, 9:00, há 14 horas" */
fun lateText(at: LocalDateTime, now: LocalDateTime): String =
    if (Duration.between(at, now).toMinutes() < 1) "agora" else "${wasText(at, now.toLocalDate())}, há ${span(at, now)}"

fun Repeat.text(start: LocalDate, today: LocalDate): String {
    val days = weekdays.ifEmpty { setOf(start.dayOfWeek) }.sorted()
    val names = days.map { it.text }.joined()
    val text = when (unit) {
        RepeatUnit.DAY -> if (every == 1) "todo dia" else "a cada $every dias"
        RepeatUnit.WEEK -> when {
            every > 1 -> "a cada $every semanas, ${if (days.first().masculine) "no" else "na"} $names"
            days.size == 7 -> "todo dia"
            days == DayOfWeek.entries.take(5) -> "de segunda a sexta"
            else -> "${if (days.first().masculine) "todo" else "toda"} $names"
        }
        RepeatUnit.MONTH -> (if (every == 1) "todo mês" else "a cada $every meses") + ", " + monthText(start)
        RepeatUnit.YEAR -> (if (every == 1) "todo ano" else "a cada $every anos") + ", em ${start.dayText(start)}"
    }
    return text + until?.let { ", até ${it.dayText(today)}" }.orEmpty()
}

fun Repeat.monthText(start: LocalDate): String {
    val weekday = start.dayOfWeek
    return when {
        monthDay == MonthDay.SAME_DAY -> "dia ${start.dayOfMonth}"
        monthDay == MonthDay.LAST_DAY -> "no último dia"
        monthDay == MonthDay.LAST_WEEKDAY || start.weekOrdinal > 4 ->
            if (weekday.masculine) "no último ${weekday.text}" else "na última ${weekday.text}"
        weekday.masculine -> "no ${start.weekOrdinal}º ${weekday.text}"
        else -> "na ${start.weekOrdinal}ª ${weekday.text}"
    }
}

fun earlyText(minutes: Int): String = when {
    minutes % (7 * 24 * 60) == 0 -> plural(minutes / (7L * 24 * 60), "semana", "semanas")
    minutes % (24 * 60) == 0 -> plural(minutes / (24L * 60), "dia", "dias")
    minutes % 60 == 0 -> plural(minutes / 60L, "hora", "horas")
    else -> "$minutes min"
} + " antes"

fun earlyText(minutes: List<Int>): String = minutes.sorted().map(::earlyText).joined()

fun DraftProblem.text(): String = when (this) {
    DraftProblem.NO_TITLE -> "Escreva o que você precisa lembrar."
    DraftProblem.NO_TIME -> "Escolha o dia e a hora."
    DraftProblem.PAST -> "Esse horário já passou. Escolha outro."
    DraftProblem.NEVER -> "A repetição termina antes da primeira vez. Mude a data final."
}
