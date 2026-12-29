package tech.gomeslab.lembrou.feature.reminder.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.collectLatest
import tech.gomeslab.lembrou.R
import tech.gomeslab.lembrou.core.ui.components.Choice
import tech.gomeslab.lembrou.core.ui.components.IconAction
import tech.gomeslab.lembrou.core.ui.components.Magnet
import tech.gomeslab.lembrou.core.ui.components.MagnetButton
import tech.gomeslab.lembrou.core.ui.components.Muted
import tech.gomeslab.lembrou.core.ui.components.Paper
import tech.gomeslab.lembrou.core.ui.components.PrimaryButton
import tech.gomeslab.lembrou.core.ui.components.SecondaryButton
import tech.gomeslab.lembrou.core.ui.components.SectionTitle
import tech.gomeslab.lembrou.core.ui.theme.PaperShape
import tech.gomeslab.lembrou.core.ui.theme.Sizes
import tech.gomeslab.lembrou.core.ui.theme.Space
import tech.gomeslab.lembrou.core.ui.theme.palette
import tech.gomeslab.lembrou.feature.calendar.domain.Holiday
import tech.gomeslab.lembrou.feature.reminder.domain.Category
import tech.gomeslab.lembrou.feature.reminder.domain.ListItem
import tech.gomeslab.lembrou.feature.reminder.domain.Reminder
import tech.gomeslab.lembrou.feature.reminder.domain.Section
import tech.gomeslab.lembrou.feature.reminder.domain.capitalized
import tech.gomeslab.lembrou.feature.reminder.domain.dayText
import tech.gomeslab.lembrou.feature.reminder.domain.fullText
import tech.gomeslab.lembrou.feature.reminder.domain.lateText
import tech.gomeslab.lembrou.feature.reminder.domain.ringsAt
import tech.gomeslab.lembrou.feature.reminder.domain.text
import java.time.LocalDate
import java.time.LocalDateTime

private val Section.title: String
    get() = when (this) {
        Section.LATE -> "Atrasados"
        Section.TODAY -> "Hoje"
        Section.TOMORROW -> "Amanhã"
        Section.WEEK -> "Próximos 7 dias"
        Section.LATER -> "Depois"
    }

@Composable
fun ListScreen(
    onEdit: (Long) -> Unit, onNew: (title: String) -> Unit, onCalendar: (LocalDate?) -> Unit, onDone: () -> Unit, onSettings: () -> Unit,
    onCheck: () -> Unit, viewModel: ListViewModel = hiltViewModel(),
) {
    AskForNotifications(viewModel::checkHealth)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val current = state ?: return
    var snoozing by remember { mutableStateOf<Reminder?>(null) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        // A mensagem nova troca a antiga na hora: o Desfazer é sempre da última ação.
        viewModel.notices.collectLatest { notice ->
            val result = snackbar.showSnackbar(notice.text, if (notice.undo != null) "Desfazer" else null, duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) viewModel.undo(notice)
        }
    }

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.weight(1f).widthIn(max = Sizes.content).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
            Header(current.now.toLocalDate()) {
                IconAction(R.drawable.ic_calendar, "Calendário", { onCalendar(null) })
                IconAction(R.drawable.ic_done_list, "Feitos", onDone)
                IconAction(R.drawable.ic_settings, "Ajustes", onSettings)
            }
            Filters(current.categories, current.filter, viewModel::filter)
            if (current.atRisk) RiskNote(onCheck)
            Box(Modifier.weight(1f)) {
                if (current.sections.isEmpty()) EmptyDoor(current.filter, current.any)
                else Reminders(current, onEdit, onCalendar, viewModel::done) { snoozing = it }
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(Space.sm)) {
                    Snackbar(it, containerColor = palette.ink, contentColor = palette.onInk, actionColor = palette.onInk)
                }
            }
        }
        Composer(current.now, current.times, viewModel::create, onNew)
    }
    snoozing?.let { reminder ->
        SnoozeSheet(
            reminder, current.now, current.times, { viewModel.snooze(reminder, it) },
            if (reminder.repeat == null) null else ({ viewModel.skip(reminder) }), { snoozing = null },
        )
    }
}

@Composable
private fun Header(today: LocalDate, actions: @Composable RowScope.() -> Unit) = Row(
    Modifier.fillMaxWidth().padding(start = Space.lg, end = Space.sm, top = Space.sm, bottom = Space.xs).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
        Text(today.dayOfWeek.text.capitalized(), style = MaterialTheme.typography.headlineMedium)
        Muted(today.dayText(today))
    }
    actions()
}

