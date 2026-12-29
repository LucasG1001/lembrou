package tech.gomeslab.lembrou.feature.settings.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import tech.gomeslab.lembrou.core.di.AppScope
import tech.gomeslab.lembrou.core.ui.components.Choice
import tech.gomeslab.lembrou.core.ui.components.Choices
import tech.gomeslab.lembrou.core.ui.components.Group
import tech.gomeslab.lembrou.core.ui.components.Muted
import tech.gomeslab.lembrou.core.ui.components.Page
import tech.gomeslab.lembrou.core.ui.components.SwitchRow
import tech.gomeslab.lembrou.core.ui.components.TimeDialog
import tech.gomeslab.lembrou.core.ui.components.ValueRow
import tech.gomeslab.lembrou.feature.alert.data.AlertSync
import tech.gomeslab.lembrou.feature.alert.ui.open
import tech.gomeslab.lembrou.feature.alert.ui.soundSettings
import tech.gomeslab.lembrou.feature.backup.ui.BackupGroup
import tech.gomeslab.lembrou.feature.reminder.domain.text
import tech.gomeslab.lembrou.feature.settings.data.Settings
import tech.gomeslab.lembrou.feature.settings.data.SettingsStore
import tech.gomeslab.lembrou.feature.widget.WidgetReceiver
import java.time.LocalTime
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val store: SettingsStore, private val alerts: AlertSync, @AppScope private val appScope: CoroutineScope,
) : ViewModel() {
    val settings = store.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Mudou o ritmo, mudam os alarmes já armados. */
    fun change(change: (Settings) -> Settings) {
        appScope.launch {
            store.update(change)
            alerts.sync()
        }
    }
}

private val NAGS = listOf(5 to "5 min", 10 to "10 min", 15 to "15 min", 30 to "30 min", 60 to "1 hora")

/** Cada horário ajustável: como ler e como trocar. */
private enum class Moment(val label: String, val get: (Settings) -> LocalTime, val set: (Settings, LocalTime) -> Settings) {
    QUIET_START("Começa", { it.alerts.quietStart }, { all, time -> all.copy(alerts = all.alerts.copy(quietStart = time)) }),
    QUIET_END("Termina", { it.alerts.quietEnd }, { all, time -> all.copy(alerts = all.alerts.copy(quietEnd = time)) }),
    MORNING("Cedo", { it.times.morning }, { all, time -> all.copy(times = all.times.copy(morning = time)) }),
    AFTERNOON("À tarde", { it.times.afternoon }, { all, time -> all.copy(times = all.times.copy(afternoon = time)) }),
    EVENING("À noite", { it.times.evening }, { all, time -> all.copy(times = all.times.copy(evening = time)) }),
}

@Composable
fun SettingsScreen(onBack: () -> Unit, onCheck: () -> Unit, onCategories: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.settings.collectAsStateWithLifecycle()
    val current = state ?: return
    val context = LocalContext.current
    var picking by remember { mutableStateOf<Moment?>(null) }

    @Composable
    fun Times(vararg moments: Moment) = Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        moments.forEach { ValueRow(it.label, it.get(current).text(), { picking = it }) }
    }

    Page("Ajustes", onBack) {
        Group("Avisos") {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                ValueRow("Os avisos estão funcionando?", "Conferir", onCheck)
                ValueRow("Som e vibração", "Mudar", { context.open(soundSettings(context)) })
            }
            Text("Repetir até eu responder, a cada", style = MaterialTheme.typography.titleMedium)
            Choices {
                NAGS.forEach { (minutes, label) ->
                    Choice(label, current.alerts.nagMinutes == minutes, { viewModel.change { it.copy(alerts = it.alerts.copy(nagMinutes = minutes)) } })
                }
            }
        }
        Group("Pausa da noite") {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SwitchRow("Segurar as repetições", current.alerts.quietOn) { on -> viewModel.change { it.copy(alerts = it.alerts.copy(quietOn = on)) } }
                if (current.alerts.quietOn) Times(Moment.QUIET_START, Moment.QUIET_END)
            }
            Muted("O primeiro aviso toca na hora marcada, mesmo de madrugada. Só as repetições esperam a manhã.")
        }
        Group("Feriados") {
            SwitchRow("Mostrar na lista e avisar na véspera", current.holidays) { on -> viewModel.change { it.copy(holidays = on) } }
            Muted("O aviso toca uma vez só, no horário de Cedo.")
        }
        Group("Horários dos botões") { Times(Moment.MORNING, Moment.AFTERNOON, Moment.EVENING) }
        Group("Organização") {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                ValueRow("Categorias", "Mudar", onCategories)
                val widgets = remember { AppWidgetManager.getInstance(context) }
                if (remember { widgets.isRequestPinAppWidgetSupported }) ValueRow("Widget na tela inicial", "Adicionar", {
                    widgets.requestPinAppWidget(ComponentName(context, WidgetReceiver::class.java), null, null)
                })
            }
        }
        BackupGroup()
    }

    picking?.let { moment ->
        TimeDialog(moment.get(current), { time -> viewModel.change { moment.set(it, time) }; picking = null }, { picking = null })
    }
}
