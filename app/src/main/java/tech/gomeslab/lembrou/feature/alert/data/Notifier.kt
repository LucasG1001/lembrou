package tech.gomeslab.lembrou.feature.alert.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import tech.gomeslab.lembrou.R
import tech.gomeslab.lembrou.core.ui.components.magnetBitmap
import tech.gomeslab.lembrou.core.ui.theme.PlainMagnet
import tech.gomeslab.lembrou.core.ui.theme.face
import tech.gomeslab.lembrou.feature.alert.ActionReceiver
import tech.gomeslab.lembrou.feature.alert.domain.Alert
import tech.gomeslab.lembrou.feature.alert.domain.AlertKind
import tech.gomeslab.lembrou.feature.alert.ui.SnoozeActivity
import tech.gomeslab.lembrou.feature.calendar.domain.Holiday
import tech.gomeslab.lembrou.feature.reminder.domain.Category
import tech.gomeslab.lembrou.feature.reminder.domain.Reminder
import tech.gomeslab.lembrou.feature.reminder.domain.aheadText
import tech.gomeslab.lembrou.feature.reminder.domain.capitalized
import tech.gomeslab.lembrou.feature.reminder.domain.fullText
import tech.gomeslab.lembrou.feature.reminder.domain.lateText
import tech.gomeslab.lembrou.feature.reminder.domain.plural
import tech.gomeslab.lembrou.feature.reminder.domain.ringsAt
import tech.gomeslab.lembrou.feature.reminder.domain.text
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class Notifier @Inject constructor(@ApplicationContext private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    init {
        // Depois de criados, som e vibração são da pessoa: o app não consegue mais mudar.
        manager.createNotificationChannels(
            listOf(
                channel(DUE, "Lembretes", "Toca na hora marcada e repete até você responder."),
                channel(EARLY, "Avisos antecipados", "Toca uma vez, antes da hora."),
                channel(HOLIDAYS, "Feriados", "Toca uma vez, na véspera."),
            ),
        )
    }

    private fun channel(id: String, name: String, about: String) = NotificationChannel(id, name, NotificationManager.IMPORTANCE_HIGH).apply {
        description = about
        enableVibration(true)
        vibrationPattern = longArrayOf(0, 300, 150, 300)
    }

    fun dueChannel(): NotificationChannel? = manager.getNotificationChannel(DUE)

    /** Mostra o que é novo e tira o que não vale mais. Uma rodada toca uma vez só, por mais avisos que tenha. */
    fun update(alerts: List<Alert>, open: List<Reminder>, categories: Map<Long, Category>, holiday: Holiday?, now: LocalDateTime) {
        val rings = open.associate { it.id.toInt() to it.ringsAt.toString() }
        val active = manager.activeNotifications
        val (kept, stale) = active.filter { it.tag == REMINDER }.partition { it.notification.extras.getString(RING) == rings[it.id] }
        stale.forEach { manager.cancel(REMINDER, it.id) }

        val loud = alerts.lastOrNull { it.kind == AlertKind.DUE } ?: alerts.firstOrNull { it.kind == AlertKind.NAG } ?: alerts.firstOrNull()
        // A que toca vai na frente: com muitas de uma vez, o Android descarta as últimas.
        alerts.sortedBy { it != loud }.forEach { alert ->
            manager.notify(REMINDER, alert.reminder.id.toInt(), build(alert, categories[alert.reminder.categoryId], alert == loud, now))
        }

        val waiting = kept.filter { it.notification.channelId == DUE }.map { it.id } union alerts.filter { it.kind != AlertKind.EARLY }.map { it.reminder.id.toInt() }
        when {
            waiting.isEmpty() -> manager.cancel(SUMMARY, 0)
            // Tirar o resumo leva o grupo junto, então ele fica até o último ser respondido.
            waiting.size > 1 || active.any { it.tag == SUMMARY } -> manager.notify(SUMMARY, 0, summary(waiting.size))
        }

        if (holiday != null) manager.notify(HOLIDAYS, 0, build(holiday, loud == null, now.toLocalDate()))
        // "Amanhã é feriado" deixa de ser verdade à meia-noite.
        else active.filter { it.tag == HOLIDAYS && it.notification.extras.getString(TOLD_ON) != now.toLocalDate().toString() }.forEach { manager.cancel(HOLIDAYS, it.id) }
    }

    private fun base(channel: String) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_notification)
        .setCategory(NotificationCompat.CATEGORY_REMINDER)
        .setContentIntent(AlarmScheduler.openApp(context))

    private fun build(alert: Alert, category: Category?, loud: Boolean, now: LocalDateTime): Notification {
        val reminder = alert.reminder
        val early = alert.kind == AlertKind.EARLY
        val at = reminder.ringsAt
        val moment = if (early) "${at.text(now.toLocalDate()).capitalized()}, ${aheadText(at, now)}" else lateText(at, now).capitalized()
        // Sem `setWhen`: com a hora original, o Android esconderia o que está atrasado há dias.
        return base(if (early) EARLY else DUE)
            .setLargeIcon(magnetBitmap(category, context.resources.getDimensionPixelSize(android.R.dimen.notification_large_icon_width)))
            .setColor((category?.color?.face ?: PlainMagnet).toArgb())
            .setContentTitle(reminder.title)
            .setContentText(moment)
            .setStyle(NotificationCompat.BigTextStyle().bigText(listOf(moment, reminder.note).filter { it.isNotEmpty() }.joinToString("\n")))
            .setSubText(category?.name)
            .addExtras(mark(RING, at.toString()))
            .addAction(0, "Feito", broadcast(ActionReceiver.DONE, reminder))
            .apply {
                // Adiar um aviso antecipado mudaria a hora do próprio lembrete; ali só cabe dar como feito.
                if (!early) {
                    addAction(0, "Em 1 hora", broadcast(ActionReceiver.HOUR, reminder))
                    addAction(0, "Adiar", PendingIntent.getActivity(context, reminder.id.toInt(), about(reminder, SnoozeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK), FLAGS))
                    setGroup(LATE)
                }
            }
            .setSilent(!loud)
            .build()
    }

    private fun build(holiday: Holiday, loud: Boolean, today: LocalDate) = base(HOLIDAYS)
        .setContentTitle("${if (holiday.date == today) "Hoje" else "Amanhã"} é ${holiday.kind}")
        .setContentText("${holiday.name}, ${holiday.date.fullText(today)}")
        .addExtras(mark(TOLD_ON, today.toString()))
        .setAutoCancel(true)
        .setSilent(!loud)
        .build()

    private fun summary(count: Int) = base(DUE)
        .setContentTitle(plural(count.toLong(), "lembrete esperando", "lembretes esperando"))
        .setGroup(LATE).setGroupSummary(true).setSilent(true)
        .build()

    private fun about(reminder: Reminder, target: Class<*>) = Intent(context, target)
        .setData("lembrou:${reminder.id}".toUri()).putExtra(ID, reminder.id).putExtra(DUE_AT, reminder.dueAt.toString())

    private fun mark(key: String, value: String) = Bundle().apply { putString(key, value) }

    private fun broadcast(action: String, reminder: Reminder) =
        PendingIntent.getBroadcast(context, reminder.id.toInt(), about(reminder, ActionReceiver::class.java).setAction(action), FLAGS)

    companion object {
        const val DUE = "due"
        const val ID = "id"
        const val DUE_AT = "due_at"
        /** Marca das notificações de lembrete; o número é o id dele, então cada um tem uma só. */
        const val REMINDER = "reminder"
        private const val EARLY = "early"
        private const val HOLIDAYS = "holidays"
        private const val SUMMARY = "summary"
        private const val LATE = "late"
        private const val RING = "ring"
        private const val TOLD_ON = "told_on"
        private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    }
}
