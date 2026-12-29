package tech.gomeslab.lembrou.feature.alert.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import tech.gomeslab.lembrou.R
import tech.gomeslab.lembrou.core.di.AppScope
import tech.gomeslab.lembrou.core.time.AppClock
import tech.gomeslab.lembrou.core.ui.components.Group
import tech.gomeslab.lembrou.core.ui.components.Muted
import tech.gomeslab.lembrou.core.ui.components.Page
import tech.gomeslab.lembrou.core.ui.components.Paper
import tech.gomeslab.lembrou.core.ui.components.PrimaryButton
import tech.gomeslab.lembrou.core.ui.components.SecondaryButton
import tech.gomeslab.lembrou.core.ui.theme.Space
import tech.gomeslab.lembrou.core.ui.theme.palette
import tech.gomeslab.lembrou.feature.alert.data.HealthReader
import tech.gomeslab.lembrou.feature.alert.data.Notifier
import tech.gomeslab.lembrou.feature.alert.domain.Health
import tech.gomeslab.lembrou.feature.alert.domain.Trouble
import tech.gomeslab.lembrou.feature.alert.domain.delayText
import tech.gomeslab.lembrou.feature.alert.domain.troubles
import tech.gomeslab.lembrou.feature.reminder.data.ReminderRepository
import tech.gomeslab.lembrou.feature.reminder.domain.Draft
import tech.gomeslab.lembrou.feature.reminder.domain.capitalized
import tech.gomeslab.lembrou.feature.reminder.domain.text
import tech.gomeslab.lembrou.feature.settings.data.AlertLog
import tech.gomeslab.lembrou.feature.settings.data.SettingsStore
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import javax.inject.Inject

data class CheckState(val health: Health, val askSleep: Boolean, val log: List<AlertLog>, val testAt: LocalDateTime?, val now: LocalDateTime, val zone: ZoneId)

@HiltViewModel
class CheckViewModel @Inject constructor(
    private val reader: HealthReader,
    private val settings: SettingsStore,
    private val reminders: ReminderRepository,
    private val clock: AppClock,
    @AppScope private val appScope: CoroutineScope,
) : ViewModel() {
    private val health = MutableStateFlow(reader.read())
    private val testAt = MutableStateFlow<LocalDateTime?>(null)

    val state = combine(health, settings.memory, clock.minutes, testAt) { health, memory, now, testAt ->
        CheckState(health, reader.samsung && !memory.sleepSorted, memory.log.take(LOG_SHOWN), testAt, now, clock.zone)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun refresh() { health.value = reader.read() }

    fun sleepSorted() { viewModelScope.launch { settings.sortedSleep() } }

    /** Um lembrete de verdade, para o teste passar pelo mesmo caminho de todos: entre 1 e 2 minutos, na virada. */
    fun test() {
        val at = clock.now().plusSeconds(119).truncatedTo(ChronoUnit.MINUTES)
        testAt.value = at
        appScope.launch {
            reminders.save(Draft("Teste do Lembrou", "Chegou? Então está tudo certo. Marque como feito.", date = at.toLocalDate(), time = at.toLocalTime()))
        }
    }

    private companion object {
        const val LOG_SHOWN = 8
    }
}

private class Fix(val title: String, val text: String, val button: String?, vararg val intents: Intent)

/** O segundo destino é o plano B, para quando o celular não tem a primeira tela. */
@SuppressLint("BatteryLife")
private fun Trouble.fix(context: Context): Fix {
    val app = "package:${context.packageName}".toUri()
    val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app)
    return when (this) {
        Trouble.NOTIFICATIONS -> Fix(
            "As notificações estão desligadas", "Sem elas o Lembrou não consegue avisar nada.", "Ligar notificações",
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName), details,
        )
        Trouble.SOUND -> Fix("Os lembretes estão sem som", "Alguém desligou o som ou o aviso de Lembretes nas configurações.", "Abrir som dos lembretes", soundSettings(context), details)
        Trouble.BACKGROUND -> Fix("O Lembrou está impedido de rodar em segundo plano", "Assim ele só avisa com o app aberto. Em Bateria, escolha Sem restrição.", "Abrir configurações do app", details)
        Trouble.BATTERY -> Fix(
            "A economia de bateria pode atrasar os avisos", "O Android segura apps parados para poupar bateria. O Lembrou gasta muito pouco e precisa ficar de fora.", "Deixar sem restrição",
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, app), details,
        )
        Trouble.DO_NOT_DISTURB -> Fix(
            "O Não perturbar está ligado", "Fora das exceções dele, os avisos chegam sem som. Toque em Notificações do aplicativo e confira se o Lembrou está na lista.", "Abrir Não perturbar",
            Intent(Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS), Intent(Settings.ACTION_SOUND_SETTINGS),
        )
        Trouble.SILENT -> Fix("O celular está no silencioso", "Os avisos chegam sem som até você ligar o som do celular.", null)
    }
}

