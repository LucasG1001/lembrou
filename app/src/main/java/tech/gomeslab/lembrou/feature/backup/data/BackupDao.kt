package tech.gomeslab.lembrou.feature.backup.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import tech.gomeslab.lembrou.feature.reminder.domain.Category
import tech.gomeslab.lembrou.feature.reminder.domain.DoneEntry
import tech.gomeslab.lembrou.feature.reminder.domain.Reminder

/** Tabelas inteiras, para a cópia de segurança. */
@Dao
interface BackupDao {
    @Query("SELECT * FROM Category") suspend fun categories(): List<Category>
    @Query("SELECT * FROM Reminder") suspend fun reminders(): List<Reminder>
    @Query("SELECT * FROM DoneEntry") suspend fun done(): List<DoneEntry>

    @Insert suspend fun putCategories(rows: List<Category>): List<Long>
    @Insert suspend fun putReminders(rows: List<Reminder>): List<Long>
    @Insert suspend fun putDone(rows: List<DoneEntry>): List<Long>

    @Query("DELETE FROM DoneEntry") suspend fun clearDone(): Int
    @Query("DELETE FROM Reminder") suspend fun clearReminders(): Int
    @Query("DELETE FROM Category") suspend fun clearCategories(): Int
}
