package tech.gomeslab.lembrou

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.ContextWrapper
import android.service.notification.StatusBarNotification
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import tech.gomeslab.lembrou.core.data.AppDatabase
import tech.gomeslab.lembrou.core.time.AppClock
import tech.gomeslab.lembrou.feature.alert.alertEntry
import tech.gomeslab.lembrou.feature.alert.data.AlarmScheduler
import tech.gomeslab.lembrou.feature.alert.data.AlertSync
import tech.gomeslab.lembrou.feature.alert.data.Notifier
import tech.gomeslab.lembrou.feature.alert.data.Slot
import tech.gomeslab.lembrou.feature.reminder.data.ReminderRepository
import tech.gomeslab.lembrou.feature.reminder.domain.Draft
import tech.gomeslab.lembrou.feature.reminder.domain.Reminder
import tech.gomeslab.lembrou.feature.reminder.domain.Repeat
import tech.gomeslab.lembrou.feature.reminder.domain.RepeatUnit
import tech.gomeslab.lembrou.feature.settings.data.SettingsStore
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.UUID

/** A rodada inteira com banco e notificações de verdade; só o relógio e os alarmes são de mentira. */
@RunWith(AndroidJUnit4::class)
class AlertSyncTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val clock = object : AppClock() {
        var at: LocalDateTime = LocalDateTime.parse("2026-12-29T15:00")
        override fun millis() = at.atZone(zone).toInstant().toEpochMilli()
    }
    private val alarms = object : AlarmScheduler(context) {
        val armed = mutableMapOf<Slot, LocalDateTime>()
        var safety = false
        var broken = false

        override fun arm(slot: Slot, at: Instant?) {
            check(!broken) { "Alarme recusado, de propósito, pelo teste" }
            if (slot == Slot.SAFETY) safety = false
            if (at == null) armed -= slot else armed[slot] = at.atZone(clock.zone).toLocalDateTime()
        }

        override fun armSafety(attempt: Int) { safety = true }
    }
    private val settings = SettingsStore(object : ContextWrapper(context) {
        // Pasta própria: o arquivo de ajustes do app pode estar aberto neste mesmo processo.
        private val folder = File(context.cacheDir, "avisos-${UUID.randomUUID()}")
        override fun createDeviceProtectedStorageContext(): Context = this
        override fun getFilesDir() = folder
    })
    private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).addCallback(AppDatabase.FirstCategories).build()
    private val sync = AlertSync(db, settings, clock, alarms, Notifier(context))
    private val repository = ReminderRepository(db, clock) { sync.sync() }

    private fun at(text: String) = LocalDateTime.parse(text)
    private fun draft(title: String, at: String, repeat: Repeat? = null, early: List<Int> = emptyList()) =
        Draft(title, date = at(at).toLocalDate(), time = at(at).toLocalTime(), repeat = repeat, early = early)

    private val StatusBarNotification.title get() = notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString()
    private val StatusBarNotification.text get() = notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
    private val StatusBarNotification.loud get() = notification.groupAlertBehavior == Notification.GROUP_ALERT_ALL
    private fun titles() = manager.activeNotifications.map { it.title }.toSet()

    /** Mostrar e tirar notificação leva um instante. */
    private fun waitFor(problem: String, done: () -> Boolean) {
        repeat(60) { if (done()) return else Thread.sleep(50) }
        throw AssertionError("$problem. Na barra: ${titles()}")
    }
    private fun expect(vararg titles: String) = waitFor("Esperava ${titles.toList()}") { titles() == titles.toSet() }

    @Before
    fun clean() {
        allowAlerts()
        manager.cancelAll()
        expect()
    }

    @After
    fun close() {
        manager.cancelAll()
        db.close()
    }

    @Test
    fun naHoraAvisaUmaVezEArmaARepeticao() = runBlocking {
        val saved = repository.save(draft("Pagar a luz", "2026-12-29T15:10"))
        assertEquals(at("2026-12-29T15:10"), alarms.armed[Slot.NEW])
        expect()

        clock.at = at("2026-12-29T15:13")
        sync.sync()
        expect("Pagar a luz")
        assertEquals("Era às 15:10, há 3 min", manager.activeNotifications.single().text)
        assertEquals(clock.millis(), repository.reminder(saved.id)?.handledAt)
        assertEquals(at("2026-12-29T15:23"), alarms.armed[Slot.NAG])
        assertNull(alarms.armed[Slot.NEW])
        assertFalse(alarms.safety)

        sync.sync()
        assertEquals("rodada repetida não avisa de novo", listOf(3 * 60_000L), settings.memory.first().log.map { it.late })
    }

    @Test
    fun feitoTiraOAvisoEArmaAProximaVez() = runBlocking {
        val saved = repository.save(draft("Remédio", "2026-12-29T15:10", Repeat(RepeatUnit.DAY)))
        clock.at = at("2026-12-29T15:10")
        sync.sync()
        expect("Remédio")
        repository.done(saved.id, saved.dueAt)
        expect()
        assertEquals(at("2026-12-30T15:10"), alarms.armed[Slot.NEW])
        assertNull(alarms.armed[Slot.NAG])
    }

    @Test
    fun adiadoSaiDaBarraEVoltaNaHoraNova() = runBlocking {
        val saved = repository.save(draft("Ligar para a Ana", "2026-12-29T15:10"))
        clock.at = at("2026-12-29T15:10")
        sync.sync()
        expect("Ligar para a Ana")
        repository.snooze(saved.id, saved.dueAt, at("2026-12-29T18:00"))
        expect()
        assertEquals(at("2026-12-29T18:00"), alarms.armed[Slot.NEW])
        clock.at = at("2026-12-29T18:00")
        sync.sync()
        expect("Ligar para a Ana")
    }

    @Test
    fun antecipadoAvisaAntesSemInsistir() = runBlocking {
        repository.save(draft("Consulta", "2026-12-30T15:00", early = listOf(60)))
        clock.at = at("2026-12-30T14:00")
        sync.sync()
        expect("Consulta")
        assertEquals("Hoje, 15:00, daqui a 1 hora", manager.activeNotifications.single().text)
        assertEquals(listOf("Feito"), manager.activeNotifications.single().notification.actions.map { it.title.toString() })
        assertNull(alarms.armed[Slot.NAG])
        assertEquals(at("2026-12-30T15:00"), alarms.armed[Slot.NEW])
    }

    @Test
    fun tresAtrasadosTocamUmSomSo() = runBlocking {
        val saved = repository.saveAll(listOf(draft("Luz", "2026-12-29T15:10"), draft("Água", "2026-12-29T15:11"), draft("Gás", "2026-12-29T15:12")))
        clock.at = at("2026-12-29T15:30")
        sync.sync()
        expect("Luz", "Água", "Gás", "3 lembretes esperando")
        assertEquals(listOf("Gás"), manager.activeNotifications.filter { it.loud }.map { it.title })
        saved.take(2).forEach { repository.done(it.id, it.dueAt) }
        expect("Gás", "1 lembrete esperando")
        repository.done(saved.last().id, saved.last().dueAt)
        expect()
    }

    @Test
    fun feriadoAvisaNaVesperaESomeAMeiaNoite() = runBlocking {
        clock.at = at("2027-04-20T07:00")
        sync.sync()
        expect()
        assertEquals(at("2027-04-20T08:00"), alarms.armed[Slot.HOLIDAY])
        clock.at = at("2027-04-20T08:00")
        sync.sync()
        expect("Amanhã é feriado")
        assertEquals("Tiradentes, quarta, 21 de abril", manager.activeNotifications.single().text)
        assertEquals(at("2027-04-30T08:00"), alarms.armed[Slot.HOLIDAY])
        clock.at = at("2027-04-20T12:00")
        sync.sync()
        expect("Amanhã é feriado")
        clock.at = at("2027-04-21T00:00")
        sync.sync()
        expect()
    }

    @Test
    fun feriadoDesligadoNosAjustesNaoAvisa() = runBlocking {
        settings.update { it.copy(holidays = false) }
        clock.at = at("2027-04-20T08:00")
        sync.sync()
        expect()
        assertNull(alarms.armed[Slot.HOLIDAY])
    }

    @Test
    fun falhaDeixaARedeDeSegurancaArmada() = runBlocking {
        repository.save(draft("Pagar a luz", "2026-12-29T15:10"))
        clock.at = at("2026-12-29T15:10")
        alarms.broken = true
        sync.sync()
        assertTrue(alarms.safety)
        expect()
        alarms.broken = false
        sync.sync(attempt = 1)
        expect("Pagar a luz")
        assertFalse(alarms.safety)
    }

    /** Do botão até o banco com o app de teste inteiro: receiver, injeção e alarmes de verdade. */
    @Test
    fun botoesDaNotificacaoFuncionamSemAbrirOApp() = runBlocking {
        fillSamples()
        val app = context.alertEntry
        val due = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES).minusMinutes(1)
        // Direto no banco, porque o app não deixa criar lembrete no passado.
        val file = AppDatabase.open(context)
        val (done, later) = listOf("Botão Feito", "Botão Em 1 hora").map { file.reminders().insert(Reminder(title = it, start = due, dueAt = due, handledAt = 0)) }
        file.close()
        app.alerts().sync()
        fun shown(id: Long) = manager.activeNotifications.find { it.tag == Notifier.REMINDER && it.id == id.toInt() }
        fun press(id: Long, label: String) = shown(id)!!.notification.actions.first { it.title == label }.actionIntent.send()
        waitFor("As duas deviam aparecer") { shown(done) != null && shown(later) != null }

        press(done, "Feito")
        waitFor("Feito não chegou ao banco") { runBlocking { app.reminders().reminder(done)?.completedAt != null } }
        press(later, "Em 1 hora")
        waitFor("Em 1 hora não chegou ao banco") { runBlocking { app.reminders().reminder(later)?.snoozedUntil != null } }
        waitFor("As notificações deviam sair") { shown(done) == null && shown(later) == null }
    }
}
