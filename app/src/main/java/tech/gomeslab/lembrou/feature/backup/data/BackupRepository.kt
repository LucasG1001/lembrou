package tech.gomeslab.lembrou.feature.backup.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import tech.gomeslab.lembrou.core.data.AppDatabase
import tech.gomeslab.lembrou.core.time.AppClock
import tech.gomeslab.lembrou.feature.reminder.data.RemindersChanged
import tech.gomeslab.lembrou.feature.settings.data.SettingsStore
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackupRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val settings: SettingsStore,
    private val clock: AppClock,
    private val changed: RemindersChanged,
) {
    private val dao = db.backup()

    suspend fun current(): Backup {
        val current = settings.settings.first()
        return db.withTransaction { Backup(exportedAt = clock.millis(), categories = dao.categories(), reminders = dao.reminders(), done = dao.done(), settings = current) }
    }

    suspend fun export(uri: Uri) = withContext(Dispatchers.IO) {
        val text = current().toText()
        // "wt" trunca: ao salvar por cima de um arquivo maior sobraria lixo no fim.
        val out = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("O Android não abriu o arquivo")
        out.use { it.write(text.toByteArray()) }
    }

    /** Só lê e confere. Quem troca os dados é `restore`, depois de a pessoa confirmar. */
    suspend fun read(uri: Uri): Backup = withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(uri) ?: throw IOException("O Android não abriu o arquivo")
        val bytes = input.use { it.readNBytes(MAX_BYTES + 1) }
        if (bytes.size > MAX_BYTES) throw BackupError("O arquivo é grande demais para ser uma cópia do Lembrou.")
        readBackup(bytes.decodeToString())
    }

    /** Troca tudo de uma vez: ou entra a cópia inteira, ou fica como estava. */
    suspend fun restore(backup: Backup) {
        val now = clock.millis()
        db.withTransaction {
            dao.clearDone(); dao.clearReminders(); dao.clearCategories()
            dao.putCategories(backup.categories)
            // O que venceu desde a cópia aparece como atrasado, mas não toca tudo de uma vez agora.
            dao.putReminders(backup.reminders.map { it.copy(handledAt = now) })
            dao.putDone(backup.done)
            // Por último e aqui dentro: se os ajustes não gravarem, os lembretes também voltam ao que eram.
            settings.update { backup.settings }
        }
        changed()
    }

    private companion object {
        const val MAX_BYTES = 20_000_000
    }
}