/** Pede para notificar assim que o app abre: sem isso ele não serve para nada. */
@Composable
private fun AskForNotifications(onAnswer: () -> Unit) {
    val context = LocalContext.current
    var asked by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onAnswer() }
    LaunchedEffect(Unit) {
        if (!asked && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        asked = true
    }
    LifecycleResumeEffect(Unit) {
        onAnswer()
        onPauseOrDispose { }
    }
}

@Composable
private fun RiskNote(onCheck: () -> Unit) = Paper(Modifier.padding(horizontal = Space.lg, vertical = Space.sm)) {
    Row(Modifier.padding(Space.base), Arrangement.spacedBy(Space.md), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Os avisos podem falhar", style = MaterialTheme.typography.titleMedium)
            Muted("Falta liberar algo no celular.")
        }
        PrimaryButton("Conferir", onCheck)
    }
}

@Composable
private fun Filters(categories: List<Category>, selected: Category?, onSelect: (Category?) -> Unit) {
    if (categories.isEmpty()) return
    LazyRow(contentPadding = PaddingValues(horizontal = Space.lg, vertical = Space.xs), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        item { Choice("Todas", selected == null, { onSelect(null) }) }
        items(categories, { it.id }) { category ->
            Choice(category.name, category == selected, { onSelect(if (category == selected) null else category) }) { Magnet(category, size = 20.dp) }
        }
    }
}

@Composable
private fun Reminders(state: ListState, onEdit: (Long) -> Unit, onDay: (LocalDate) -> Unit, onDone: (Reminder) -> Unit, onSnooze: (Reminder) -> Unit) {
    val categories = state.categories.associateBy { it.id }
    val list = rememberLazyListState()
    // Quem está no topo continua no topo. Sem isso a lista se prende ao item visível,
    // e um lembrete que acabou de atrasar entra escondido acima da tela.
    SideEffect { if (!list.canScrollBackward) list.requestScrollToItem(0) }
    LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(start = Space.lg, end = Space.lg, top = Space.base, bottom = Space.xl)) {
        state.sections.forEach { (section, lines) ->
            item(section.name) {
                SectionTitle(section.title, Modifier.animateItem().padding(top = if (section == state.sections.keys.first()) 0.dp else Space.lg, bottom = Space.xs), if (section == Section.LATE) palette.late else palette.ink)
            }
            items(lines, { it.key }) { line ->
                when (line) {
                    is ListItem.DayOff -> HolidayRow(line.holiday, section, state.now.toLocalDate(), Modifier.animateItem()) { onDay(line.holiday.date) }
                    is ListItem.Note -> {
                        val reminder = line.reminder
                        val falling = reminder in state.falling
                        val category = categories[reminder.categoryId]
                        Falling(falling) {
                            if (section == Section.LATE) LateNote(reminder, category, state.now, falling, { onEdit(reminder.id) }, { onDone(reminder) }, { onSnooze(reminder) })
                            else UpcomingRow(reminder, category, section, state.now, falling, { onEdit(reminder.id) }) { onDone(reminder) }
                        }
                    }
                }
            }
        }
    }
}

private val ListItem.key: String
    get() = when (this) {
        is ListItem.Note -> "${reminder.id} ${reminder.dueAt}"
        is ListItem.DayOff -> "${holiday.date} ${holiday.name}"
    }

/** O ímã solta e o bilhete cai, preso só por um canto. */
@Composable
private fun LazyItemScope.Falling(falling: Boolean, content: @Composable () -> Unit) {
    val fall by animateFloatAsState(if (falling) 1f else 0f, tween(if (falling) FALL_MILLIS else 0, easing = FastOutLinearInEasing), label = "queda")
    Box(
        Modifier.animateItem().graphicsLayer {
            transformOrigin = TransformOrigin(0f, 0f)
            rotationZ = fall * 5f
            translationY = fall * 72.dp.toPx()
            alpha = 1f - fall * fall
        },
    ) { content() }
}

private fun doneLabel(reminder: Reminder) = "Marcar como feito: ${reminder.title}"

