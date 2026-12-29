package tech.gomeslab.lembrou.feature.alert

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tech.gomeslab.lembrou.core.di.work
import tech.gomeslab.lembrou.feature.alert.data.AlarmScheduler
import tech.gomeslab.lembrou.feature.alert.data.Notifier
import tech.gomeslab.lembrou.feature.alert.data.Slot
import tech.gomeslab.lembrou.feature.reminder.domain.Reminder
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** Acorda com os alarmes, com o celular ligando, com o app atualizado e com a hora trocada. */
class AlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val attempt = if (intent.action == Slot.SAFETY.name) intent.getIntExtra(AlarmScheduler.ATTEMPT, 0) + 1 else 0
        // Antes de abrir o banco e montar o resto do app, que é onde algo pode dar errado.
        AlarmScheduler.armSafety(context, attempt)
        work(context) { alerts().sync(attempt) }
    }
}

/** Botões da notificação e ímãs do widget. Funcionam sem abrir o app. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(Notifier.ID, 0)
        val due = LocalDateTime.parse(intent.getStringExtra(Notifier.DUE_AT) ?: return)
        work(context) {
            when (intent.action) {
                DONE -> reminders().done(id, due)
                HOUR -> reminders().snooze(id, due, clock().now().truncatedTo(ChronoUnit.MINUTES).plusHours(1))
                WIDGET_DONE -> {
                    val title = reminders().reminder(id)?.title
                    // No widget não há Desfazer: a mensagem diz o que foi marcado, para um toque sem querer não passar batido.
                    if (reminders().done(id, due) != null) withContext(Dispatchers.Main) { Toast.makeText(context, "Feito: $title", Toast.LENGTH_LONG).show() }
                }
            }
        }
    }

    companion object {
        const val DONE = "DONE"
        const val HOUR = "HOUR"
        const val WIDGET_DONE = "WIDGET_DONE"

        fun intent(context: Context, action: String, reminder: Reminder): PendingIntent = PendingIntent.getBroadcast(
            context, reminder.id.toInt(), Notifier.about(context, reminder, ActionReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
