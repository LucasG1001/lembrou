package tech.gomeslab.lembrou.feature.calendar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import tech.gomeslab.lembrou.R
import tech.gomeslab.lembrou.core.time.AppClock
import tech.gomeslab.lembrou.core.ui.components.IconAction
import tech.gomeslab.lembrou.core.ui.components.Magnet
import tech.gomeslab.lembrou.core.ui.components.Muted
import tech.gomeslab.lembrou.core.ui.components.Paper
import tech.gomeslab.lembrou.core.ui.components.SecondaryButton
import tech.gomeslab.lembrou.core.ui.components.SectionTitle
import tech.gomeslab.lembrou.core.ui.components.TopRow
import tech.gomeslab.lembrou.core.ui.theme.Sizes
import tech.gomeslab.lembrou.core.ui.theme.Space
import tech.gomeslab.lembrou.core.ui.theme.palette
import tech.gomeslab.lembrou.feature.calendar.domain.Holiday
import tech.gomeslab.lembrou.feature.calendar.domain.holidaysBetween
import tech.gomeslab.lembrou.feature.calendar.domain.momentsBetween
import tech.gomeslab.lembrou.feature.reminder.data.ReminderRepository
import tech.gomeslab.lembrou.feature.reminder.domain.Category
import tech.gomeslab.lembrou.feature.reminder.domain.Reminder
import tech.gomeslab.lembrou.feature.reminder.domain.capitalized
import tech.gomeslab.lembrou.feature.reminder.domain.fullText
import tech.gomeslab.lembrou.feature.reminder.domain.isLate
import tech.gomeslab.lembrou.feature.reminder.domain.lateText
import tech.gomeslab.lembrou.feature.reminder.domain.plural
import tech.gomeslab.lembrou.feature.reminder.domain.ringsAt
import tech.gomeslab.lembrou.feature.reminder.domain.text
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import javax.inject.Inject

data class CalendarState(val now: LocalDateTime, val reminders: List<Reminder>, val categories: Map<Long, Category>)

@HiltViewModel
class CalendarViewModel @Inject constructor(repository: ReminderRepository, clock: AppClock) : ViewModel() {
    val state = combine(repository.open, repository.categories, clock.minutes) { open, categories, now ->
        CalendarState(now, open, categories.associateBy { it.id })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** Uma vez de um lembrete. Os que repetem aparecem em todos os dias em que vão tocar. */
private data class Moment(val at: LocalDateTime, val reminder: Reminder)

private fun List<Reminder>.moments(from: LocalDate, to: LocalDate): List<Moment> =
    flatMap { item -> item.momentsBetween(from, to).map { Moment(it, item) } }.sortedBy { it.at }

private const val PAST_MONTHS = 12
private const val ALL_MONTHS = 12 * 11
private const val WEEKS = 6

@Composable
fun CalendarScreen(
    start: LocalDate?, onBack: () -> Unit, onEdit: (Long) -> Unit, onNew: (LocalDate) -> Unit, viewModel: CalendarViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val current = state ?: return
    val today = current.now.toLocalDate()
    val first = rememberSaveable { YearMonth.from(today).minusMonths(PAST_MONTHS.toLong()) }
    fun page(day: LocalDate) = ChronoUnit.MONTHS.between(first, YearMonth.from(day)).toInt().coerceIn(0, ALL_MONTHS - 1)

    var day by rememberSaveable { mutableStateOf(start ?: today) }
    val pager = rememberPagerState(page(day)) { ALL_MONTHS }
    val scope = rememberCoroutineScope()
    fun turn(page: Int) { scope.launch { pager.animateScrollToPage(page.coerceIn(0, ALL_MONTHS - 1)) } }
    // Virou a folha: o dia escolhido acompanha, senão a lista de baixo falaria de outro mês.
    LaunchedEffect(pager.settledPage) {
        val month = first.plusMonths(pager.settledPage.toLong())
        if (YearMonth.from(day) != month) day = if (month == YearMonth.from(today)) today else month.atDay(1)
    }

    val holidays = remember(day) { holidaysBetween(day, day) }
    val moments = remember(day, current.reminders) { current.reminders.moments(day, day) }
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = Sizes.content)) {
            TopRow("Calendário", onBack) {
                if (day != today) TextButton({ day = today; turn(page(today)) }) { Text("Hoje", style = MaterialTheme.typography.labelLarge) }
            }
            LazyColumn(contentPadding = PaddingValues(start = Space.lg, end = Space.lg, bottom = Space.xl)) {
                item("folha") { Sheet(pager, first, current, today, day, ::turn) { day = it } }
                item("dia") { SectionTitle(day.text(today).capitalized(), Modifier.padding(top = Space.lg, bottom = Space.xs)) }
                items(holidays, { it.name }) { Text(it.name, Modifier.padding(vertical = Space.sm), palette.late, style = MaterialTheme.typography.titleMedium); if (it.optional) Muted(it.kind.capitalized()) }
                items(moments, { "${it.reminder.id} ${it.at}" }) { MomentRow(it, current) { onEdit(it.reminder.id) } }
                if (holidays.isEmpty() && moments.isEmpty()) item("nada") { Muted("Nada marcado neste dia.", Modifier.padding(vertical = Space.sm)) }
                if (day >= today) item("novo") { SecondaryButton("Novo lembrete neste dia", { onNew(day) }, Modifier.padding(top = Space.md)) }
            }
        }
    }
}

