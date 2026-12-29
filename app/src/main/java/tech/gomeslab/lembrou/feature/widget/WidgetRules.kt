package tech.gomeslab.lembrou.feature.widget

import tech.gomeslab.lembrou.feature.calendar.domain.Holiday
import tech.gomeslab.lembrou.feature.reminder.domain.ListItem
import tech.gomeslab.lembrou.feature.reminder.domain.Reminder
import tech.gomeslab.lembrou.feature.reminder.domain.Section
import tech.gomeslab.lembrou.feature.reminder.domain.ringsAt
import tech.gomeslab.lembrou.feature.reminder.domain.sections
import tech.gomeslab.lembrou.feature.reminder.domain.text
import tech.gomeslab.lembrou.feature.reminder.domain.wasText
import java.time.LocalDateTime

/** Uma linha do widget. O detalhe não diz "há 20 min": o widget fica horas na tela sem ser redesenhado. */
data class WidgetLine(val item: ListItem, val detail: String, val late: Boolean)

/** A mesma ordem da lista do app: atrasados primeiro, depois por data. */
fun widgetLines(reminders: List<Reminder>, holidays: List<Holiday>, now: LocalDateTime): List<WidgetLine> {
    val today = now.toLocalDate()
    return sections(reminders, holidays, now).flatMap { (section, items) ->
        items.map { item ->
            when (item) {
                is ListItem.DayOff -> WidgetLine(item, "${item.holiday.date.text(today)}, ${item.holiday.kind}", false)
                is ListItem.Note -> {
                    val late = section == Section.LATE
                    WidgetLine(item, item.reminder.ringsAt.let { if (late) wasText(it, today) else it.text(today) }, late)
                }
            }
        }
    }
}

/** Quantas linhas cabem e quantas ficam para o "e mais 3". Medidas em dp. */
data class Fit(val shown: Int, val hidden: Int)

fun fit(lines: Int, height: Float, row: Float, more: Float): Fit {
    if (lines * row <= height) return Fit(lines, 0)
    val shown = ((height - more) / row).toInt().coerceAtLeast(1)
    return Fit(shown, lines - shown)
}
