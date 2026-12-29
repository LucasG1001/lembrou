package tech.gomeslab.lembrou

import android.net.Uri
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import tech.gomeslab.lembrou.core.data.AppDatabase
import tech.gomeslab.lembrou.core.time.AppClock
import tech.gomeslab.lembrou.feature.backup.data.BackupError
import tech.gomeslab.lembrou.feature.backup.data.BackupRepository
import tech.gomeslab.lembrou.feature.reminder.data.ReminderRepository
import tech.gomeslab.lembrou.feature.reminder.domain.Draft
import tech.gomeslab.lembrou.feature.reminder.domain.Repeat
import tech.gomeslab.lembrou.feature.reminder.domain.RepeatUnit
import tech.gomeslab.lembrou.feature.settings.data.Settings
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID

/** Banco e ajustes próprios: nada aqui encosta no que está gravado no aparelho. */
@RunWith(AndroidJUnit4::class)
class BackupRepositoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val clock = object : AppClock() {
        var at: LocalDateTime = LocalDateTime.parse("2026-12-29T15:00")
        override fun millis() = at.atZone(zone).toInstant().toEpochMilli()
    }
    private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).addCallback(AppDatabase.FirstCategories).build()
    private val settings = freshSettings(context)
    private var changes = 0
    private val reminders = ReminderRepository(db, clock) {}
    private val backup = BackupRepository(context, db, settings, clock) { changes++ }
    private val file = File(context.cacheDir, "copia-${UUID.randomUUID()}.json")
    private val uri = Uri.fromFile(file)

    private fun draft(title: String, day: String, repeat: Repeat? = null) = Draft(title, date = LocalDate.parse(day), time = LocalTime.of(9, 0), repeat = repeat)

    @After
    fun close() {
        db.close()
        file.delete()
    }

    @Test
    fun guardaETrazTudoDeVolta() = runBlocking {
        val category = reminders.categories.first().first { it.name == "Contas" }
        reminders.save(category.copy(name = "Boletos"))
        val light = reminders.save(draft("Pagar a luz", "2026-12-30", Repeat(RepeatUnit.MONTH)).copy(categoryId = category.id, note = "Débito", early = listOf(60)))
        val once = reminders.save(draft("Buscar encomenda", "2026-12-31"))
        reminders.done(once.id, once.dueAt)
        settings.update { it.copy(holidays = false, alerts = it.alerts.copy(nagMinutes = 30)) }
        val before = backup.current()
        backup.export(uri)

        reminders.delete(light)
        reminders.save(draft("Entrou depois da cópia", "2027-01-10"))
        reminders.categories.first().forEach { reminders.delete(it) }
        settings.update { Settings() }

        clock.at = LocalDateTime.parse("2027-01-05T10:00")
        backup.restore(backup.read(uri))
        // Os vencidos de lá para cá não tocam todos de uma vez: contam como tratados agora.
        val expected = before.copy(exportedAt = clock.millis(), reminders = before.reminders.map { it.copy(handledAt = clock.millis()) })
        assertEquals(expected, backup.current())
        assertEquals("Pagar a luz", reminders.open.first().single().title)
        assertEquals(1, changes)
    }

    @Test
    fun oIdNovoNaoRepeteODaCopia() = runBlocking {
        val saved = reminders.save(draft("Da cópia", "2026-12-31"))
        val copy = backup.current().let { all -> all.copy(reminders = all.reminders.map { it.copy(id = 500) }) }
        reminders.delete(saved)
        backup.restore(copy)
        assertTrue(reminders.save(draft("Novo", "2026-12-31")).id > 500)
    }

    @Test
    fun erroNoMeioDeixaTudoComoEstava() = runBlocking {
        reminders.save(draft("Pagar a luz", "2026-12-30"))
        settings.update { it.copy(holidays = false) }
        val before = backup.current()
        // Dois lembretes com o mesmo número: a conferência recusaria, então vai direto ao banco, que também recusa.
        val broken = before.copy(settings = Settings(), reminders = before.reminders + before.reminders)
        assertTrue(runCatching { backup.restore(broken) }.isFailure)
        assertEquals(before, backup.current())
        assertEquals(0, changes)
    }

    @Test
    fun salvarPorCimaDeUmArquivoMaiorNaoDeixaSobra() = runBlocking {
        file.writeText("x".repeat(200_000))
        backup.export(uri)
        assertEquals(backup.current(), backup.read(uri))
    }

    @Test
    fun arquivoErradoNaoPassa() = runBlocking {
        file.writeText("isto não é uma cópia")
        assertTrue(runCatching { backup.read(uri) }.exceptionOrNull() is BackupError)
        file.writeText(" ".repeat(20_000_001))
        assertTrue(runCatching { backup.read(uri) }.exceptionOrNull()!!.message!!.contains("grande demais"))
    }
}
