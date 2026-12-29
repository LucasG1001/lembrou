package tech.gomeslab.lembrou

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tech.gomeslab.lembrou.feature.alert.domain.AlertKind
import tech.gomeslab.lembrou.feature.alert.domain.AlertPrefs
import tech.gomeslab.lembrou.feature.alert.domain.Round
import tech.gomeslab.lembrou.feature.alert.domain.afterQuiet
import tech.gomeslab.lembrou.feature.alert.domain.planHoliday
import tech.gomeslab.lembrou.feature.alert.domain.planRound
import tech.gomeslab.lembrou.feature.reminder.domain.Reminder
import java.time.LocalTime
import java.time.ZoneId

class AlertRulesTest {
    private val prefs = AlertPrefs()

    private fun round(now: String, vararg reminders: Reminder) = planRound(reminders.toList(), instant(now), prefs, SP)
    private fun Round.kinds() = alerts.map { it.reminder.id to it.kind }

    @Test
    fun `antes da hora so agenda`() {
        val round = round("2026-12-29T08:00", reminder("2026-12-29T09:00", handled = "2026-12-28T10:00"))
        assertTrue(round.alerts.isEmpty())
        assertEquals(instant("2026-12-29T09:00"), round.nextNew)
        assertNull(round.nextNag)
    }

    @Test
    fun `na hora toca e agenda a repeticao`() {
        val round = round("2026-12-29T09:00", reminder("2026-12-29T09:00", handled = "2026-12-28T10:00"))
        assertEquals(listOf(1L to AlertKind.DUE), round.kinds())
        assertEquals(instant("2026-12-29T09:10"), round.nextNag)
        assertNull(round.nextNew)
    }

    @Test
    fun `sem resposta repete a cada dez minutos`() {
        val item = reminder("2026-12-29T09:00", handled = "2026-12-29T09:00")
        assertTrue(round("2026-12-29T09:09", item).alerts.isEmpty())
        assertEquals(listOf(1L to AlertKind.NAG), round("2026-12-29T09:10", item).kinds())
    }

    @Test
    fun `repeticao para de noite e volta de manha`() {
        val item = reminder("2026-12-29T21:00", handled = "2026-12-29T21:55")
        assertEquals(instant("2026-12-30T07:00"), round("2026-12-29T21:56", item).nextNag)
        assertTrue(round("2026-12-30T03:00", item).alerts.isEmpty())
        assertEquals(listOf(1L to AlertKind.NAG), round("2026-12-30T07:00", item).kinds())
    }

    @Test
    fun `repeticao que venceu com o celular desligado nao toca de madrugada`() {
        val item = reminder("2026-12-29T21:00", handled = "2026-12-29T21:45")
        val round = round("2026-12-30T00:23", item)
        assertTrue(round.alerts.isEmpty())
        assertEquals(instant("2026-12-30T07:00"), round.nextNag)
        assertEquals(listOf(1L to AlertKind.NAG), round("2026-12-30T07:00", item).kinds())
    }

    @Test
    fun `primeiro aviso toca mesmo de madrugada`() {
        val round = round("2026-12-30T03:00", reminder("2026-12-30T03:00", handled = "2026-12-29T10:00"))
        assertEquals(listOf(1L to AlertKind.DUE), round.kinds())
        assertEquals(instant("2026-12-30T07:00"), round.nextNag)
    }

    @Test
    fun `antecipado toca uma vez e depois espera a hora`() {
        val item = reminder("2026-12-30T09:00", early = listOf(60, 1440), handled = "2026-12-28T10:00")
        assertEquals(instant("2026-12-29T09:00"), round("2026-12-28T11:00", item).nextNew)
        val first = round("2026-12-29T09:00", item)
        assertEquals(listOf(1L to AlertKind.EARLY), first.kinds())
        assertEquals(instant("2026-12-30T08:00"), first.nextNew)
        assertNull(first.nextNag)
        assertEquals(instant("2026-12-30T09:00"), round("2026-12-30T08:01", item.copy(handledAt = millis("2026-12-30T08:00"))).nextNew)
    }

    @Test
    fun `celular desligado durante tudo toca uma vez como vencido`() {
        val item = reminder("2026-12-29T09:00", early = listOf(60), handled = "2026-12-28T10:00")
        assertEquals(listOf(1L to AlertKind.DUE), round("2026-12-29T13:00", item).kinds())
    }

