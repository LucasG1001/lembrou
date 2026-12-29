package tech.gomeslab.lembrou.feature.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.UserManager
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import dagger.hilt.android.qualifiers.ApplicationContext
import tech.gomeslab.lembrou.MainActivity
import tech.gomeslab.lembrou.R
import tech.gomeslab.lembrou.core.ui.components.magnetBitmap
import tech.gomeslab.lembrou.feature.alert.ActionReceiver
import tech.gomeslab.lembrou.feature.calendar.domain.Holiday
import tech.gomeslab.lembrou.feature.reminder.domain.Category
import tech.gomeslab.lembrou.feature.reminder.domain.ListItem
import tech.gomeslab.lembrou.feature.reminder.domain.Reminder
import tech.gomeslab.lembrou.feature.reminder.domain.capitalized
import tech.gomeslab.lembrou.feature.reminder.domain.fullText
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Desenha o widget. São linhas fixas, sem rolagem: assim cada ímã e cada título tem o próprio toque, e o
 * mais urgente está sempre à vista.
 */
@Singleton
class WidgetUpdater @Inject constructor(@ApplicationContext private val context: Context) {

    fun show(open: List<Reminder>, categories: Map<Long, Category>, holidays: List<Holiday>, now: LocalDateTime) {
        // Antes do primeiro desbloqueio não existe tela inicial.
        if (!context.getSystemService(UserManager::class.java).isUserUnlocked) return
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, WidgetReceiver::class.java))
        if (ids.isEmpty()) return
        val lines = widgetLines(open, holidays, now)
        ids.forEach { id ->
            val sizes = manager.getAppWidgetOptions(id).sizes()
            manager.updateAppWidget(id, RemoteViews(sizes.associateWith { draw(lines, categories, now.toLocalDate(), it.height) }))
        }
    }

    /** Uma versão para cada tamanho possível (em pé, deitado); a tela inicial escolhe. */
    private fun Bundle.sizes(): List<SizeF> =
        getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)?.distinct()?.take(MAX_SIZES)?.ifEmpty { null } ?: listOf(DEFAULT_SIZE)

    fun draw(lines: List<WidgetLine>, categories: Map<Long, Category>, today: LocalDate, height: Float): RemoteViews {
        // Com letra grande no celular, é o texto que manda na altura da linha.
        val scale = context.resources.configuration.fontScale.coerceAtLeast(1f)
        val fit = fit(lines.size, height - CHROME, maxOf(ROW, TEXTS * scale), MORE * scale)
        return RemoteViews(context.packageName, R.layout.widget).apply {
            setTextViewText(R.id.day, today.fullText(today).capitalized())
            setOnClickPendingIntent(R.id.day, screen(MainActivity.home(context)))
            setOnClickPendingIntent(R.id.calendar, screen(MainActivity.calendar(context)))
            setOnClickPendingIntent(R.id.add, screen(Intent(context, QuickAddActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)))
            // A tela inicial reaproveita o que já estava desenhado.
            removeAllViews(R.id.rows)
            lines.take(fit.shown).forEach { addView(R.id.rows, row(it, categories)) }
            setViewVisibility(R.id.empty, if (lines.isEmpty()) View.VISIBLE else View.GONE)
            setTextViewText(R.id.more, "e mais ${fit.hidden}")
            setViewVisibility(R.id.more, if (fit.hidden > 0) View.VISIBLE else View.GONE)
            setOnClickPendingIntent(R.id.more, screen(MainActivity.home(context)))
        }
    }

    private fun row(line: WidgetLine, categories: Map<Long, Category>) = RemoteViews(context.packageName, R.layout.widget_row).apply {
        setTextViewText(R.id.detail, line.detail.capitalized())
        setColor(R.id.detail, "setTextColor", if (line.late) R.color.late else R.color.faded)
        when (val item = line.item) {
            is ListItem.Note -> {
                val reminder = item.reminder
                setTextViewText(R.id.title, reminder.title)
                setImageViewBitmap(R.id.magnet, magnetBitmap(categories[reminder.categoryId], (MAGNET * context.resources.displayMetrics.density).toInt()))
                setContentDescription(R.id.magnet, "Marcar como feito: ${reminder.title}")
                setOnClickPendingIntent(R.id.magnet, ActionReceiver.intent(context, ActionReceiver.WIDGET_DONE, reminder))
                setOnClickPendingIntent(R.id.row, screen(MainActivity.edit(context, reminder.id)))
            }
            is ListItem.DayOff -> {
                setTextViewText(R.id.title, item.holiday.name)
                setImageViewResource(R.id.magnet, R.drawable.ic_calendar)
                setColorStateList(R.id.magnet, "setImageTintList", R.color.ink)
                setOnClickPendingIntent(R.id.row, screen(MainActivity.calendar(context, item.holiday.date)))
            }
        }
    }

    private fun screen(intent: Intent): PendingIntent =
        PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    companion object {
        /** Em dp, iguais às de widget.xml e widget_row.xml. */
        private const val ROW = 50f
        private const val TEXTS = 42f
        private const val MORE = 26f
        private const val CHROME = 72f
        private const val MAGNET = 26f
        private const val MAX_SIZES = 8
        private val DEFAULT_SIZE = SizeF(320f, 240f)
    }
}
