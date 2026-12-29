package tech.gomeslab.lembrou

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import tech.gomeslab.lembrou.feature.reminder.domain.MonthDay
import tech.gomeslab.lembrou.feature.reminder.domain.Repeat
import tech.gomeslab.lembrou.feature.reminder.domain.RepeatUnit
import tech.gomeslab.lembrou.feature.reminder.domain.dateOnOrAfter
import tech.gomeslab.lembrou.feature.reminder.domain.firstDate
import tech.gomeslab.lembrou.feature.reminder.domain.nextAfter
import java.time.DayOfWeek
import java.time.LocalDate

class RepeatRulesTest {
    private fun Repeat.series(start: String, count: Int): List<String> {
        val first = day(start)
        return generateSequence(dateOnOrAfter(first, first)) { dateOnOrAfter(first, it.plusDays(1)) }.take(count).map(LocalDate::toString).toList()
    }

    @Test
    fun `dia 31 usa o ultimo dia nos meses curtos e volta para 31`() = assertEquals(
        listOf("2027-01-31", "2027-02-28", "2027-03-31", "2027-04-30", "2027-05-31"),
        Repeat(RepeatUnit.MONTH).series("2027-01-31", 5),
    )

    @Test
    fun `29 de fevereiro cai no dia 28 e volta no ano bissexto`() = assertEquals(
        listOf("2028-02-29", "2029-02-28", "2030-02-28", "2031-02-28", "2032-02-29"),
        Repeat(RepeatUnit.YEAR).series("2028-02-29", 5),
    )

    @Test
    fun `a cada duas semanas com varios dias`() = assertEquals(
        listOf("2027-01-04", "2027-01-08", "2027-01-18", "2027-01-22", "2027-02-01"),
        Repeat(RepeatUnit.WEEK, 2, setOf(DayOfWeek.FRIDAY, DayOfWeek.MONDAY)).series("2027-01-04", 5),
    )

    @Test
    fun `semana sem dia escolhido usa o dia da primeira data`() = assertEquals(
        listOf("2026-12-29", "2027-01-05", "2027-01-12"), Repeat(RepeatUnit.WEEK).series("2026-12-29", 3),
    )

    @Test
    fun `ultima sexta do mes`() = assertEquals(
        listOf("2027-01-29", "2027-02-26", "2027-03-26", "2027-04-30"),
        Repeat(RepeatUnit.MONTH, monthDay = MonthDay.LAST_WEEKDAY).series("2027-01-29", 4),
    )

    @Test
    fun `segunda terca do mes`() = assertEquals(
        listOf("2027-01-12", "2027-02-09", "2027-03-09"),
        Repeat(RepeatUnit.MONTH, monthDay = MonthDay.SAME_WEEKDAY).series("2027-01-12", 3),
    )

    @Test
    fun `quinta posicao vale como a ultima`() = assertEquals(
        listOf("2027-01-29", "2027-02-26", "2027-03-26"),
        Repeat(RepeatUnit.MONTH, monthDay = MonthDay.SAME_WEEKDAY).series("2027-01-29", 3),
    )

    @Test
    fun `ultimo dia do mes a cada tres meses`() = assertEquals(
        listOf("2027-01-31", "2027-04-30", "2027-07-31"),
        Repeat(RepeatUnit.MONTH, 3, monthDay = MonthDay.LAST_DAY).series("2027-01-31", 3),
    )

    @Test
    fun `a cada tres dias mantem o passo a partir da origem`() {
        val repeat = Repeat(RepeatUnit.DAY, 3)
        assertEquals(day("2027-01-07"), repeat.dateOnOrAfter(day("2027-01-01"), day("2027-01-05")))
        assertEquals(day("2027-01-07"), repeat.dateOnOrAfter(day("2027-01-01"), day("2027-01-07")))
    }

    @Test
    fun `data final conta e depois dela acaba`() {
        val repeat = Repeat(RepeatUnit.DAY, until = day("2027-01-03"))
        assertEquals(day("2027-01-03"), repeat.dateOnOrAfter(day("2027-01-01"), day("2027-01-03")))
        assertNull(repeat.dateOnOrAfter(day("2027-01-01"), day("2027-01-04")))
    }

    @Test
    fun `primeira data vai para o proximo dia da regra sem pular o intervalo`() {
        val mondays = Repeat(RepeatUnit.WEEK, 2, setOf(DayOfWeek.MONDAY))
        assertEquals(day("2027-01-04"), mondays.firstDate(day("2027-01-02")))
        assertEquals(day("2027-01-29"), Repeat(RepeatUnit.MONTH, 2, monthDay = MonthDay.LAST_WEEKDAY).firstDate(day("2027-01-08")))
    }

    @Test
    fun `proxima vez respeita a hora do dia`() {
        val daily = reminder("2027-01-01T08:00", Repeat(RepeatUnit.DAY))
        assertEquals(at("2027-01-05T08:00"), daily.nextAfter(at("2027-01-05T07:59")))
        assertEquals(at("2027-01-06T08:00"), daily.nextAfter(at("2027-01-05T08:00")))
        assertNull(reminder("2027-01-01T08:00").nextAfter(at("2026-01-01T08:00")))
    }
}
