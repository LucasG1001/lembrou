package tech.gomeslab.lembrou.feature.backup.data

import kotlinx.serialization.Required
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import tech.gomeslab.lembrou.feature.reminder.domain.Category
import tech.gomeslab.lembrou.feature.reminder.domain.DoneEntry
import tech.gomeslab.lembrou.feature.reminder.domain.Reminder
import tech.gomeslab.lembrou.feature.settings.data.Settings

const val BACKUP_VERSION = 1
private const val APP = "lembrou"

/**
 * O arquivo inteiro. Os campos obrigatórios impedem que o `.json` de outro app passe por uma cópia vazia e
 * apague tudo. Campo novo precisa de valor padrão, para continuar abrindo cópias antigas.
 */
@Serializable
data class Backup(
    @Required val app: String = APP,
    @Required val version: Int = BACKUP_VERSION,
    val exportedAt: Long,
    val categories: List<Category>,
    val reminders: List<Reminder>,
    val done: List<DoneEntry>,
    val settings: Settings = Settings(),
)

class BackupError(override val message: String) : Exception(message)

private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }

fun Backup.toText(): String = json.encodeToString(Backup.serializer(), this)

/** Confere tudo antes de qualquer mudança: arquivo ruim não pode deixar o app pela metade. */
fun readBackup(text: String): Backup {
    val backup = try {
        json.decodeFromString(Backup.serializer(), text)
    } catch (_: IllegalArgumentException) {
        // Inclui texto que não é JSON, campo que falta e data que não existe.
        throw BackupError("O arquivo está danificado ou não é uma cópia do Lembrou.")
    }
    if (backup.app != APP) throw BackupError("Este arquivo não é uma cópia do Lembrou.")
    if (backup.version > BACKUP_VERSION) throw BackupError("Esta cópia é de uma versão mais nova do Lembrou. Atualize o app e tente de novo.")
    if (!backup.consistent()) throw BackupError("A cópia está incompleta e não dá para restaurar.")
    return backup
}

private fun Backup.consistent(): Boolean {
    val categoryIds = categories.map { it.id }.toSet()
    val reminderIds = reminders.map { it.id }.toSet()
    return categoryIds.size == categories.size && reminderIds.size == reminders.size && done.distinctBy { it.id }.size == done.size &&
        (categoryIds + reminderIds + done.map { it.id }).all { it > 0 } &&
        reminders.all { it.title.isNotBlank() && (it.categoryId == null || it.categoryId in categoryIds) && it.early.all { minutes -> minutes > 0 } && (it.repeat?.every ?: 1) in 1..99 } &&
        done.all { it.reminderId == null || it.reminderId in reminderIds } &&
        settings.alerts.nagMinutes in 1..24 * 60
}
