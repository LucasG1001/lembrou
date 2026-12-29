package tech.gomeslab.lembrou.feature.reminder.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import tech.gomeslab.lembrou.core.di.AppScope
import tech.gomeslab.lembrou.core.time.AppClock
import tech.gomeslab.lembrou.feature.alert.data.HealthReader
import tech.gomeslab.lembrou.feature.alert.domain.troubles
import tech.gomeslab.lembrou.feature.calendar.domain.holidaysBetween
import tech.gomeslab.lembrou.feature.reminder.data.ReminderRepository
import tech.gomeslab.lembrou.feature.reminder.domain.Category
import tech.gomeslab.lembrou.feature.reminder.domain.DayTimes
import tech.gomeslab.lembrou.feature.reminder.domain.Draft
import tech.gomeslab.lembrou.feature.reminder.domain.ListItem
import tech.gomeslab.lembrou.feature.reminder.domain.Reminder
import tech.gomeslab.lembrou.feature.reminder.domain.Section
import tech.gomeslab.lembrou.feature.reminder.domain.ringsAt
import tech.gomeslab.lembrou.feature.reminder.domain.sections
import tech.gomeslab.lembrou.feature.reminder.domain.text
import tech.gomeslab.lembrou.feature.settings.data.SettingsStore
import java.time.LocalDateTime
import javax.inject.Inject

data class ListState(
    val now: LocalDateTime,
    val sections: Map<Section, List<ListItem>>,
    val categories: List<Category>,
    val filter: Category?,
    val times: DayTimes,
    /** Já marcados como feitos, ainda caindo da porta. */
    val falling: Set<Reminder>,
    val any: Boolean,
    /** Algo no celular pode impedir os avisos. */
    val atRisk: Boolean,
)

/** Mensagem do rodapé, com o que o botão Desfazer faz. */
class Notice(val text: String, val undo: (suspend () -> Unit)?)

/** Tempo do bilhete caindo. A gravação espera isso, senão a linha some antes. */
const val FALL_MILLIS = 320

@HiltViewModel
class ListViewModel @Inject constructor(
    private val repository: ReminderRepository,
    private val clock: AppClock,
    private val settings: SettingsStore,
    private val health: HealthReader,
    @AppScope private val appScope: CoroutineScope,
) : ViewModel() {
    private val filter = MutableStateFlow<Long?>(null)
    private val falling = MutableStateFlow(emptySet<Reminder>())
    private val atRisk = MutableStateFlow(false)
    private val _notices = Channel<Notice>(Channel.BUFFERED)
    val notices = _notices.receiveAsFlow()

    private val around = combine(clock.minutes, settings.settings, atRisk) { _, settings, atRisk -> settings to atRisk }

    val state = combine(repository.open, repository.categories, around, filter, falling) { open, categories, (settings, atRisk), filter, falling ->
        val chosen = categories.find { it.id == filter }
        val now = clock.now()
        val today = now.toLocalDate()
        val holidays = if (settings.holidays && chosen == null) holidaysBetween(today, today.plusDays(7)) else emptyList()
        ListState(
            now, sections(if (chosen == null) open else open.filter { it.categoryId == chosen.id }, holidays, now),
            categories, chosen, settings.times, falling, open.isNotEmpty(), atRisk,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun filter(category: Category?) { filter.value = category?.id }

    fun checkHealth() { atRisk.value = health.read().troubles().any { it.serious } }

    fun done(reminder: Reminder) {
        if (reminder in falling.value) return
        falling.update { it + reminder }
        appScope.launch {
            delay(FALL_MILLIS.toLong())
            val entry = repository.done(reminder.id, reminder.dueAt)
            falling.update { it - reminder }
            if (entry != null) say("Feito." + nextText(reminder.id)) { repository.undoDone(entry) }
        }
    }

    fun skip(reminder: Reminder) = appScope.launch {
        repository.skip(reminder.id, reminder.dueAt)
        say("Pulado." + nextText(reminder.id)) { repository.restore(reminder) }
    }

    fun snooze(reminder: Reminder, until: LocalDateTime) = appScope.launch {
        repository.snooze(reminder.id, reminder.dueAt, until)
        say("Adiado para ${until.text(clock.now().toLocalDate())}.") { repository.restore(reminder) }
    }

    fun create(title: String, at: LocalDateTime) = appScope.launch {
        val saved = repository.save(Draft(title, categoryId = filter.value, date = at.toLocalDate(), time = at.toLocalTime()))
        say("Salvo para ${saved.ringsAt.text(clock.now().toLocalDate())}.") { repository.delete(saved) }
    }

    fun undo(notice: Notice) { appScope.launch { notice.undo?.invoke() } }

    private suspend fun nextText(id: Long): String {
        val next = repository.reminder(id)?.takeIf { it.completedAt == null } ?: return ""
        return " Próxima vez: ${next.dueAt.text(clock.now().toLocalDate())}."
    }

    private fun say(text: String, undo: suspend () -> Unit) { _notices.trySend(Notice(text, undo)) }
}
