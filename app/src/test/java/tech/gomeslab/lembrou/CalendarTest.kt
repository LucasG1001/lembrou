package tech.gomeslab.lembrou

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import tech.gomeslab.lembrou.feature.calendar.domain.easter
import tech.gomeslab.lembrou.feature.calendar.domain.holidays
import tech.gomeslab.lembrou.feature.calendar.domain.holidaysBetween
import tech.gomeslab.lembrou.feature.calendar.domain.momentsBetween
import tech.gomeslab.lembrou.feature.reminder.domain.Repeat
import tech.gomeslab.lembrou.feature.reminder.domain.RepeatUnit
import java.time.DayOfWeek

class CalendarTest {
    @Test
    fun `pascoa nos anos conhecidos`() {
        val known = listOf("2024-03-31", "2025-04-20", "2026-04-05", "2027-03-28", "2028-04-16", "2038-04-25", "2285-03-22")
        assertEquals(known, known.map { easter(it.take(4).toInt()).toString() })
    }

    /** Portaria MGI 11.460/2025. */
    @Test
    fun `feriados de 2026 iguais aos da lista oficial`() {
        val (optional, national) = holidays(2026).partition { it.optional }
        assertEquals(
            listOf("01-01", "04-03", "04-21", "05-01", "09-07", "10-12", "11-02", "11-15", "11-20", "12-25").map { "2026-$it" },
            national.map { it.date.toString() },
        )
        assertEquals(listOf("2026-02-16", "2026-02-17", "2026-06-04"), optional.map { it.date.toString() })
    }

    /** Portaria do CNJ 81/2025, que já traz as datas móveis de 2027. */
    @Test
    fun `datas moveis de 2027`() {
        val dates = holidays(2027).associate { it.name to it.date.toString() }
        assertEquals("2027-02-09", dates["Carnaval"])
        assertEquals("2027-03-26", dates["Sexta-feira Santa"])
        assertEquals("2027-05-27", dates["Corpus Christi"])
    }

    @Test
    fun `periodo que vira o ano`() {
        assertEquals(listOf("Natal", "Ano-novo"), holidaysBetween(day("2026-12-20"), day("2027-01-10")).map { it.name })
        assertTrue(holidays(2023).none { it.name == "Consciência Negra" })
    }

    @Test
    fun `lembrete que repete aparece em todos os dias dele`() {
        val weekly = reminder("2026-12-29T16:30", Repeat(RepeatUnit.WEEK, weekdays = setOf(DayOfWeek.TUESDAY, DayOfWeek.FRIDAY)))
        assertEquals(
            listOf("2027-01-01T16:30", "2027-01-05T16:30", "2027-01-08T16:30"),
            weekly.momentsBetween(day("2027-01-01"), day("2027-01-10")).map { it.toString() },
        )
        val ending = reminder("2026-12-30T08:00", Repeat(RepeatUnit.DAY, until = day("2027-01-02")))
        assertEquals(listOf("2027-01-01", "2027-01-02"), ending.momentsBetween(day("2027-01-01"), day("2027-01-31")).map { it.toLocalDate().toString() })
    }

    @Test
    fun `lembrete unico aparece so no dia dele`() {
        val once = reminder("2027-01-05T10:00")
        assertEquals(listOf(at("2027-01-05T10:00")), once.momentsBetween(day("2027-01-01"), day("2027-01-31")))
        assertTrue(once.momentsBetween(day("2027-02-01"), day("2027-02-28")).isEmpty())
    }

    @Test
    fun `adiado aparece no novo dia e a serie segue`() {
        val item = reminder("2026-12-28T09:00", Repeat(RepeatUnit.WEEK), snoozed = "2026-12-30T09:00")
        assertEquals(
            listOf("2026-12-30T09:00", "2027-01-04T09:00"),
            item.momentsBetween(day("2026-12-28"), day("2027-01-05")).map { it.toString() },
        )
    }

    @Test
    fun `mes distante nao depende de contar dia por dia`() {
        val daily = reminder("2026-12-29T08:00", Repeat(RepeatUnit.DAY))
        assertEquals(31, daily.momentsBetween(day("2036-12-01"), day("2036-12-31")).size)
    }
}
