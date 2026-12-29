package tech.gomeslab.lembrou.feature.reminder.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import tech.gomeslab.lembrou.R
import tech.gomeslab.lembrou.core.ui.components.Choice
import tech.gomeslab.lembrou.core.ui.components.Choices
import tech.gomeslab.lembrou.core.ui.components.DateDialog
import tech.gomeslab.lembrou.core.ui.components.Field
import tech.gomeslab.lembrou.core.ui.components.IconAction
import tech.gomeslab.lembrou.core.ui.components.Magnet
import tech.gomeslab.lembrou.core.ui.components.SectionTitle
import tech.gomeslab.lembrou.core.ui.components.TimeDialog
import tech.gomeslab.lembrou.core.ui.components.ValueRow
import tech.gomeslab.lembrou.core.ui.theme.Space
import tech.gomeslab.lembrou.core.ui.theme.palette
import tech.gomeslab.lembrou.feature.reminder.domain.Category
import tech.gomeslab.lembrou.feature.reminder.domain.DayTimes
import tech.gomeslab.lembrou.feature.reminder.domain.Draft
import tech.gomeslab.lembrou.feature.reminder.domain.MonthDay
import tech.gomeslab.lembrou.feature.reminder.domain.Repeat
import tech.gomeslab.lembrou.feature.reminder.domain.RepeatUnit
import tech.gomeslab.lembrou.feature.reminder.domain.capitalized
import tech.gomeslab.lembrou.feature.reminder.domain.createOptions
import tech.gomeslab.lembrou.feature.reminder.domain.dayText
import tech.gomeslab.lembrou.feature.reminder.domain.earlyText
import tech.gomeslab.lembrou.feature.reminder.domain.monthText
import tech.gomeslab.lembrou.feature.reminder.domain.text
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

private enum class Picking { DATE, TIME, UNTIL }

private val EARLY = listOf(10, 30, 60, 24 * 60, 7 * 24 * 60)

/** Todos os campos de um lembrete, para criar, editar e conferir o que o Gemini entendeu. */
@Composable
fun DraftFields(draft: Draft, onChange: (Draft) -> Unit, categories: List<Category>, now: LocalDateTime, times: DayTimes) {
    var picking by remember { mutableStateOf<Picking?>(null) }
    val today = now.toLocalDate()

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Field(draft.title, { onChange(draft.copy(title = it)) }, "O que você precisa lembrar?", style = MaterialTheme.typography.headlineSmall)
        Field(draft.note, { onChange(draft.copy(note = it)) }, "Detalhes (opcional)")
    }

    if (categories.isNotEmpty()) Group("Categoria") {
        Choices {
            categories.forEach { category ->
                val selected = category.id == draft.categoryId
                Choice(category.name, selected, { onChange(draft.copy(categoryId = if (selected) null else category.id)) }) { Magnet(category, size = 20.dp) }
            }
        }
    }

    Group("Quando") {
        Choices {
            createOptions(now, times).forEach { option ->
                Choice(option.label, draft.date == option.at.toLocalDate() && draft.time == option.at.toLocalTime(), {
                    onChange(draft.copy(date = option.at.toLocalDate(), time = option.at.toLocalTime()))
                })
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            ValueRow("Dia", draft.date?.text(today)?.capitalized() ?: "Escolher", { picking = Picking.DATE })
            ValueRow("Hora", draft.time?.text() ?: "Escolher", { picking = Picking.TIME })
        }
    }

    Group("Repetição") { RepeatFields(draft.repeat, draft.date ?: today, today, { onChange(draft.copy(repeat = it)) }) { picking = Picking.UNTIL } }

    Group("Avisar também") {
        Choices {
            (EARLY + draft.early).distinct().sorted().forEach { minutes ->
                val selected = minutes in draft.early
                Choice(earlyText(minutes), selected, { onChange(draft.copy(early = if (selected) draft.early - minutes else draft.early + minutes)) })
            }
        }
    }

    val dismiss = { picking = null }
    when (picking) {
        Picking.DATE -> DateDialog(draft.date ?: today, today, { onChange(draft.copy(date = it)); dismiss() }, dismiss)
        Picking.TIME -> TimeDialog(draft.time ?: times.morning, { onChange(draft.copy(time = it, date = draft.date ?: today)); dismiss() }, dismiss)
        Picking.UNTIL -> DateDialog(draft.repeat?.until ?: (draft.date ?: today).plusMonths(1), draft.date ?: today, { day -> onChange(draft.copy(repeat = draft.repeat?.copy(until = day))); dismiss() }, dismiss)
        null -> Unit
    }
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) = Column(Modifier.padding(top = Space.sm), Arrangement.spacedBy(Space.md)) {
    SectionTitle(title)
    content()
}

