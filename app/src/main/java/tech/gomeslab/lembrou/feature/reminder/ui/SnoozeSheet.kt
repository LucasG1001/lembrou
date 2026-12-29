package tech.gomeslab.lembrou.feature.reminder.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import tech.gomeslab.lembrou.core.ui.components.MomentDialog
import tech.gomeslab.lembrou.core.ui.components.Muted
import tech.gomeslab.lembrou.core.ui.theme.Space
import tech.gomeslab.lembrou.core.ui.theme.palette
import tech.gomeslab.lembrou.feature.reminder.domain.DayTimes
import tech.gomeslab.lembrou.feature.reminder.domain.Reminder
import tech.gomeslab.lembrou.feature.reminder.domain.snoozeOptions
import tech.gomeslab.lembrou.feature.reminder.domain.text
import java.time.LocalDateTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SnoozeSheet(
    reminder: Reminder, now: LocalDateTime, times: DayTimes, onSnooze: (LocalDateTime) -> Unit, onSkip: (() -> Unit)?, onDismiss: () -> Unit,
) {
    var picking by remember { mutableStateOf(false) }
    if (picking) {
        // Hora já passada hoje não adia nada: fica como está até a pessoa escolher outra.
        MomentDialog(now.plusHours(1), now.toLocalDate(), { if (it > now) { onSnooze(it); onDismiss() } }, onDismiss)
        return
    }
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = palette.paper) {
        Column(Modifier.padding(bottom = Space.base)) {
            Text("Adiar", Modifier.padding(horizontal = Space.xl), style = MaterialTheme.typography.headlineMedium)
            Muted(reminder.title, Modifier.padding(horizontal = Space.xl).padding(bottom = Space.sm), maxLines = 1)
            snoozeOptions(now, times).forEach { option ->
                Option(option.label, option.at.let { if (it.toLocalDate() == now.toLocalDate()) it.toLocalTime().text() else it.text(now.toLocalDate()) }) { onSnooze(option.at); onDismiss() }
            }
            Option("Escolher dia e hora", null) { picking = true }
            if (onSkip != null) {
                HorizontalDivider(Modifier.padding(vertical = Space.xs))
                Option("Pular esta vez", null) { onSkip(); onDismiss() }
            }
        }
    }
}

@Composable
private fun Option(label: String, detail: String?, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 54.dp).padding(horizontal = Space.xl, vertical = Space.md),
    Arrangement.spacedBy(Space.base), Alignment.CenterVertically,
) {
    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (detail != null) Muted(detail)
}
