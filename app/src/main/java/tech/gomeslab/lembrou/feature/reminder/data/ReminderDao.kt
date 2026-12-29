package tech.gomeslab.lembrou.feature.reminder.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import tech.gomeslab.lembrou.feature.reminder.domain.Category
import tech.gomeslab.lembrou.feature.reminder.domain.DoneEntry
import tech.gomeslab.lembrou.feature.reminder.domain.Reminder

/** Com este KSP, função suspend que altera dados precisa devolver Int ou Long. */
@Dao
interface ReminderDao {
    @Query("SELECT * FROM Reminder WHERE completedAt IS NULL")
    fun open(): Flow<List<Reminder>>

    @Query("SELECT * FROM Reminder WHERE completedAt IS NULL")
    suspend fun openNow(): List<Reminder>

    @Query("SELECT * FROM Reminder WHERE id = :id")
    suspend fun reminder(id: Long): Reminder?

    /** Só o que tocou muda, e só esta coluna: a pessoa pode estar mexendo no lembrete ao mesmo tempo. */
    @Query("UPDATE Reminder SET handledAt = :now WHERE id IN (:ids)")
    suspend fun markHandled(ids: List<Long>, now: Long): Int

    /** Relógio voltou no tempo: o que foi tratado "no futuro" passa a contar como tratado agora. */
    @Query("UPDATE Reminder SET handledAt = :now WHERE handledAt > :now")
    suspend fun clampHandled(now: Long): Int

    @Insert
    suspend fun insert(reminder: Reminder): Long

    @Update
    suspend fun update(reminder: Reminder): Int

    @Update
    suspend fun update(reminders: List<Reminder>): Int

    @Delete
    suspend fun delete(reminder: Reminder): Int

    @Query("SELECT * FROM Category ORDER BY position, id")
    fun categories(): Flow<List<Category>>

    @Query("SELECT * FROM Category")
    suspend fun categoriesNow(): List<Category>

    @Query("SELECT * FROM Category WHERE id = :id")
    suspend fun category(id: Long): Category?

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM Category")
    suspend fun nextCategoryPosition(): Int

    @Insert
    suspend fun insert(category: Category): Long

    @Update
    suspend fun update(category: Category): Int

    @Delete
    suspend fun delete(category: Category): Int

    @Query("SELECT * FROM DoneEntry ORDER BY doneAt DESC, id DESC LIMIT :limit")
    fun done(limit: Int): Flow<List<DoneEntry>>

    @Query("SELECT * FROM DoneEntry WHERE id = :id")
    suspend fun doneEntry(id: Long): DoneEntry?

    @Insert
    suspend fun insert(entry: DoneEntry): Long

    @Query("DELETE FROM DoneEntry WHERE id = :id")
    suspend fun deleteDone(id: Long): Int
}
