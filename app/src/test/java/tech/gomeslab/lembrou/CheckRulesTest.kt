package tech.gomeslab.lembrou

import org.junit.Assert.assertEquals
import org.junit.Test
import tech.gomeslab.lembrou.feature.alert.domain.Health
import tech.gomeslab.lembrou.feature.alert.domain.Trouble
import tech.gomeslab.lembrou.feature.alert.domain.delayText
import tech.gomeslab.lembrou.feature.alert.domain.troubles

class CheckRulesTest {
    @Test
    fun `sem problema nao reclama de nada`() = assertEquals(emptyList<Trouble>(), Health().troubles())

    @Test
    fun `nao perturbar so preocupa sem a excecao`() {
        assertEquals(listOf(Trouble.DO_NOT_DISTURB), Health(doNotDisturb = true, silent = true).troubles())
        assertEquals(emptyList<Trouble>(), Health(doNotDisturb = true, exception = true).troubles())
    }

    @Test
    fun `notificacao desligada resume o problema do som`() =
        assertEquals(listOf(Trouble.NOTIFICATIONS, Trouble.BATTERY), Health(notifications = false, sound = false, battery = false).troubles())

    @Test
    fun `atraso em palavras`() {
        assertEquals("no horário", delayText(59_000))
        assertEquals("3 min de atraso", delayText(3 * 60_000L))
        assertEquals("1 hora de atraso", delayText(61 * 60_000L))
        assertEquals("2 dias de atraso", delayText(50 * 3_600_000L))
    }
}
