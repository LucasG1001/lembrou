package tech.gomeslab.lembrou

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import tech.gomeslab.lembrou.feature.calendar.domain.holidaysBetween
import tech.gomeslab.lembrou.feature.reminder.domain.DayTimes
import tech.gomeslab.lembrou.feature.reminder.domain.Draft
import tech.gomeslab.lembrou.feature.reminder.domain.DraftProblem
import tech.gomeslab.lembrou.feature.reminder.domain.ListItem
import tech.gomeslab.lembrou.feature.reminder.domain.Repeat
import tech.gomeslab.lembrou.feature.reminder.domain.RepeatUnit
import tech.gomeslab.lembrou.feature.reminder.domain.Section
import tech.gomeslab.lembrou.feature.reminder.domain.advance
import tech.gomeslab.lembrou.feature.reminder.domain.createOptions
import tech.gomeslab.lembrou.feature.reminder.domain.problem
import tech.gomeslab.lembrou.feature.reminder.domain.reopen
import tech.gomeslab.lembrou.feature.reminder.domain.ringsAt
import tech.gomeslab.lembrou.feature.reminder.domain.sections
import tech.gomeslab.lembrou.feature.reminder.domain.snooze
import tech.gomeslab.lembrou.feature.reminder.domain.snoozeOptions
import tech.gomeslab.lembrou.feature.reminder.domain.toDraft
import tech.gomeslab.lembrou.feature.reminder.domain.toReminder
import java.time.LocalTime

class ReminderRulesTest {
    private val daily = Repeat(RepeatUnit.DAY)
    private val now = at("2026-12-29T15:00")
    private val nowMillis = millis("2026-12-29T15:00")

    @Test
    fun `feito em lembrete unico encerra`() {
        val done = reminder("2026-12-29T09:00").advance(now, nowMillis)
        assertEquals(nowMillis, done.completedAt)
    }

    @Test
    fun `feito atrasado pula as vezes perdidas`() {
        val late = reminder("2026-12-20T08:00", daily, due = "2026-12-26T08:00")
        assertEquals(at("2026-12-30T08:00"), late.advance(now, nowMillis).dueAt)
    }

    @Test
    fun `feito adiantado consome a vez de hoje`() {
        val tonight = reminder("2026-12-20T20:00", daily, due = "2026-12-29T20:00")
        assertEquals(at("2026-12-30T20:00"), tonight.advance(now, nowMillis).dueAt)
    }

    @Test
    fun `feito limpa o adiamento e a ultima vez encerra a serie`() {
        val snoozed = reminder("2026-12-20T08:00", daily, due = "2026-12-29T08:00", snoozed = "2026-12-29T18:00")
        assertNull(snoozed.advance(now, nowMillis).snoozedUntil)
        val last = reminder("2026-12-20T08:00", daily.copy(until = day("2026-12-29")), due = "2026-12-29T08:00")
        assertNotNull(last.advance(now, nowMillis).completedAt)
    }

    @Test
    fun `adiar muda quando toca e reabrir volta para a vez feita`() {
        val snoozed = reminder("2026-12-29T09:00").snooze(at("2026-12-30T08:00"), nowMillis)
        assertEquals(at("2026-12-30T08:00"), snoozed.ringsAt)
        assertEquals(at("2026-12-29T09:00"), snoozed.dueAt)
        val back = reminder("2026-12-20T08:00", daily, due = "2026-12-29T08:00").advance(now, nowMillis).reopen(at("2026-12-29T08:00"), nowMillis)
        assertEquals(at("2026-12-29T08:00"), back.dueAt)
        assertNull(back.completedAt)
    }

    @Test
    fun `rascunho incompleto ou no passado nao salva`() {
        val ok = Draft("Pagar a luz", date = day("2027-01-01"), time = LocalTime.of(9, 0))
        assertNull(ok.problem(now))
        assertEquals(DraftProblem.NO_TITLE, ok.copy(title = "  ").problem(now))
        assertEquals(DraftProblem.NO_TIME, ok.copy(time = null).problem(now))
        assertEquals(DraftProblem.PAST, ok.copy(date = day("2026-12-29")).problem(now))
        assertEquals(DraftProblem.NEVER, ok.copy(repeat = daily.copy(until = day("2026-12-31"))).problem(now))
    }

    @Test
    fun `repetitivo que comeca no passado vale a partir da proxima vez`() {
        val draft = Draft("Remédio", date = day("2026-12-29"), time = LocalTime.of(8, 0), repeat = daily)
        assertNull(draft.problem(now))
        assertEquals(at("2026-12-30T08:00"), draft.toReminder(now, nowMillis).dueAt)
    }

