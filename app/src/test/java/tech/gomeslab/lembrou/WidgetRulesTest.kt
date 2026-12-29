package tech.gomeslab.lembrou

import org.junit.Assert.assertEquals
import org.junit.Test
import tech.gomeslab.lembrou.feature.calendar.domain.holidaysBetween
import tech.gomeslab.lembrou.feature.widget.Fit
import tech.gomeslab.lembrou.feature.widget.fit
import tech.gomeslab.lembrou.feature.widget.widgetLines

class WidgetRulesTest {
    @Test
    fun `atrasado primeiro, depois por data, com o feriado abrindo o dia dele`() {
        val lines = widgetLines(
            listOf(
                reminder("2027-01-01T09:00", id = 1), reminder("2026-12-30T08:00", id = 2), reminder("2026-12-28T09:00", id = 3),
                reminder("2026-12-29T01:10", id = 4), reminder("2026-12-29T10:00", snoozed = "2026-12-29T20:00", id = 5),
            ),
            holidaysBetween(day("2026-12-29"), day("2027-01-05")), at("2026-12-29T15:00"),
        )
        assertEquals(
            listOf("era ontem, 9:00", "era à 1:10", "hoje, 20:00", "amanhã, 8:00", "sexta, 1º de janeiro, feriado", "sexta, 1º de janeiro, 9:00"),
            lines.map { it.detail },
        )
        assertEquals(listOf(true, true, false, false, false, false), lines.map { it.late })
    }

    @Test
    fun `o que nao cabe vira e mais`() {
        assertEquals(Fit(0, 0), fit(0, 150f, 50f, 26f))
        assertEquals(Fit(3, 0), fit(3, 150f, 50f, 26f))
        assertEquals(Fit(2, 2), fit(4, 150f, 50f, 26f))
        assertEquals(Fit(1, 4), fit(5, 40f, 50f, 26f))
    }
}
