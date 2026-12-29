package tech.gomeslab.lembrou.core.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import tech.gomeslab.lembrou.core.ui.theme.palette
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset

private fun LocalDate.utc() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateDialog(day: LocalDate, from: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val dates = remember(from) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= from.utc()
            override fun isSelectableYear(year: Int) = year >= from.year
        }
    }
    val state = rememberDatePickerState(maxOf(day, from).utc(), yearRange = from.year..from.year + 20, selectableDates = dates)
    DatePickerDialog(
        onDismiss,
        confirmButton = {
            TextButton({
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
            }, enabled = state.selectedDateMillis != null) { Text("Usar esta data", style = MaterialTheme.typography.labelLarge) }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar", style = MaterialTheme.typography.labelLarge) } },
    ) { DatePicker(state, title = null, headline = null, showModeToggle = false) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(time: LocalTime, onPick: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(time.hour, time.minute, is24Hour = true)
    AlertDialog(
        onDismiss,
        confirmButton = { TextButton({ onPick(LocalTime.of(state.hour, state.minute)) }) { Text("Usar esta hora", style = MaterialTheme.typography.labelLarge) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar", style = MaterialTheme.typography.labelLarge) } },
        text = { TimePicker(state, colors = TimePickerDefaults.colors(clockDialColor = palette.seal.copy(alpha = .5f), timeSelectorUnselectedContainerColor = palette.seal.copy(alpha = .5f), timeSelectorSelectedContainerColor = palette.ink, timeSelectorSelectedContentColor = palette.onInk)) },
    )
}

/** Data e, em seguida, hora. */
@Composable
fun MomentDialog(start: LocalDateTime, from: LocalDate, onPick: (LocalDateTime) -> Unit, onDismiss: () -> Unit) {
    var day by remember { mutableStateOf<LocalDate?>(null) }
    val chosen = day
    if (chosen == null) DateDialog(start.toLocalDate(), from, { day = it }, onDismiss)
    else TimeDialog(start.toLocalTime(), { onPick(chosen.atTime(it)) }, onDismiss)
}