    @Test
    fun `adiado espera o novo horario e ignora o antecipado`() {
        val item = reminder("2026-12-29T09:00", early = listOf(60), handled = "2026-12-29T09:05", snoozed = "2026-12-29T12:00")
        val round = round("2026-12-29T10:30", item)
        assertTrue(round.alerts.isEmpty())
        assertEquals(instant("2026-12-29T12:00"), round.nextNew)
    }

    @Test
    fun `repeticao proxima entra na mesma rodada`() {
        val nagging = reminder("2026-12-29T08:00", handled = "2026-12-29T08:54", id = 1)
        val new = reminder("2026-12-29T09:00", handled = "2026-12-28T10:00", id = 2)
        val far = reminder("2026-12-29T08:00", handled = "2026-12-29T08:56", id = 3)
        val round = round("2026-12-29T09:00", nagging, new, far)
        assertEquals(listOf(1L to AlertKind.NAG, 2L to AlertKind.DUE), round.kinds())
        assertEquals(instant("2026-12-29T09:06"), round.nextNag)
    }

    @Test
    fun `aviso novo de madrugada nao puxa a repeticao das sete`() {
        val waiting = reminder("2026-12-29T21:00", handled = "2026-12-29T21:55", id = 1)
        val new = reminder("2026-12-30T06:58", handled = "2026-12-29T10:00", id = 2)
        assertEquals(listOf(2L to AlertKind.DUE), round("2026-12-30T06:58", waiting, new).kinds())
    }

    @Test
    fun `relogio atrasado nao cala o lembrete`() {
        val item = reminder("2026-12-29T09:00", handled = "2026-12-29T18:00")
        assertEquals(instant("2026-12-29T10:10"), round("2026-12-29T10:00", item).nextNag)
    }

    @Test
    fun `hora local vale no fuso em que a pessoa esta`() {
        val lisbon = ZoneId.of("Europe/Lisbon")
        val item = reminder("2026-12-29T09:00", handled = "2026-12-28T10:00")
        assertEquals(instant("2026-12-29T09:00", lisbon), planRound(listOf(item), instant("2026-12-28T12:00"), prefs, lisbon).nextNew)
    }

    @Test
    fun `pausa que nao cruza a meia noite e pausa desligada`() {
        val nap = AlertPrefs(quietStart = LocalTime.of(13, 0), quietEnd = LocalTime.of(14, 0))
        assertEquals(instant("2026-12-29T14:00"), nap.afterQuiet(instant("2026-12-29T13:00"), SP))
        assertEquals(instant("2026-12-29T14:00"), nap.afterQuiet(instant("2026-12-29T14:00"), SP))
        assertEquals(instant("2026-12-29T23:00"), AlertPrefs(quietOn = false).afterQuiet(instant("2026-12-29T23:00"), SP))
    }

    @Test
    fun `atraso e contado de quando devia tocar`() {
        assertEquals(instant("2026-12-29T09:00"), round("2026-12-29T13:00", reminder("2026-12-29T09:00", handled = "2026-12-28T10:00")).alerts.single().at)
        assertEquals(instant("2026-12-29T09:10"), round("2026-12-29T09:14", reminder("2026-12-29T09:00", handled = "2026-12-29T09:00")).alerts.single().at)
    }

    @Test
    fun `feriado avisa uma vez na vespera`() {
        val eight = LocalTime.of(8, 0)
        val before = planHoliday(at("2027-04-20T07:59"), day("2027-03-26"), eight)
        assertNull(before.alert)
        assertEquals(at("2027-04-20T08:00"), before.next)
        val eve = planHoliday(at("2027-04-20T08:00"), day("2027-03-26"), eight)
        assertEquals("Tiradentes", eve.alert?.name)
        assertEquals(at("2027-04-30T08:00"), eve.next)
        assertNull(planHoliday(at("2027-04-20T15:00"), day("2027-04-21"), eight).alert)
    }

    @Test
    fun `feriado com o celular desligado na vespera avisa no dia e depois passa`() {
        val eight = LocalTime.of(8, 0)
        assertEquals("Tiradentes", planHoliday(at("2027-04-21T10:00"), null, eight).alert?.name)
        assertNull(planHoliday(at("2027-04-22T10:00"), null, eight).alert)
        // Carnaval: segunda e terça, um aviso em cada véspera.
        assertEquals(at("2027-02-08T08:00"), planHoliday(at("2027-02-07T08:00"), day("2027-01-01"), eight).next)
    }
}
