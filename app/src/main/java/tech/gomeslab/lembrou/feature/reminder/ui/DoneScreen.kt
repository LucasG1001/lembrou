package tech.gomeslab.lembrou.feature.reminder.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import tech.gomeslab.lembrou.core.di.AppScope
import tech.gomeslab.lembrou.core.time.AppClock
import tech.gomeslab.lembrou.core.ui.components.Magnet
import tech.gomeslab.lembrou.core.ui.components.Muted
import tech.gomeslab.lembrou.core.ui.components.SectionTitle
import tech.gomeslab.lembrou.core.ui.components.TopRow
import tech.gomeslab.lembrou.core.ui.theme.PlainMagnet
import tech.gomeslab.lembrou.core.ui.theme.Sizes
import tech.gomeslab.lembrou.core.ui.theme.Space
import tech.gomeslab.lembrou.core.ui.theme.face
import tech.gomeslab.lembrou.feature.reminder.data.ReminderRepository
import tech.gomeslab.lembrou.feature.reminder.domain.DoneEntry
import tech.gomeslab.lembrou.feature.reminder.domain.MagnetShape
import tech.gomeslab.lembrou.feature.reminder.domain.capitalized
import tech.gomeslab.lembrou.feature.reminder.domain.text
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject

data class DoneItem(val entry: DoneEntry, val time: LocalTime, val canReopen: Boolean)

data class DoneState(val today: LocalDate, val days: Map<LocalDate, List<DoneItem>>)

@HiltViewModel
class DoneViewModel @Inject constructor(
    private val repository: ReminderRepository, clock: AppClock, @AppScope private val appScope: CoroutineScope,
) : ViewModel() {
    val state = combine(repository.done, clock.minutes) { entries, now ->
        val seen = mutableSetOf<Long>()
        val days = entries.groupBy({ Instant.ofEpochMilli(it.doneAt).atZone(clock.zone).toLocalDate() }) { entry ->
            // Só a vez mais recente de cada lembrete pode voltar: reabrir uma antiga desfaria as seguintes.
            val latest = entry.reminderId?.let(seen::add) ?: false
            DoneItem(entry, Instant.ofEpochMilli(entry.doneAt).atZone(clock.zone).toLocalTime(), latest)
        }
        DoneState(now.toLocalDate(), days)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun reopen(entry: DoneEntry) { appScope.launch { repository.undoDone(entry.id) } }
}

@Composable
fun DoneScreen(onBack: () -> Unit, viewModel: DoneViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val current = state ?: return
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = Sizes.content)) {
            TopRow("Feitos", onBack)
            if (current.days.isEmpty()) Muted("O que você marcar como feito aparece aqui, e dá para reabrir se marcar por engano.", Modifier.padding(Space.lg))
            LazyColumn(contentPadding = PaddingValues(start = Space.lg, end = Space.sm, bottom = Space.xl)) {
                current.days.forEach { (day, items) ->
                    item(day.toString()) { SectionTitle(day.text(current.today).capitalized(), Modifier.padding(top = Space.base, bottom = Space.xs)) }
                    items(items, { it.entry.id }) { Entry(it, Modifier.animateItem()) { viewModel.reopen(it.entry) } }
                }
            }
        }
    }
}

@Composable
private fun Entry(item: DoneItem, modifier: Modifier, onReopen: () -> Unit) = Row(
    modifier.fillMaxWidth().heightIn(min = 60.dp), Arrangement.spacedBy(Space.md), Alignment.CenterVertically,
) {
    val entry = item.entry
    Magnet(entry.color?.face ?: PlainMagnet, entry.shape ?: MagnetShape.CIRCLE, checked = true)
    Column(Modifier.weight(1f)) {
        Text(entry.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Muted("Feito às ${item.time.text()}")
    }
    if (item.canReopen) TextButton(onReopen) { Text("Reabrir", style = MaterialTheme.typography.labelLarge) }
}