/** A folhinha presa na porta: mês, dias com os ímãs do que está marcado e os feriados em vermelho. */
@Composable
private fun Sheet(pager: PagerState, first: YearMonth, state: CalendarState, today: LocalDate, selected: LocalDate, onTurn: (Int) -> Unit, onDay: (LocalDate) -> Unit) = Box {
    val month = first.plusMonths(pager.currentPage.toLong())
    Paper(Modifier.padding(top = Space.base)) {
        Column(Modifier.padding(start = Space.xs, end = Space.xs, top = Space.lg, bottom = Space.base)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconAction(R.drawable.ic_previous, "Mês anterior", { onTurn(pager.currentPage - 1) })
                Text(month.text().capitalized(), Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineSmall)
                IconAction(R.drawable.ic_next, "Próximo mês", { onTurn(pager.currentPage + 1) })
            }
            Row(Modifier.clearAndSetSemantics { }) {
                "DSTQQSS".forEach { Text("$it", Modifier.weight(1f), palette.faded, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium) }
            }
            HorizontalPager(pager, Modifier.padding(top = Space.xs)) { page -> Days(first.plusMonths(page.toLong()), state, today, selected, onDay) }
            holidaysBetween(month.atDay(1), month.atEndOfMonth()).forEach { holiday ->
                Row(Modifier.padding(horizontal = Space.md, vertical = 2.dp), Arrangement.spacedBy(Space.sm)) {
                    Text("${holiday.date.dayOfMonth}", Modifier.widthIn(min = 22.dp), palette.late, textAlign = TextAlign.End, style = MaterialTheme.typography.titleSmall)
                    Muted(holiday.name + if (holiday.optional) ", ${holiday.kind}" else "")
                }
            }
        }
    }
    Magnet(null, Modifier.align(Alignment.TopCenter), 34.dp)
}

@Composable
private fun Days(month: YearMonth, state: CalendarState, today: LocalDate, selected: LocalDate, onDay: (LocalDate) -> Unit) {
    val from = month.atDay(1)
    val to = month.atEndOfMonth()
    val holidays = remember(month) { holidaysBetween(from, to).groupBy { it.date } }
    val moments = remember(month, state.reminders) { state.reminders.moments(from, to).groupBy { it.at.toLocalDate() } }
    val blank = from.dayOfWeek.value % 7
    // Sempre seis semanas, para a folha não mudar de altura ao virar o mês.
    Column {
        repeat(WEEKS) { week ->
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { column ->
                    val number = week * 7 + column - blank + 1
                    if (number !in 1..month.lengthOfMonth()) Spacer(Modifier.weight(1f).height(Sizes.tap))
                    else month.atDay(number).let { Day(it, today, it == selected, holidays[it].orEmpty(), moments[it].orEmpty(), state.categories, onDay) }
                }
            }
        }
    }
}

@Composable
private fun RowScope.Day(
    date: LocalDate, today: LocalDate, selected: Boolean, holidays: List<Holiday>, moments: List<Moment>, categories: Map<Long, Category>, onDay: (LocalDate) -> Unit,
) {
    val label = listOfNotNull(
        date.fullText(today), "hoje".takeIf { date == today }, holidays.joinToString { it.name }.ifEmpty { null },
        moments.size.takeIf { it > 0 }?.let { plural(it.toLong(), "lembrete", "lembretes") },
    ).joinToString()
    val mark = if (holidays.isEmpty()) palette.ink else palette.late
    Box(
        Modifier.weight(1f).height(Sizes.tap).clip(MaterialTheme.shapes.small)
            .selectable(selected, role = Role.Button) { onDay(date) }.semantics { contentDescription = label },
        Alignment.Center,
    ) {
        Column(Modifier.clearAndSetSemantics { }, horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(30.dp).then(
                    when {
                        selected -> Modifier.background(mark, CircleShape)
                        date == today -> Modifier.border(2.dp, mark, CircleShape)
                        else -> Modifier
                    },
                ),
                Alignment.Center,
            ) {
                // O círculo tem tamanho fixo, então o número não cresce com a fonte; quem precisa lê o dia por extenso embaixo.
                val size = with(LocalDensity.current) { 16.dp.toSp() }
                Text(
                    "${date.dayOfMonth}", color = if (selected) palette.onInk else mark,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = size, fontWeight = if (holidays.isEmpty()) FontWeight.Medium else FontWeight.ExtraBold),
                )
            }
            Row(Modifier.height(11.dp), Arrangement.spacedBy(2.dp), Alignment.Bottom) {
                moments.map { categories[it.reminder.categoryId] }.distinct().take(3).forEach { Magnet(it, size = 9.dp) }
            }
        }
    }
}

@Composable
private fun MomentRow(moment: Moment, state: CalendarState, onOpen: () -> Unit) {
    val reminder = moment.reminder
    val late = moment.at == reminder.ringsAt && reminder.isLate(state.now)
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).heightIn(min = 60.dp).padding(vertical = Space.xs),
        Arrangement.spacedBy(Space.md), Alignment.CenterVertically,
    ) {
        Text(moment.at.toLocalTime().text(), Modifier.widthIn(min = Sizes.time), textAlign = TextAlign.End, style = MaterialTheme.typography.titleLarge)
        Magnet(state.categories[reminder.categoryId])
        Column(Modifier.weight(1f)) {
            Text(reminder.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (late) Muted(lateText(reminder.ringsAt, state.now), color = palette.late)
            reminder.repeat?.let { Muted(it.text(reminder.start.toLocalDate(), state.now.toLocalDate())) }
        }
    }
}