@Composable
private fun LateNote(
    reminder: Reminder, category: Category?, now: LocalDateTime, falling: Boolean,
    onOpen: () -> Unit, onDone: () -> Unit, onSnooze: () -> Unit,
) = Box(Modifier.padding(bottom = Space.md)) {
    Paper(Modifier.padding(top = Sizes.tap / 2), onOpen) {
        Column(Modifier.padding(start = Space.base, end = Space.base, top = Space.xl, bottom = Space.base), Arrangement.spacedBy(Space.xs)) {
            Text(reminder.title, style = MaterialTheme.typography.headlineSmall)
            Muted(lateText(reminder.ringsAt, now), color = palette.late)
            if (reminder.note.isNotEmpty()) Muted(reminder.note, maxLines = 3)
            reminder.repeat?.let { Muted(it.text(reminder.start.toLocalDate(), now.toLocalDate())) }
            Row(Modifier.padding(top = Space.sm), Arrangement.spacedBy(Space.sm)) {
                PrimaryButton("Feito", onDone)
                SecondaryButton("Adiar", onSnooze)
            }
        }
    }
    MagnetButton(category, doneLabel(reminder), onDone, Modifier.offset(x = Space.sm), falling, 34.dp)
}

@Composable
private fun UpcomingRow(
    reminder: Reminder, category: Category?, section: Section, now: LocalDateTime, falling: Boolean, onOpen: () -> Unit, onDone: () -> Unit,
) = Row(Modifier.fillMaxWidth().clickable(onClick = onOpen).heightIn(min = 60.dp).padding(vertical = Space.xs), verticalAlignment = Alignment.CenterVertically) {
    val today = now.toLocalDate()
    Text(reminder.ringsAt.toLocalTime().text(), Modifier.widthIn(min = Sizes.time), textAlign = TextAlign.End, style = MaterialTheme.typography.titleLarge)
    MagnetButton(category, doneLabel(reminder), onDone, Modifier.padding(horizontal = Space.xs), falling)
    Column(Modifier.weight(1f)) {
        Text(reminder.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        listOfNotNull(
            reminder.ringsAt.toLocalDate().fullText(today).takeIf { section >= Section.WEEK },
            reminder.snoozedUntil?.let { "adiado, era ${reminder.dueAt.text(today)}" },
            reminder.repeat?.text(reminder.start.toLocalDate(), today),
        ).forEach { Muted(it) }
    }
}

@Composable
private fun HolidayRow(holiday: Holiday, section: Section, today: LocalDate, modifier: Modifier, onOpen: () -> Unit) = Row(
    modifier.fillMaxWidth().clickable(onClick = onOpen).heightIn(min = 60.dp).padding(vertical = Space.xs), verticalAlignment = Alignment.CenterVertically,
) {
    Spacer(Modifier.width(Sizes.time))
    Box(Modifier.padding(horizontal = Space.xs).size(Sizes.tap), Alignment.Center) { Leaf(holiday.date.dayOfMonth) }
    Column(Modifier.weight(1f)) {
        Text(holiday.name, style = MaterialTheme.typography.titleMedium)
        Muted(listOfNotNull(holiday.date.fullText(today).takeIf { section >= Section.WEEK }, holiday.kind).joinToString())
    }
}

/** Folhinha destacável com o número do dia: no lugar do ímã, porque feriado não se marca como feito. */
@Composable
private fun Leaf(day: Int) = Column(Modifier.size(Sizes.magnet).clip(PaperShape).background(palette.paper).clearAndSetSemantics { }, horizontalAlignment = Alignment.CenterHorizontally) {
    Spacer(Modifier.fillMaxWidth().height(7.dp).background(palette.ink))
    val size = with(LocalDensity.current) { 14.dp.toSp() }
    Text("$day", style = MaterialTheme.typography.titleSmall.copy(fontSize = size, lineHeight = size * 1.4f, fontWeight = FontWeight.ExtraBold))
}

@Composable
private fun EmptyDoor(filter: Category?, any: Boolean) = Column(
    Modifier.fillMaxSize().padding(horizontal = Space.xl), Arrangement.spacedBy(Space.sm, Alignment.CenterVertically), Alignment.CenterHorizontally,
) {
    Magnet(filter, size = 64.dp)
    Text(if (filter == null) "Nada para lembrar" else "Nada em ${filter.name}", Modifier.padding(top = Space.sm), style = MaterialTheme.typography.headlineSmall)
    Muted(if (any) "Os outros lembretes estão em Todas." else "Escreva aqui embaixo a primeira coisa que não pode passar.")
}