    @Test
    fun `editar so o titulo de um atrasado nao mexe na cobranca`() {
        val late = reminder("2026-12-29T09:00", handled = "2026-12-29T14:55")
        val draft = late.toDraft().copy(title = "Outro nome")
        assertNull(draft.problem(now, late))
        val saved = draft.toReminder(now, nowMillis, late)
        assertEquals("Outro nome", saved.title)
        assertEquals(late.dueAt, saved.dueAt)
        assertEquals(late.handledAt, saved.handledAt)
    }

    @Test
    fun `antecipado novo que ja passou nao toca ao salvar`() {
        val tomorrow = reminder("2026-12-30T09:00", handled = "2026-12-20T09:00")
        val saved = tomorrow.toDraft().copy(early = listOf(1440)).toReminder(now, nowMillis, tomorrow)
        assertEquals(nowMillis, saved.handledAt)
    }

    @Test
    fun `mudar a hora de um todo dia 31 mantem o 31`() {
        val old = reminder("2027-01-31T09:00", Repeat(RepeatUnit.MONTH), due = "2027-02-28T09:00")
        val february = at("2027-02-10T10:00")
        val saved = old.toDraft().copy(time = LocalTime.of(10, 0)).toReminder(february, millis("2027-02-10T10:00"), old)
        assertEquals(at("2027-02-28T10:00"), saved.dueAt)
        assertEquals(at("2027-03-31T10:00"), saved.advance(at("2027-02-28T10:05"), 0).dueAt)
    }

    @Test
    fun `mudar o horario derruba o adiamento`() {
        val old = reminder("2026-12-29T09:00", snoozed = "2026-12-29T18:00")
        val saved = old.toDraft().copy(time = LocalTime.of(21, 0)).toReminder(now, nowMillis, old)
        assertNull(saved.snoozedUntil)
        assertEquals(at("2026-12-29T21:00"), saved.ringsAt)
    }

    private fun ListItem.name() = when (this) {
        is ListItem.Note -> "${reminder.id}"
        is ListItem.DayOff -> holiday.name
    }

    @Test
    fun `botoes de hora falam do dia escolhido`() {
        fun labels(day: String?) = createOptions(at("2026-12-29T15:00"), DayTimes(), day?.let(::day)).map { it.label }
        assertEquals(listOf("Em 1 hora", "Hoje à noite", "Amanhã cedo"), labels(null))
        assertEquals(labels(null), labels("2026-12-30"))
        assertEquals(listOf("Cedo", "À tarde", "À noite"), labels("2027-01-15"))
    }

    @Test
    fun `secoes na ordem da tela`() {
        val items = listOf(
            reminder("2027-02-01T09:00", id = 1), reminder("2026-12-30T08:00", id = 2), reminder("2026-12-29T15:00", id = 3),
            reminder("2026-12-29T20:00", id = 4), reminder("2027-01-05T09:00", id = 5), reminder("2026-12-28T09:00", id = 6),
            reminder("2026-12-28T09:00", snoozed = "2026-12-29T19:00", id = 7),
        )
        assertEquals(
            listOf(
                Section.LATE to listOf("6", "3"), Section.TODAY to listOf("7", "4"), Section.TOMORROW to listOf("2"),
                Section.WEEK to listOf("Ano-novo", "5"), Section.LATER to listOf("1"),
            ),
            sections(items, holidaysBetween(now.toLocalDate(), now.toLocalDate().plusDays(7)), now).map { (section, list) -> section to list.map { it.name() } },
        )
    }

    @Test
    fun `atalhos de horario so oferecem o futuro`() {
        assertEquals(listOf("Em 1 hora", "Hoje à noite", "Amanhã cedo"), createOptions(now, DayTimes()).map { it.label })
        assertEquals(listOf("30 min", "1 hora", "3 horas", "Amanhã cedo"), snoozeOptions(at("2026-12-29T21:00:40"), DayTimes()).map { it.label })
        assertEquals(at("2026-12-29T21:30"), snoozeOptions(at("2026-12-29T21:00:40"), DayTimes()).first().at)

        // À 1h, "cedo" é daqui a 7 horas, não no outro dia.
        val dawn = at("2026-12-29T01:00")
        assertEquals(at("2026-12-29T08:00"), createOptions(dawn, DayTimes()).single { it.label == "Hoje cedo" }.at)
        assertEquals(at("2026-12-29T08:00"), snoozeOptions(dawn, DayTimes()).single { it.label == "Hoje cedo" }.at)
    }
}
