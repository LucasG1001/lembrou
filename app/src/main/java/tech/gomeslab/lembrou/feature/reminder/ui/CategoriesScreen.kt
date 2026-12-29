package tech.gomeslab.lembrou.feature.reminder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import tech.gomeslab.lembrou.core.di.AppScope
import tech.gomeslab.lembrou.core.ui.components.Confirm
import tech.gomeslab.lembrou.core.ui.components.Field
import tech.gomeslab.lembrou.core.ui.components.Magnet
import tech.gomeslab.lembrou.core.ui.components.Page
import tech.gomeslab.lembrou.core.ui.components.PrimaryButton
import tech.gomeslab.lembrou.core.ui.components.SecondaryButton
import tech.gomeslab.lembrou.core.ui.theme.Sizes
import tech.gomeslab.lembrou.core.ui.theme.Space
import tech.gomeslab.lembrou.core.ui.theme.face
import tech.gomeslab.lembrou.core.ui.theme.palette
import tech.gomeslab.lembrou.feature.reminder.data.ReminderRepository
import tech.gomeslab.lembrou.feature.reminder.domain.Category
import tech.gomeslab.lembrou.feature.reminder.domain.MagnetColor
import tech.gomeslab.lembrou.feature.reminder.domain.MagnetShape
import javax.inject.Inject

@HiltViewModel
class CategoriesViewModel @Inject constructor(private val repository: ReminderRepository, @AppScope private val appScope: CoroutineScope) : ViewModel() {
    val categories = repository.categories.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    fun save(category: Category) { appScope.launch { repository.save(category.copy(name = category.name.trim())) } }
    fun delete(category: Category) { appScope.launch { repository.delete(category) } }
}

private val MagnetColor.label: String
    get() = when (this) {
        MagnetColor.BLUE -> "azul"
        MagnetColor.GREEN -> "verde"
        MagnetColor.YELLOW -> "amarelo"
        MagnetColor.ORANGE -> "laranja"
        MagnetColor.PINK -> "rosa"
        MagnetColor.PURPLE -> "roxo"
        MagnetColor.TEAL -> "turquesa"
        MagnetColor.BROWN -> "marrom"
    }

private val MagnetShape.label: String
    get() = when (this) {
        MagnetShape.CIRCLE -> "círculo"
        MagnetShape.SQUARE -> "quadrado"
        MagnetShape.DIAMOND -> "losango"
        MagnetShape.HEART -> "coração"
        MagnetShape.FLOWER -> "flor"
        MagnetShape.STAR -> "estrela"
        MagnetShape.DROP -> "gota"
        MagnetShape.TRIANGLE -> "triângulo"
    }

@Composable
fun CategoriesScreen(onBack: () -> Unit, viewModel: CategoriesViewModel = hiltViewModel()) {
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val current = categories ?: return
    var editing by remember { mutableStateOf<Category?>(null) }
    // A nova já nasce com uma combinação ainda não usada.
    val fresh = Category(
        name = "", color = (MagnetColor.entries - current.map { it.color }.toSet()).firstOrNull() ?: MagnetColor.BLUE,
        shape = (MagnetShape.entries - current.map { it.shape }.toSet()).firstOrNull() ?: MagnetShape.CIRCLE,
    )
    Page("Categorias", onBack, bottom = { PrimaryButton("Nova categoria", { editing = fresh }, Modifier.fillMaxWidth()) }) {
        Column {
            current.forEach { category ->
                Row(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { editing = category }.heightIn(min = 60.dp).padding(horizontal = Space.xs),
                    Arrangement.spacedBy(Space.base), Alignment.CenterVertically,
                ) {
                    Magnet(category, size = 32.dp)
                    Text(category.name, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
    editing?.let { CategorySheet(it, viewModel::save, viewModel::delete) { editing = null } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategorySheet(category: Category, onSave: (Category) -> Unit, onDelete: (Category) -> Unit, onDismiss: () -> Unit) {
    var edited by remember { mutableStateOf(category) }
    var deleting by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = palette.enamel) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = Space.lg).padding(bottom = Space.lg), Arrangement.spacedBy(Space.lg)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.base), verticalAlignment = Alignment.CenterVertically) {
                Magnet(edited, size = 56.dp)
                Field(edited.name, { if (it.length <= 24) edited = edited.copy(name = it) }, "Nome da categoria", singleLine = true)
            }
            Options(MagnetShape.entries, edited.shape, { it.label }, { edited = edited.copy(shape = it) }) { Magnet(edited.color.face, it, size = 26.dp) }
            Options(MagnetColor.entries, edited.color, { it.label }, { edited = edited.copy(color = it) }) { Magnet(it.face, edited.shape, size = 26.dp) }
            PrimaryButton("Salvar", { onSave(edited); onDismiss() }, Modifier.fillMaxWidth(), edited.name.isNotBlank())
            if (category.id != 0L) SecondaryButton("Excluir categoria", { deleting = true }, Modifier.fillMaxWidth(), color = palette.late)
        }
    }
    if (deleting) Confirm("Excluir ${category.name}?", "Os lembretes dela continuam, mas ficam sem categoria.", "Excluir", "Cancelar", { onDelete(category); onDismiss() }) { deleting = false }
}

@Composable
private fun <T> Options(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, content: @Composable (T) -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        options.chunked(options.size / 2).forEach { line ->
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                line.forEach { option ->
                    val on = option == selected
                    Box(
                        Modifier.size(Sizes.tap + 8.dp).clip(CircleShape).background(if (on) palette.paper else palette.enamel)
                            .then(if (on) Modifier.border(2.dp, palette.ink, CircleShape) else Modifier)
                            .selectable(on, role = Role.RadioButton) { onSelect(option) }.semantics { contentDescription = label(option) },
                        Alignment.Center,
                    ) { content(option) }
                }
            }
        }
    }