private fun RepeatUnit.label() = when (this) {
    RepeatUnit.DAY -> "Todo dia"
    RepeatUnit.WEEK -> "Toda semana"
    RepeatUnit.MONTH -> "Todo mês"
    RepeatUnit.YEAR -> "Todo ano"
}

private fun RepeatUnit.many(count: Int) = when (this) {
    RepeatUnit.DAY -> if (count == 1) "dia" else "dias"
    RepeatUnit.WEEK -> if (count == 1) "semana" else "semanas"
    RepeatUnit.MONTH -> if (count == 1) "mês" else "meses"
    RepeatUnit.YEAR -> if (count == 1) "ano" else "anos"
}

@Composable
private fun RepeatFields(repeat: Repeat?, start: LocalDate, today: LocalDate, onChange: (Repeat?) -> Unit, onUntil: () -> Unit) {
    Choices {
        Choice("Não repete", repeat == null, { onChange(null) })
        RepeatUnit.entries.forEach { unit -> Choice(unit.label(), repeat?.unit == unit, { if (repeat?.unit != unit) onChange(Repeat(unit, until = repeat?.until)) }) }
    }
    if (repeat == null) return

    if (repeat.unit == RepeatUnit.WEEK) Weekdays(repeat.weekdays.ifEmpty { setOf(start.dayOfWeek) }) { onChange(repeat.copy(weekdays = it)) }
    if (repeat.unit == RepeatUnit.MONTH) Choices {
        MonthDay.entries.forEach { rule ->
            val option = repeat.copy(monthDay = rule)
            // Na quinta semana, "na 5ª sexta" e "na última sexta" são a mesma coisa.
            if (rule != MonthDay.SAME_WEEKDAY || option.monthText(start) != repeat.copy(monthDay = MonthDay.LAST_WEEKDAY).monthText(start)) {
                Choice(option.monthText(start).capitalized(), repeat.monthDay == rule, { onChange(option) })
            }
        }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.xs), Alignment.CenterVertically) {
        Text("A cada ${repeat.every} ${repeat.unit.many(repeat.every)}", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        IconAction(R.drawable.ic_remove, "Diminuir intervalo", { if (repeat.every > 1) onChange(repeat.copy(every = repeat.every - 1)) }, tint = if (repeat.every > 1) palette.ink else palette.seal)
        IconAction(R.drawable.ic_add, "Aumentar intervalo", { if (repeat.every < 99) onChange(repeat.copy(every = repeat.every + 1)) })
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        ValueRow("Termina", repeat.until?.dayText(today) ?: "Nunca", onUntil, Modifier.weight(1f))
        if (repeat.until != null) IconAction(R.drawable.ic_close, "Repetir sem data final", { onChange(repeat.copy(until = null)) })
    }
}

@Composable
private fun Weekdays(selected: Set<DayOfWeek>, onChange: (Set<DayOfWeek>) -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
    (listOf(DayOfWeek.SUNDAY) + DayOfWeek.entries.dropLast(1)).forEach { day ->
        val on = day in selected
        Surface(
            Modifier.size(44.dp).clip(CircleShape)
                .toggleable(on, role = Role.Checkbox) { if (!on) onChange(selected + day) else if (selected.size > 1) onChange(selected - day) }
                .semantics { contentDescription = day.text },
            CircleShape, if (on) palette.ink else palette.seal.copy(alpha = .45f), if (on) palette.onInk else palette.ink,
        ) {
            Column(verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(day.text.take(1).uppercase(), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
