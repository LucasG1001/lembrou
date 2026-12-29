package tech.gomeslab.lembrou.feature.backup.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import tech.gomeslab.lembrou.core.di.AppScope
import tech.gomeslab.lembrou.core.time.AppClock
import tech.gomeslab.lembrou.core.ui.components.Confirm
import tech.gomeslab.lembrou.core.ui.components.ErrorText
import tech.gomeslab.lembrou.core.ui.components.Group
import tech.gomeslab.lembrou.core.ui.components.Muted
import tech.gomeslab.lembrou.core.ui.components.ValueRow
import tech.gomeslab.lembrou.feature.backup.data.Backup
import tech.gomeslab.lembrou.feature.backup.data.BackupError
import tech.gomeslab.lembrou.feature.backup.data.BackupRepository
import tech.gomeslab.lembrou.feature.reminder.domain.plural
import tech.gomeslab.lembrou.feature.reminder.domain.text
import java.time.Instant
import javax.inject.Inject

/** `asking` é a cópia lida, esperando a pessoa confirmar a troca. */
data class BackupState(val message: String? = null, val failed: Boolean = false, val asking: Backup? = null)

@HiltViewModel
class BackupViewModel @Inject constructor(
    private val repository: BackupRepository, private val clock: AppClock, @AppScope private val appScope: CoroutineScope,
) : ViewModel() {
    private val _state = MutableStateFlow(BackupState())
    val state = _state.asStateFlow()

    fun fileName() = "lembrou-${clock.now().toLocalDate()}.json"

    fun export(uri: Uri) = attempt("Não deu para salvar a cópia.") {
        repository.export(uri)
        BackupState("Cópia salva.")
    }

    fun read(uri: Uri) = attempt("Não deu para abrir o arquivo.") { BackupState(asking = repository.read(uri)) }

    fun restore(backup: Backup) = attempt("Não deu para restaurar. Nada foi mudado.") {
        repository.restore(backup)
        BackupState("Cópia restaurada.")
    }

    fun cancel() = _state.update { it.copy(asking = null) }

    /** Em palavras, o que vai entrar no lugar do que está no app. */
    fun describe(backup: Backup): String {
        val at = Instant.ofEpochMilli(backup.exportedAt).atZone(clock.zone).toLocalDateTime().text(clock.now().toLocalDate())
        val open = backup.reminders.count { it.completedAt == null }.toLong()
        return "A cópia é de $at e tem ${plural(open, "lembrete", "lembretes")}. Tudo o que está no app agora será apagado."
    }

    /** Fora da tela: sair dela no meio não pode interromper uma troca. */
    private fun attempt(problem: String, block: suspend () -> BackupState) {
        appScope.launch {
            _state.value = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: BackupError) {
                BackupState(e.message, failed = true)
            } catch (_: Exception) {
                BackupState(problem, failed = true)
            }
        }
    }
}

@Composable
fun BackupGroup(viewModel: BackupViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { if (it != null) viewModel.export(it) }
    // Alguns lugares perdem o tipo do arquivo; a conferência do conteúdo é que vale.
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) viewModel.read(it) }
    Group("Cópia de segurança") {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            ValueRow("Guardar uma cópia", "Salvar", { save.launch(viewModel.fileName()) })
            ValueRow("Voltar para uma cópia", "Escolher", { open.launch(arrayOf("*/*")) })
        }
        state.message?.let { if (state.failed) ErrorText(it) else Muted(it) }
        Muted("Leva lembretes, categorias, feitos e ajustes num arquivo só. Guarde fora do celular, no Drive por exemplo.")
    }
    state.asking?.let { Confirm("Trocar tudo pela cópia?", viewModel.describe(it), "Trocar", "Cancelar", { viewModel.restore(it) }, viewModel::cancel) }
}
