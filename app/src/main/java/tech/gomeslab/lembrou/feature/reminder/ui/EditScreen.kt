package tech.gomeslab.lembrou.feature.reminder.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tech.gomeslab.lembrou.R
import tech.gomeslab.lembrou.core.ui.components.Confirm
import tech.gomeslab.lembrou.core.ui.components.ErrorText
import tech.gomeslab.lembrou.core.ui.components.IconAction
import tech.gomeslab.lembrou.core.ui.components.Page
import tech.gomeslab.lembrou.core.ui.components.PrimaryButton
import tech.gomeslab.lembrou.core.ui.components.SecondaryButton
import tech.gomeslab.lembrou.feature.reminder.domain.Draft
import tech.gomeslab.lembrou.feature.reminder.domain.Reminder
import tech.gomeslab.lembrou.feature.reminder.domain.aheadText
import tech.gomeslab.lembrou.feature.reminder.domain.firstDue
import tech.gomeslab.lembrou.feature.reminder.domain.isLate
import tech.gomeslab.lembrou.feature.reminder.domain.lateText
import tech.gomeslab.lembrou.feature.reminder.domain.ringsAt
import tech.gomeslab.lembrou.feature.reminder.domain.text
import tech.gomeslab.lembrou.feature.reminder.domain.toDraft
import java.time.LocalDateTime

@Composable
fun EditScreen(onBack: () -> Unit, viewModel: EditViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val missing by viewModel.missing.collectAsStateWithLifecycle()
    LaunchedEffect(missing) { if (missing) onBack() }
    val current = state ?: return
    val titleFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (current.original == null && current.draft.title.isEmpty()) titleFocus.requestFocus() }
    var leaving by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val back = { if (current.changed) leaving = true else onBack() }
    BackHandler(current.changed) { leaving = true }

    Page(
        if (current.original == null) "Novo lembrete" else "Lembrete", back,
        actions = { if (current.original != null) IconAction(R.drawable.ic_delete, "Excluir", { deleting = true }) },
        bottom = {
            val moment = whenText(current.draft, current.original, current.now)
            if (current.problem != null) ErrorText(current.problem.text()) else if (moment != null) Text(moment, style = MaterialTheme.typography.titleSmall)
            PrimaryButton("Salvar", { if (viewModel.save()) onBack() }, Modifier.fillMaxWidth())
        },
    ) {
        DraftFields(current.draft, viewModel::change, current.categories, current.now, current.times, titleFocus)
        if (current.original?.repeat != null && !current.changed) {
            SecondaryButton("Pular esta vez", { viewModel.skip(); onBack() }, Modifier.fillMaxWidth())
        }
    }
    if (leaving) Confirm("Descartar as mudanças?", "O que você mudou neste lembrete não foi salvo.", "Descartar", "Continuar editando", onBack) { leaving = false }
    if (deleting) Confirm("Excluir este lembrete?", "Ele sai da lista e não avisa mais. O histórico de feitos continua.", "Excluir", "Cancelar", { viewModel.delete(); onBack() }) { deleting = false }
}

/** Confirma em uma frase quando vai tocar, para um engano de data aparecer antes de salvar. */
private fun whenText(draft: Draft, original: Reminder?, now: LocalDateTime): String? {
    if (original != null && draft.copy(title = "", note = "", categoryId = null, early = emptyList()) == original.toDraft().copy(title = "", note = "", categoryId = null, early = emptyList())) {
        return if (original.isLate(now)) "Atrasado: ${lateText(original.ringsAt, now)}." else "Toca ${original.ringsAt.text(now.toLocalDate())}, ${aheadText(original.ringsAt, now)}."
    }
    val due = draft.firstDue(now, original)?.takeIf { it > now } ?: return null
    return "Toca ${due.text(now.toLocalDate())}, ${aheadText(due, now)}."
}
