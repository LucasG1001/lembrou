package tech.gomeslab.lembrou.feature.reminder.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import tech.gomeslab.lembrou.core.data.AppDatabase
import tech.gomeslab.lembrou.core.time.AppClock
import tech.gomeslab.lembrou.feature.reminder.domain.Category
import tech.gomeslab.lembrou.feature.reminder.domain.DoneEntry
import tech.gomeslab.lembrou.feature.reminder.domain.Draft
import tech.gomeslab.lembrou.feature.reminder.domain.Reminder
import tech.gomeslab.lembrou.feature.reminder.domain.advance
import tech.gomeslab.lembrou.feature.reminder.domain.reopen
import tech.gomeslab.lembrou.feature.reminder.domain.snooze
import tech.gomeslab.lembrou.feature.reminder.domain.toReminder
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

/** Chamado depois de toda mudança nos lembretes: alarmes, notificações e widget seguem o banco. */
fun interface RemindersChanged {
    suspend operator fun invoke()
}

@Singleton
class ReminderRepository @Inject constructor(
    private val db: AppDatabase,
    private val clock: AppClock,
    private val changed: RemindersChanged,
) {
    private val dao = db.reminders()

    val open: Flow<List<Reminder>> = dao.open()
    val categories: Flow<List<Category>> = dao.categories()
    val done: Flow<List<DoneEntry>> = dao.done(DONE_LIMIT)

    suspend fun reminder(id: Long): Reminder? = dao.reminder(id)

    suspend fun save(draft: Draft, id: Long? = null): Reminder = saveAll(listOf(draft), id).single()

    suspend fun saveAll(drafts: List<Draft>, id: Long? = null): List<Reminder> = change {
        val old = id?.let { dao.reminder(it) }
        drafts.map { draft ->
            val reminder = draft.toReminder(clock.now(), clock.millis(), old)
            if (old == null) reminder.copy(id = dao.insert(reminder)) else reminder.also { dao.update(it) }
        }
    }

    /**
     * `due` é a vez que a pessoa estava vendo. Tocar em Feito na notificação e no widget ao mesmo tempo
     * não pode dar como feita também a vez seguinte.
     */
    suspend fun done(id: Long, due: LocalDateTime): Long? = change {
        val reminder = current(id, due) ?: return@change null
        val category = reminder.categoryId?.let { dao.category(it) }
        dao.update(reminder.advance(clock.now(), clock.millis()))
        dao.insert(
            DoneEntry(
                reminderId = id, title = reminder.title, categoryName = category?.name, color = category?.color,
                shape = category?.shape, dueAt = reminder.dueAt, doneAt = clock.millis(),
            ),
        )
    }

    suspend fun skip(id: Long, due: LocalDateTime) = change {
        current(id, due)?.let { dao.update(it.advance(clock.now(), clock.millis())) }
    }

    suspend fun snooze(id: Long, due: LocalDateTime, until: LocalDateTime) = change {
        current(id, due)?.let { dao.update(it.snooze(until, clock.millis())) }
    }

    /** Desfaz um "Feito": sai do histórico e, se o lembrete ainda existe, volta para aquela vez. */
    suspend fun undoDone(entryId: Long) = change {
        val entry = dao.doneEntry(entryId) ?: return@change
        entry.reminderId?.let { dao.reminder(it) }?.let { dao.update(it.reopen(entry.dueAt, clock.millis())) }
        dao.deleteDone(entryId)
    }

    suspend fun restore(reminder: Reminder) = change { dao.update(reminder) }

    suspend fun delete(reminder: Reminder) = change { dao.delete(reminder) }

    suspend fun undoDelete(reminder: Reminder) = change { dao.insert(reminder) }

    suspend fun forgetDone(entryId: Long): Int = dao.deleteDone(entryId)

    suspend fun save(category: Category) = change {
        if (category.id == 0L) dao.insert(category.copy(position = dao.nextCategoryPosition())) else dao.update(category).toLong()
    }

    suspend fun delete(category: Category) = change { dao.delete(category) }

    private suspend fun current(id: Long, due: LocalDateTime) = dao.reminder(id)?.takeIf { it.completedAt == null && it.dueAt == due }

    private suspend fun <T> change(block: suspend () -> T): T = db.withTransaction { block() }.also { changed() }

    private companion object {
        const val DONE_LIMIT = 500
    }
}