fun soundSettings(context: Context): Intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName).putExtra(Settings.EXTRA_CHANNEL_ID, Notifier.DUE)

/** Abre a primeira tela que este celular tiver. */
fun Context.open(vararg intents: Intent) { intents.any { runCatching { startActivity(it) }.isSuccess } }

/** Lista "Apps nunca suspensos" da Samsung; se mudar de lugar, a tela de bateria. */
private val sleepList = arrayOf(
    Intent("com.samsung.android.sm.ACTION_OPEN_CHECKABLE_LISTACTIVITY").putExtra("activity_type", 2),
    Intent("com.samsung.android.sm.ACTION_BATTERY"),
    Intent(Settings.ACTION_SETTINGS),
)

@Composable
fun CheckScreen(onBack: () -> Unit, viewModel: CheckViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Voltando das configurações, a resposta já é outra.
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    val current = state ?: return
    Page("Conferir avisos", onBack) {
        current.health.troubles().forEach { trouble ->
            val fix = trouble.fix(context)
            Card(fix.title, fix.text) { if (fix.button != null) PrimaryButton(fix.button, { context.open(*fix.intents) }) }
        }
        if (current.askSleep) Card(
            "Tire o Lembrou da suspensão da Samsung",
            "Ela adormece apps que você passa dias sem abrir, e só você consegue conferir. Na lista de apps nunca suspensos, toque em Adicionar aplicativos e escolha o Lembrou.",
        ) {
            PrimaryButton("Abrir a lista", { context.open(*sleepList) })
            SecondaryButton("Já adicionei", viewModel::sleepSorted)
        }

        val fine = current.health.fine()
        if (fine.isNotEmpty()) Group("Tudo certo com") { Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) { fine.forEach { Fine(it) } } }

        Group("Fazer um teste") {
            val at = current.testAt
            Muted(
                if (at == null) "Cria um lembrete para daqui a 1 minuto. Toque no botão, bloqueie a tela e espere."
                else "Toca às ${at.toLocalTime().text()}. Bloqueie a tela e espere.",
            )
            SecondaryButton("Testar agora", viewModel::test, enabled = at == null || at <= current.now)
        }

        Group("Últimos avisos") {
            if (current.log.isEmpty()) Muted("Nenhum ainda.")
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                current.log.forEach { entry ->
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.base)) {
                        val at = Instant.ofEpochMilli(entry.at).atZone(current.zone).toLocalDateTime()
                        Text(at.text(current.now.toLocalDate()).capitalized(), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Muted(delayText(entry.late))
                    }
                }
            }
        }
    }
}

private fun Health.fine(): List<String> = listOfNotNull(
    "Notificações ligadas, com som".takeIf { notifications && sound },
    "Aviso com o app fechado".takeIf { background },
    "Economia de bateria".takeIf { battery },
    if (exception) "Não perturbar: o Lembrou toca mesmo assim" else "Não perturbar, desligado agora".takeIf { !doNotDisturb },
)

@Composable
private fun Fine(text: String) = Row(horizontalArrangement = Arrangement.spacedBy(Space.md), verticalAlignment = Alignment.CenterVertically) {
    Icon(painterResource(R.drawable.ic_check), null, Modifier.size(20.dp), palette.ink)
    Text(text, style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun Card(title: String, text: String, buttons: @Composable () -> Unit) = Paper {
    Column(Modifier.padding(Space.base), Arrangement.spacedBy(Space.sm)) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Muted(text)
        FlowRow(Modifier.padding(top = Space.xs), Arrangement.spacedBy(Space.sm), Arrangement.spacedBy(Space.sm)) { buttons() }
    }
}
