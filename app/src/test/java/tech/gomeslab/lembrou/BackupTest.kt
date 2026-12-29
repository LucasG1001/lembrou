package tech.gomeslab.lembrou

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import tech.gomeslab.lembrou.feature.alert.domain.AlertPrefs
import tech.gomeslab.lembrou.feature.backup.data.BACKUP_VERSION
import tech.gomeslab.lembrou.feature.backup.data.Backup
import tech.gomeslab.lembrou.feature.backup.data.BackupError
import tech.gomeslab.lembrou.feature.backup.data.readBackup
import tech.gomeslab.lembrou.feature.backup.data.toText
import tech.gomeslab.lembrou.feature.reminder.domain.Category
import tech.gomeslab.lembrou.feature.reminder.domain.DayTimes
import tech.gomeslab.lembrou.feature.reminder.domain.DoneEntry
import tech.gomeslab.lembrou.feature.reminder.domain.MagnetColor
import tech.gomeslab.lembrou.feature.reminder.domain.MagnetShape
import tech.gomeslab.lembrou.feature.reminder.domain.Repeat
import tech.gomeslab.lembrou.feature.reminder.domain.RepeatUnit
import tech.gomeslab.lembrou.feature.settings.data.Settings
import java.time.DayOfWeek
import java.time.LocalTime

class BackupTest {
    private val full = Backup(
        exportedAt = millis("2026-12-29T15:00"),
        categories = listOf(Category(7, "Contas", MagnetColor.YELLOW, MagnetShape.CIRCLE, 3)),
        reminders = listOf(
            reminder("2026-01-31T09:00", Repeat(RepeatUnit.MONTH, until = day("2027-06-30")), due = "2026-12-31T09:00", early = listOf(60, 1440), snoozed = "2027-01-02T10:30")
                .copy(categoryId = 7, note = "Débito\n\"com aspas\""),
            reminder("2026-12-20T08:00", Repeat(RepeatUnit.WEEK, 2, setOf(DayOfWeek.MONDAY)), id = 2).copy(completedAt = millis("2026-12-21T08:00")),
        ),
        done = listOf(
            DoneEntry(4, 2, "Remédio", "Saúde", MagnetColor.GREEN, MagnetShape.HEART, at("2026-12-20T08:00"), millis("2026-12-20T08:05")),
            DoneEntry(5, null, "Excluído depois", dueAt = at("2026-12-20T08:00"), doneAt = 1),
        ),
        settings = Settings(AlertPrefs(15, false, LocalTime.of(23, 30), LocalTime.of(6, 45)), DayTimes(LocalTime.of(7, 15)), holidays = false),
    )

    private fun refused(text: String) = assertThrows(BackupError::class.java) { readBackup(text) }.message

    @Test
    fun `volta igual`() = assertEquals(full, readBackup(full.toText()))

    @Test
    fun `vazia tambem vale`() {
        val empty = Backup(exportedAt = 1, categories = emptyList(), reminders = emptyList(), done = emptyList())
        assertEquals(empty, readBackup(empty.toText()))
    }

    @Test
    fun `abre copia mais simples e ignora o que nao conhece`() {
        val text = """{"app":"lembrou","version":1,"exportedAt":5,"categories":[],"done":[],"novo":{"a":1},
            "reminders":[{"id":1,"title":"Pagar a luz","start":"2026-12-30T09:00","handledAt":5}]}"""
        assertEquals(reminder("2026-12-30T09:00").copy(title = "Pagar a luz", handledAt = 5, createdAt = 5), readBackup(text).reminders.single())
        assertEquals(Settings(), readBackup(text).settings)
    }

    @Test
    fun `recusa o que nao e copia do Lembrou`() {
        listOf(
            "", "oi", "[]", "{}", full.toText().dropLast(40),
            // O `dados.json` do Treinos também tem versão e data.
            """{"version":1,"exportedAt":5,"exercises":[],"done":[]}""",
            full.toText().replace("2026-12-31T09:00", "2026-02-31T09:00"),
            full.toText().replace("\"YELLOW\"", "\"VERMELHO\""),
        ).forEach { assertEquals(it.take(60), "O arquivo está danificado ou não é uma cópia do Lembrou.", refused(it)) }
        assertEquals("Este arquivo não é uma cópia do Lembrou.", refused(full.copy(app = "treinos").toText()))
        assertTrue(refused(full.copy(version = BACKUP_VERSION + 1).toText())!!.contains("versão mais nova"))
    }

    @Test
    fun `recusa copia que o banco nao aceitaria`() {
        val (first, second) = full.reminders
        listOf(
            full.copy(categories = emptyList()),
            full.copy(categories = full.categories + full.categories),
            full.copy(reminders = listOf(first)),
            full.copy(reminders = listOf(first, second, second)),
            full.copy(reminders = listOf(first.copy(id = 0), second)),
            full.copy(reminders = listOf(first.copy(title = " "), second)),
            full.copy(reminders = listOf(first.copy(early = listOf(0)), second)),
            full.copy(reminders = listOf(first, second.copy(repeat = Repeat(RepeatUnit.DAY, 0)))),
            full.copy(done = full.done + full.done),
            full.copy(settings = Settings(AlertPrefs(nagMinutes = 0))),
        ).forEachIndexed { index, broken -> assertEquals("caso $index", "A cópia está incompleta e não dá para restaurar.", refused(broken.toText())) }
    }
}
