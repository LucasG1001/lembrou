package tech.gomeslab.lembrou.core.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import tech.gomeslab.lembrou.R
import tech.gomeslab.lembrou.core.ui.theme.PaperShape
import tech.gomeslab.lembrou.core.ui.theme.Sizes
import tech.gomeslab.lembrou.core.ui.theme.Space
import tech.gomeslab.lembrou.core.ui.theme.palette

@Composable
fun IconAction(@DrawableRes icon: Int, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = palette.ink) =
    IconButton(onClick, modifier.size(Sizes.tap)) { Icon(painterResource(icon), description, Modifier.size(24.dp), tint) }

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) = Button(
    onClick, modifier.heightIn(min = Sizes.tap), enabled, CircleShape,
    ButtonDefaults.buttonColors(disabledContainerColor = palette.seal, disabledContentColor = palette.faded),
    contentPadding = PaddingValues(horizontal = Space.lg, vertical = Space.sm),
) { Text(text, style = MaterialTheme.typography.labelLarge) }

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, color: Color = palette.ink) = Button(
    onClick, modifier.heightIn(min = Sizes.tap), enabled, CircleShape,
    ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = color, disabledContainerColor = Color.Transparent),
    border = BorderStroke(1.5.dp, if (enabled) color.copy(alpha = .45f) else palette.seal),
    contentPadding = PaddingValues(horizontal = Space.lg, vertical = Space.sm),
) { Text(text, style = MaterialTheme.typography.labelLarge) }

/** Opção que liga e desliga. Ligada é tinta cheia; desligada é só o contorno. */
@Composable
fun Choice(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, leading: (@Composable () -> Unit)? = null) = Row(
    modifier.clip(CircleShape)
        .then(if (selected) Modifier.background(palette.ink) else Modifier.background(palette.seal.copy(alpha = .45f)))
        .selectable(selected, role = Role.Checkbox, onClick = onClick)
        .heightIn(min = 44.dp).padding(horizontal = if (leading == null) Space.base else Space.md, vertical = Space.sm),
    Arrangement.spacedBy(Space.sm, Alignment.CenterHorizontally), Alignment.CenterVertically,
) {
    leading?.invoke()
    Text(text, color = if (selected) palette.onInk else palette.ink, style = MaterialTheme.typography.labelLarge)
}

@Composable
fun Choices(content: @Composable () -> Unit) =
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.sm), Arrangement.spacedBy(Space.sm)) { content() }

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, color: Color = palette.ink) =
    Text(text, modifier.semantics { heading() }, color, style = MaterialTheme.typography.titleLarge)

/** Título com o que é dele embaixo. */
@Composable
fun Group(title: String, content: @Composable () -> Unit) = Column(Modifier.padding(top = Space.sm), Arrangement.spacedBy(Space.md)) {
    SectionTitle(title)
    content()
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier, color: Color = palette.faded, maxLines: Int = Int.MAX_VALUE) =
    Text(text, modifier, color, style = MaterialTheme.typography.bodyMedium, maxLines = maxLines, overflow = TextOverflow.Ellipsis)

@Composable
fun ErrorText(text: String?, modifier: Modifier = Modifier) {
    if (text != null) Text(text, modifier, palette.late, style = MaterialTheme.typography.bodyMedium)
}

@Composable
fun Paper(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) = Surface(
    modifier.fillMaxWidth(), PaperShape, palette.paper, palette.ink,
) { Column(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick), content = content) }

@Composable
fun Field(
    value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge, singleLine: Boolean = false, options: KeyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    underline: Boolean = true,
) = TextField(
    value, onChange, modifier.fillMaxWidth(), textStyle = style, singleLine = singleLine, keyboardOptions = options, shape = PaperShape,
    placeholder = { Text(placeholder, style = style, color = palette.faded) },
    colors = TextFieldDefaults.colors(
        focusedContainerColor = palette.paper, unfocusedContainerColor = palette.paper,
        focusedIndicatorColor = if (underline) palette.ink else Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
    ),
)

/** Linha que abre uma escolha: nome à esquerda, valor atual à direita. */
@Composable
fun ValueRow(label: String, value: String, onClick: () -> Unit, modifier: Modifier = Modifier) = Row(
    modifier.fillMaxWidth().clip(PaperShape).background(palette.paper).clickable(role = Role.Button, onClick = onClick)
        .heightIn(min = 56.dp).padding(horizontal = Space.base, vertical = Space.md),
    Arrangement.spacedBy(Space.base), Alignment.CenterVertically,
) {
    Text(label, Modifier.weight(1f), palette.faded, style = MaterialTheme.typography.bodyLarge)
    Text(value, style = MaterialTheme.typography.titleMedium)
}

@Composable
fun SwitchRow(label: String, on: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().clip(PaperShape).background(palette.paper).toggleable(on, role = Role.Switch, onValueChange = onChange)
        .heightIn(min = 56.dp).padding(horizontal = Space.base, vertical = Space.sm),
    Arrangement.spacedBy(Space.base), Alignment.CenterVertically,
) {
    Text(label, Modifier.weight(1f), palette.ink, style = MaterialTheme.typography.bodyLarge)
    Switch(on, null)
}

@Composable
fun TopRow(title: String, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit = {}) = Row(
    Modifier.fillMaxWidth().padding(start = if (onBack == null) Space.lg else Space.xs, end = Space.sm, top = Space.sm, bottom = Space.xs).heightIn(min = 56.dp),
    Arrangement.spacedBy(Space.xs), Alignment.CenterVertically,
) {
    if (onBack != null) IconAction(R.drawable.ic_back, "Voltar", onBack)
    Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
    actions()
}

/** Bloco preso no pé da tela, sempre acima do teclado e indo até a borda. */
@Composable
fun BottomBlock(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().background(palette.paper)
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    HorizontalDivider(thickness = 2.dp, color = palette.seal)
    Column(Modifier.widthIn(max = Sizes.content), content = content)
}

/** Tela com rolagem e, se houver, um bloco fixo embaixo. */
@Composable
fun Page(
    title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {},
    bottom: (@Composable ColumnScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit,
) = Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
    val sides = WindowInsetsSides.Top + WindowInsetsSides.Horizontal
    Column(Modifier.weight(1f).widthIn(max = Sizes.content).windowInsetsPadding(WindowInsets.safeDrawing.only(if (bottom == null) sides + WindowInsetsSides.Bottom else sides))) {
        TopRow(title, onBack, actions)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.lg).padding(top = Space.sm, bottom = Space.xl),
            Arrangement.spacedBy(Space.base), content = content,
        )
    }
    if (bottom != null) BottomBlock { Column(Modifier.fillMaxWidth().padding(horizontal = Space.lg, vertical = Space.md), Arrangement.spacedBy(Space.sm), content = bottom) }
}

@Composable
fun Confirm(title: String, text: String, confirm: String, dismiss: String, onConfirm: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismiss,
    confirmButton = { TextButton({ onDismiss(); onConfirm() }) { Text(confirm, color = palette.late, style = MaterialTheme.typography.labelLarge) } },
    dismissButton = { TextButton(onDismiss) { Text(dismiss, style = MaterialTheme.typography.labelLarge) } },
    title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
    text = { Text(text, style = MaterialTheme.typography.bodyLarge) },
)
