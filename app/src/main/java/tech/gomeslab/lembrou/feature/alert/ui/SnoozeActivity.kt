package tech.gomeslab.lembrou.feature.alert.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import tech.gomeslab.lembrou.core.ui.theme.LembrouTheme
import tech.gomeslab.lembrou.feature.alert.alertEntry
import tech.gomeslab.lembrou.feature.alert.data.Notifier
import tech.gomeslab.lembrou.feature.reminder.domain.DayTimes
import tech.gomeslab.lembrou.feature.reminder.domain.Reminder
import tech.gomeslab.lembrou.feature.reminder.ui.SnoozeSheet

/** O "Adiar" da notificação: só a folha de opções, por cima de onde a pessoa estiver. */
class SnoozeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val entry = alertEntry
        val id = intent.getLongExtra(Notifier.ID, 0)
        val due = intent.getStringExtra(Notifier.DUE_AT)
        fun change(block: suspend () -> Unit) { entry.scope().launch { block() } }

        setContent {
            LembrouTheme {
                val found by produceState<Pair<Reminder, DayTimes>?>(null) {
                    // Resolvido em outro lugar enquanto a notificação ainda estava na tela.
                    val reminder = entry.reminders().reminder(id)?.takeIf { it.completedAt == null && it.dueAt.toString() == due }
                    if (reminder == null) finish() else value = reminder to entry.settings().settings.first().times
                }
                found?.let { (reminder, times) ->
                    SnoozeSheet(
                        reminder, remember { entry.clock().now() }, times,
                        onSnooze = { change { entry.reminders().snooze(id, reminder.dueAt, it) } },
                        onSkip = if (reminder.repeat == null) null else ({ change { entry.reminders().skip(id, reminder.dueAt) } }),
                        onDismiss = ::finish,
                    )
                }
            }
        }
    }
}
