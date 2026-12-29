package tech.gomeslab.lembrou

import org.junit.Assert.assertEquals
import org.junit.Test
import tech.gomeslab.lembrou.feature.reminder.domain.MonthDay
import tech.gomeslab.lembrou.feature.reminder.domain.Repeat
import tech.gomeslab.lembrou.feature.reminder.domain.RepeatUnit
import tech.gomeslab.lembrou.feature.reminder.domain.aheadText
import tech.gomeslab.lembrou.feature.reminder.domain.earlyText
import tech.gomeslab.lembrou.feature.reminder.domain.lateText
import tech.gomeslab.lembrou.feature.reminder.domain.text
import java.time.DayOfWeek
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.WEDNESDAY

class ReminderTextTest {
    private val today = day("2026-12-29")
    private val now = at("2026-12-29T09:20")

    private fun Repeat.on(start: String) = text(day(start), today)

    @Test
    fun `datas perto e longe`() {
        assertEquals("hoje", today.text(today))
        assertEquals("amanhã, 8:00", at("2026-12-30T08:00").text(today))
        assertEquals("sexta, 1º de janeiro", day("2027-01-01").text(today))
        assertEquals("quarta, 29 de dezembro de 2027", day("2027-12-29").text(today))
    }

    @Test
    fun `quanto falta e quanto passou`() {
        assertEquals("daqui a 3 dias", aheadText(at("2027-01-01T09:00"), now))
        assertEquals("daqui a 40 min", aheadText(at("2026-12-29T10:00"), now))
        assertEquals("daqui a 1 hora", aheadText(at("2026-12-29T10:30"), now))
        assertEquals("era às 9:00, há 20 min", lateText(at("2026-12-29T09:00"), now))
        assertEquals("era ontem, 20:00, há 13 horas", lateText(at("2026-12-28T20:00"), now))
        assertEquals("era sexta, 25 de dezembro, 8:00, há 4 dias", lateText(at("2026-12-25T08:00"), now))
    }

    @Test
    fun `repeticoes por extenso`() {
        assertEquals("todo dia", Repeat(RepeatUnit.DAY).on("2027-01-01"))
        assertEquals("a cada 2 dias", Repeat(RepeatUnit.DAY, 2).on("2027-01-01"))
        assertEquals("toda sexta", Repeat(RepeatUnit.WEEK).on("2027-01-01"))
        assertEquals("todo sábado e domingo", Repeat(RepeatUnit.WEEK, weekdays = setOf(SUNDAY, SATURDAY)).on("2027-01-02"))
        assertEquals("toda segunda, quarta e sexta", Repeat(RepeatUnit.WEEK, weekdays = setOf(MONDAY, WEDNESDAY, FRIDAY)).on("2027-01-01"))
        assertEquals("de segunda a sexta", Repeat(RepeatUnit.WEEK, weekdays = DayOfWeek.entries.take(5).toSet()).on("2027-01-01"))
        assertEquals("a cada 2 semanas, na sexta", Repeat(RepeatUnit.WEEK, 2).on("2027-01-01"))
        assertEquals("todo mês, dia 5", Repeat(RepeatUnit.MONTH).on("2027-01-05"))
        assertEquals("todo mês, na última sexta", Repeat(RepeatUnit.MONTH, monthDay = MonthDay.LAST_WEEKDAY).on("2027-01-29"))
        assertEquals("todo mês, no 2º sábado", Repeat(RepeatUnit.MONTH, monthDay = MonthDay.SAME_WEEKDAY).on("2027-01-09"))
        assertEquals("todo ano, em 1º de janeiro", Repeat(RepeatUnit.YEAR).on("2027-01-01"))
        assertEquals("todo dia, até 5 de janeiro", Repeat(RepeatUnit.DAY, until = day("2027-01-05")).on("2027-01-01"))
    }

    @Test
    fun `avisos antecipados por extenso`() {
        assertEquals("30 min antes", earlyText(30))
        assertEquals("1 hora antes e 1 dia antes", earlyText(listOf(1440, 60)))
        assertEquals("1 semana antes", earlyText(7 * 1440))
    }
}
