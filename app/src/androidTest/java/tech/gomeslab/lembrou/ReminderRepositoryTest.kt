package tech.gomeslab.lembrou

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import tech.gomeslab.lembrou.core.data.AppDatabase
import tech.gomeslab.lembrou.core.time.AppClock
import tech.gomeslab.lembrou.feature.reminder.data.ReminderRepository
import tech.gomeslab.lembrou.feature.reminder.domain.Draft
import tech.gomeslab.lembrou.feature.reminder.domain.MonthDay
import tech.gomeslab.lembrou.feature.reminder.domain.Repeat
import tech.gomeslab.lembrou.feature.reminder.domain.RepeatUnit
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Banco em memória: nada aqui encosta no que está gravado no aparelho. */
@RunWith(AndroidJUnit4::class)
class ReminderRepositoryTest {
    private val clock = object : AppClock() {
        var at: LocalDateTime = LocalDateTime.parse("2026-12-29T15:00")
        override fun millis() = at.atZone(zone).toInstant().toEpochMilli()
    }
    private var changes = 0
    private val db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, AppDatabase::class.java)
        .addCallback(AppDatabase.FirstCategories).build()
    private val repository = ReminderRepository(db, clock) { changes++ }

    private val tomorrow = Draft("Pagar a luz", date = LocalDate.parse("2026-12-30"), time = LocalTime.of(9, 0))
    private val daily = Draft("Remédio", date = LocalDate.parse("2026-12-29"), time = LocalTime.of(20, 0), repeat = Repeat(RepeatUnit.DAY))

    @After
    fun close() = db.close()

    @Test
    fun gravaELeTudoIgual() = runBlocking {
        val category = repository.categories.first().first { it.name == "Contas" }
        val repeat = Repeat(RepeatUnit.WEEK, 2, setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), MonthDay.SAME_DAY, LocalDate.parse("2027-06-30"))
        val saved = repository.save(tomorrow.copy(note = "Débito", categoryId = category.id, repeat = repeat, early = listOf(1440, 60)))
        assertEquals(saved, repository.reminder(saved.id))
        assertEquals(listOf(60, 1440), saved.early)
        assertEquals(LocalDateTime.parse("2027-01-01T09:00"), saved.dueAt)
        assertEquals(1, changes)
    }

    @Test
    fun feitoDuasVezesNaMesmaVezContaUma() = runBlocking {
        val saved = repository.save(daily)
        assertNotNull(repository.done(saved.id, saved.dueAt))
        assertNull(repository.done(saved.id, saved.dueAt))
        assertEquals(LocalDateTime.parse("2026-12-30T20:00"), repository.reminder(saved.id)?.dueAt)
        assertEquals(1, repository.done.first().size)
    }

    @Test
    fun desfazerFeitoVoltaParaAMesmaVez() = runBlocking {
        val once = repository.save(tomorrow)
        val entry = repository.done(once.id, once.dueAt)!!
        assertTrue(repository.open.first().isEmpty())
        repository.undoDone(entry)
        assertEquals(once.dueAt, repository.open.first().single().dueAt)
        assertTrue(repository.done.first().isEmpty())
    }

    @Test
    fun pularNaoEntraNoHistoricoEAdiarVezAntigaNaoVale() = runBlocking {
        val saved = repository.save(daily)
        repository.skip(saved.id, saved.dueAt)
        assertTrue(repository.done.first().isEmpty())
        repository.snooze(saved.id, saved.dueAt, LocalDateTime.parse("2026-12-29T22:00"))
        assertNull(repository.reminder(saved.id)?.snoozedUntil)
    }

    @Test
    fun excluirCategoriaELembreteGuardaOHistorico() = runBlocking {
        val category = repository.categories.first().first { it.name == "Contas" }
        val saved = repository.save(daily.copy(categoryId = category.id))
        repository.done(saved.id, saved.dueAt)
        repository.delete(category)
        assertNull(repository.reminder(saved.id)?.categoryId)
        repository.delete(repository.reminder(saved.id)!!)
        val entry = repository.done.first().single()
        assertNull(entry.reminderId)
        assertEquals("Contas", entry.categoryName)
    }
}
