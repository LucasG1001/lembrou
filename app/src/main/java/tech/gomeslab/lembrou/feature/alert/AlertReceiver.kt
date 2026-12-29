package tech.gomeslab.lembrou.feature.alert

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import tech.gomeslab.lembrou.core.di.AppScope
import tech.gomeslab.lembrou.core.time.AppClock
import tech.gomeslab.lembrou.feature.alert.data.AlarmScheduler
import tech.gomeslab.lembrou.feature.alert.data.AlertSync
import tech.gomeslab.lembrou.feature.alert.data.Notifier
import tech.gomeslab.lembrou.feature.alert.data.Slot
import tech.gomeslab.lembrou.feature.reminder.data.ReminderRepository
import tech.gomeslab.lembrou.feature.settings.data.SettingsStore
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

@EntryPoint
@InstallIn(SingletonComponent::class)
interface AlertEntryPoint {
    fun alerts(): AlertSync
    fun reminders(): ReminderRepository
    fun settings(): SettingsStore
    fun clock(): AppClock
    @AppScope fun scope(): CoroutineScope
}

val Context.alertEntry: AlertEntryPoint get() = EntryPointAccessors.fromApplication(applicationContext, AlertEntryPoint::class.java)

/** Segura o celular acordado até o trabalho terminar. */
private fun BroadcastReceiver.work(context: Context, block: suspend AlertEntryPoint.() -> Unit) {
    val entry = context.alertEntry
    val result = goAsync()
    entry.scope().launch { try { entry.block() } finally { result.finish() } }
}

/** Acorda com os alarmes, com o celular ligando, com o app atualizado e com a hora trocada. */
class AlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val attempt = if (intent.action == Slot.SAFETY.name) intent.getIntExtra(AlarmScheduler.ATTEMPT, 0) + 1 else 0
        // Antes de abrir o banco e montar o resto do app, que é onde algo pode dar errado.
        AlarmScheduler.armSafety(context, attempt)
        work(context) { alerts().sync(attempt) }
    }
}

/** Botões da notificação. Funcionam com a tela bloqueada e sem abrir o app. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(Notifier.ID, 0)
        val due = LocalDateTime.parse(intent.getStringExtra(Notifier.DUE_AT) ?: return)
        work(context) {
            when (intent.action) {
                DONE -> reminders().done(id, due)
                HOUR -> reminders().snooze(id, due, clock().now().truncatedTo(ChronoUnit.MINUTES).plusHours(1))
            }
        }
    }

    companion object {
        const val DONE = "DONE"
        const val HOUR = "HOUR"
    }
}
