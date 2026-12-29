package tech.gomeslab.lembrou.feature.reminder.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import tech.gomeslab.lembrou.core.ui.components.BottomBlock
import tech.gomeslab.lembrou.core.ui.components.Choice
import tech.gomeslab.lembrou.core.ui.components.Choices
import tech.gomeslab.lembrou.core.ui.components.Field
import tech.gomeslab.lembrou.core.ui.components.PrimaryButton
import tech.gomeslab.lembrou.core.ui.theme.Space
import tech.gomeslab.lembrou.feature.reminder.domain.DayTimes
import tech.gomeslab.lembrou.feature.reminder.domain.createOptions
import java.time.LocalDateTime

/** O bloquinho no pé da porta: escreve, escolhe quando e pronto. `focused` já abre com o teclado. */
@Composable
fun Composer(now: LocalDateTime, times: DayTimes, onCreate: (String, LocalDateTime) -> Unit, onMore: (String) -> Unit, focused: Boolean = false) {
    var text by rememberSaveable { mutableStateOf("") }
    var choosing by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val writing = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (focused) writing.requestFocus() }
    fun clear() {
        text = ""
        choosing = false
        focus.clearFocus()
    }

    BottomBlock {
        Row(Modifier.padding(start = Space.xs, end = Space.md, top = Space.xs, bottom = Space.xs), Arrangement.spacedBy(Space.sm), Alignment.CenterVertically) {
            Field(text, { text = it; if (it.isBlank()) choosing = false }, "O que você precisa lembrar?", Modifier.weight(1f).heightIn(max = 140.dp).focusRequester(writing), underline = false)
            if (!choosing) PrimaryButton("Criar", { choosing = true }, enabled = text.isNotBlank())
        }
        AnimatedVisibility(choosing) {
            Column(Modifier.padding(start = Space.lg, end = Space.lg, bottom = Space.base), Arrangement.spacedBy(Space.sm)) {
                Text("Quando?", style = MaterialTheme.typography.titleMedium)
                Choices {
                    createOptions(now, times).forEach { option -> Choice(option.label, false, { onCreate(text, option.at); clear() }) }
                    Choice("Escolher", false, { onMore(text); clear() })
                }
            }
        }
    }
}
