package tech.gomeslab.lembrou

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import tech.gomeslab.lembrou.core.data.AppDatabase
import tech.gomeslab.lembrou.core.di.appEntry
import tech.gomeslab.lembrou.feature.reminder.domain.DoneEntry
import tech.gomeslab.lembrou.feature.reminder.domain.Reminder
import tech.gomeslab.lembrou.feature.reminder.domain.Repeat
import tech.gomeslab.lembrou.feature.reminder.domain.RepeatUnit
import tech.gomeslab.lembrou.feature.settings.data.Settings
import tech.gomeslab.lembrou.feature.settings.data.SettingsStore
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.UUID

private const val FIRST_CATEGORIES = 5

fun shell(command: String) = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command).let {
    ParcelFileDescriptor.AutoCloseInputStream(it).use { out -> out.readBytes() }
}

/** O que a pessoa liberaria no primeiro uso. */
fun allowAlerts() {
    val name = InstrumentationRegistry.getInstrumentation().targetContext.packageName
    InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(name, Manifest.permission.POST_NOTIFICATIONS)
    shell("dumpsys deviceidle whitelist +$name")
}

/** Ajustes numa pasta própria: o arquivo do app pode estar aberto neste mesmo processo. */
fun freshSettings(context: Context) = SettingsStore(object : ContextWrapper(context) {
    private val folder = File(context.cacheDir, "ajustes-${UUID.randomUUID()}")
    override fun createDeviceProtectedStorageContext(): Context = this
    override fun getFilesDir() = folder
})

/** Troca tudo o que há no app de teste (.debug) pelos mesmos exemplos de sempre. */
fun fillSamples() = runBlocking {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    allowAlerts()
    context.appEntry.settings().update { Settings() }
    val db = AppDatabase.open(context)
    val dao = db.reminders()
    dao.openNow().forEach { dao.delete(it) }
    dao.done(Int.MAX_VALUE).first().forEach { dao.deleteDone(it.id) }
    dao.categories().first().drop(FIRST_CATEGORIES).forEach { dao.delete(it) }
    val categories = dao.categories().first().associate { it.name to it.id }
    val now = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES)
    val today = now.toLocalDate()
    val millis = System.currentTimeMillis()
    fun item(title: String, category: String?, due: LocalDateTime, repeat: Repeat? = null, note: String = "", snoozed: LocalDateTime? = null) =
        Reminder(title = title, note = note, categoryId = categories[category], start = due, repeat = repeat, dueAt = due, snoozedUntil = snoozed, handledAt = millis)
    listOf(
        item("Pagar a luz", "Contas", now.minusMinutes(20), Repeat(RepeatUnit.MONTH)),
        item("Tomar o antibiótico", "Saúde", today.plusDays(1).atTime(8, 0), Repeat(RepeatUnit.DAY, until = today.plusDays(6))),
        item("Buscar encomenda na portaria", "Casa", today.plusDays(1).atTime(14, 0)),
        item("Ligar para a Ana", "Pessoal", today.atTime(9, 0), snoozed = today.plusDays(1).atTime(19, 0)),
        item("Enviar relatório da semana", "Trabalho", today.plusDays(3).atTime(16, 30), Repeat(RepeatUnit.WEEK, weekdays = setOf(DayOfWeek.FRIDAY))),
        item("Trocar o filtro da água", null, today.plusDays(5).atTime(10, 0), Repeat(RepeatUnit.MONTH, 6)),
        item("Aniversário da mãe", "Pessoal", today.plusDays(40).atTime(8, 0), Repeat(RepeatUnit.YEAR)),
    ).forEach { dao.insert(it) }
    listOf("Regar as plantas" to "Casa", "Pagar o cartão" to "Contas").forEachIndexed { index, (title, name) ->
        val category = dao.category(categories.getValue(name))!!
        dao.insert(DoneEntry(reminderId = null, title = title, categoryName = name, color = category.color, shape = category.shape, dueAt = now.minusHours(3), doneAt = millis - 3_600_000L * (index * 22 + 2)))
    }
    db.close()
}

/** Deixa os exemplos no app para olhar as telas. Só roda pedindo: `-e sample true`. */
@RunWith(AndroidJUnit4::class)
class SampleData {
    @Test
    fun fill() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("sample") == "true")
        fillSamples()
    }
}
