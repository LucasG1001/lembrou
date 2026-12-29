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
import tech.gomeslab.lembrou.feature.reminder.data.ReminderRepository
import tech.gomeslab.lembrou.feature.reminder.domain.Category
import tech.gomeslab.lembrou.feature.reminder.domain.DayTimes
import tech.gomeslab.lembrou.feature.reminder.domain.Draft
import tech.gomeslab.lembrou.feature.reminder.domain.Reminder
import tech.gomeslab.lembrou.feature.reminder.domain.Section
import tech.gomeslab.lembrou.feature.reminder.domain.ringsAt
import tech.gomeslab.lembrou.feature.reminder.domain.sections
import tech.gomeslab.lembrou.feature.reminder.domain.text
import java.time.LocalDateTime
import javax.inject.Inject

data class ListState(
    val now: LocalDateTime,
    val sections: Map<Section, List<Reminder>>,
    val categories: List<Category>,
    val filter: Category?,
    val times: DayTimes,
    /** Já marcados como feitos, ainda caindo da porta. */
    val falling: Set<Reminder>,
    val any: Boolean,
)

/** Mensagem do rodapé, com o que o botão Desfazer faz. */
class Notice(val text: String, val undo: (suspend () -> Unit)?)

/** Tempo do bilhete caindo. A gravação espera isso, senão a linha some antes. */
const val FALL_MILLIS = 320

@HiltViewModel
class ListViewModel @Inject constructor(
    private val repository: ReminderRepository,
    private val clock: AppClock,
    @AppScope private val appScope: CoroutineScope,
) : ViewModel() {
    private val filter = MutableStateFlow<Long?>(null)
    private val falling = MutableStateFlow(emptySet<Reminder>())
    private val _notices = Channel<Notice>(Channel.BUFFERED)
    val notices = _notices.receiveAsFlow()

    val state = combine(repository.open, repository.categories, clock.minutes, filter, falling) { open, categories, _, filter, falling ->
        val chosen = categories.find { it.id == filter }
        val now = clock.now()
        ListState(
            now, sections(if (chosen == null) open else open.filter { it.categoryId == chosen.id }, now),
            categories, chosen, DayTimes(), falling, open.isNotEmpty(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun filter(category: Category?) { filter.value = category?.id }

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
