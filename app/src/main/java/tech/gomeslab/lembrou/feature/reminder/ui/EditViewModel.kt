package tech.gomeslab.lembrou.feature.reminder.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import tech.gomeslab.lembrou.core.di.AppScope
import tech.gomeslab.lembrou.core.navigation.EditRoute
import tech.gomeslab.lembrou.core.time.AppClock
import tech.gomeslab.lembrou.feature.reminder.data.ReminderRepository
import tech.gomeslab.lembrou.feature.reminder.domain.Category
import tech.gomeslab.lembrou.feature.reminder.domain.DayTimes
import tech.gomeslab.lembrou.feature.reminder.domain.Draft
import tech.gomeslab.lembrou.feature.reminder.domain.DraftProblem
import tech.gomeslab.lembrou.feature.reminder.domain.Reminder
import tech.gomeslab.lembrou.feature.reminder.domain.problem
import tech.gomeslab.lembrou.feature.reminder.domain.toDraft
import tech.gomeslab.lembrou.feature.settings.data.SettingsStore
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject

data class EditState(
    val draft: Draft,
    val original: Reminder?,
    val changed: Boolean,
    val categories: List<Category>,
    val now: LocalDateTime,
    val times: DayTimes,
    val problem: DraftProblem?,
)

@HiltViewModel
class EditViewModel @Inject constructor(
    private val handle: SavedStateHandle,
    private val repository: ReminderRepository,
    private val clock: AppClock,
    private val settings: SettingsStore,
    @AppScope private val appScope: CoroutineScope,
) : ViewModel() {
    private val route = handle.toRoute<EditRoute>()
    private val original = MutableStateFlow<Reminder?>(null)
    private val first = MutableStateFlow<Draft?>(null)
    private val draft = MutableStateFlow<Draft?>(null)

    /** O problema só aparece depois da primeira tentativa de salvar. */
    private val tried = MutableStateFlow(false)

    /** Excluído em outro lugar enquanto o widget ainda mostrava. */
    private val _missing = MutableStateFlow(false)
    val missing = _missing.asStateFlow()

    init {
        viewModelScope.launch {
            val reminder = if (route.id == 0L) null else repository.reminder(route.id)
            _missing.value = route.id != 0L && reminder == null
            if (_missing.value) return@launch
            original.value = reminder
            first.value = reminder?.toDraft() ?: newDraft()
            // O texto digitado sobrevive ao Android encerrar o app em segundo plano.
            draft.value = handle.get<String>(DRAFT)?.let { Json.decodeFromString(Draft.serializer(), it) } ?: first.value
        }
    }

    /** Vindo do calendário, o dia já está escolhido. A hora sugerida é "cedo", se ainda não passou. */
    private suspend fun newDraft(): Draft {
        val day = route.date.ifEmpty { null }?.let(LocalDate::parse) ?: return Draft(route.title)
        val morning = settings.settings.first().times.morning
        return Draft(route.title, date = day, time = morning.takeIf { day.atTime(it) > clock.now() })
    }

    private val times = combine(clock.minutes, settings.settings) { _, settings -> settings.times }

    val state = combine(draft.filterNotNull(), original, repository.categories, times, tried) { draft, original, categories, times, tried ->
        val now = clock.now()
        EditState(draft, original, draft != first.value, categories, now, times, if (tried) draft.problem(now, original) else null)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun change(value: Draft) {
        draft.value = value
        handle[DRAFT] = Json.encodeToString(Draft.serializer(), value)
    }

    /** Devolve se salvou. */
    fun save(): Boolean {
        tried.value = true
        val value = draft.value ?: return false
        if (value.problem(clock.now(), original.value) != null) return false
        appScope.launch { repository.save(value, original.value?.id) }
        return true
    }

    fun delete() { original.value?.let { appScope.launch { repository.delete(it) } } }

    fun skip() { original.value?.let { appScope.launch { repository.skip(it.id, it.dueAt) } } }

    private companion object {
        const val DRAFT = "draft"
    }
}
