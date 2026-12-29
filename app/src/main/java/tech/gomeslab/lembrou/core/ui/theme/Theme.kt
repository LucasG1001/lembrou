package tech.gomeslab.lembrou.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tech.gomeslab.lembrou.R
import tech.gomeslab.lembrou.feature.reminder.domain.MagnetColor

/** Porta de geladeira: esmalte no fundo, bilhete de papel, tinta. Cor viva só nos ímãs e no atrasado. */
@Immutable
data class Palette(
    val enamel: Color,
    val paper: Color,
    val ink: Color,
    val faded: Color,
    val seal: Color,
    val late: Color,
    val onInk: Color,
    val dark: Boolean,
)

val DayPalette = Palette(
    enamel = Color(0xFFE1ECE9), paper = Color(0xFFFFFFFF), ink = Color(0xFF14302F), faded = Color(0xFF4C6664),
    seal = Color(0xFFBDCFCB), late = Color(0xFFC8102E), onInk = Color(0xFFFFFFFF), dark = false,
)
val NightPalette = Palette(
    enamel = Color(0xFF122628), paper = Color(0xFF1D3639), ink = Color(0xFFE6F0ED), faded = Color(0xFF9DB5B1),
    seal = Color(0xFF34504F), late = Color(0xFFFF8078), onInk = Color(0xFF122628), dark = true,
)

private val LocalPalette = staticCompositionLocalOf { DayPalette }

val palette: Palette
    @Composable @ReadOnlyComposable get() = LocalPalette.current

val MagnetColor.face: Color
    get() = when (this) {
        MagnetColor.BLUE -> Color(0xFF2F7FE0)
        MagnetColor.GREEN -> Color(0xFF22A35A)
        MagnetColor.YELLOW -> Color(0xFFF5BE1B)
        MagnetColor.ORANGE -> Color(0xFFF07D24)
        MagnetColor.PINK -> Color(0xFFEC5A9E)
        MagnetColor.PURPLE -> Color(0xFF9A6EEA)
        MagnetColor.TEAL -> Color(0xFF12A7A5)
        MagnetColor.BROWN -> Color(0xFFB07F5A)
    }

/** Ímã de quem não tem categoria. */
val PlainMagnet = Color(0xFF8CA39F)

/** Lateral do ímã. É ela que garante o contraste do amarelo no tema claro. */
val Color.edge: Color get() = lerp(this, Color(0xFF14201F), 0.45f)

object Space {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val base = 16.dp
    val lg = 20.dp
    val xl = 28.dp
}

object Sizes {
    val tap = 48.dp
    val magnet = 28.dp
    val content = 640.dp

    /** Cabe "20:00" no tamanho em que o celular mostra as letras, para os ímãs continuarem alinhados. */
    val time: Dp @Composable get() = with(LocalDensity.current) { MaterialTheme.typography.titleLarge.fontSize.toDp() * 2.6f }
}

val PaperShape = RoundedCornerShape(3.dp)

@OptIn(ExperimentalTextApi::class)
private fun gabarito(weight: Int) =
    Font(R.font.gabarito, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

private val Gabarito = FontFamily(gabarito(400), gabarito(500), gabarito(600), gabarito(700), gabarito(800))

private fun text(size: Int, line: Int, weight: Int = 400) = TextStyle(
    fontFamily = Gabarito, fontWeight = FontWeight(weight), fontSize = size.sp, lineHeight = line.sp,
    letterSpacing = 0.sp, fontFeatureSettings = "tnum",
)

private val AppTypography = Typography(
    displayLarge = text(52, 60, 700), displayMedium = text(44, 52, 700), displaySmall = text(34, 38, 800), headlineLarge = text(28, 32, 800), headlineMedium = text(24, 29, 800),
    headlineSmall = text(21, 26, 700), titleLarge = text(20, 25, 700), titleMedium = text(17, 22, 600), titleSmall = text(15, 20, 600),
    bodyLarge = text(16, 22), bodyMedium = text(15, 21), bodySmall = text(14, 19),
    labelLarge = text(16, 20, 600), labelMedium = text(14, 18, 500), labelSmall = text(13, 17, 500),
)

private fun Palette.scheme() = (if (dark) darkColorScheme() else lightColorScheme()).copy(
    primary = ink, onPrimary = onInk, primaryContainer = seal, onPrimaryContainer = ink,
    secondary = ink, onSecondary = onInk, secondaryContainer = seal, onSecondaryContainer = ink,
    tertiary = ink, onTertiary = onInk, tertiaryContainer = seal, onTertiaryContainer = ink,
    background = enamel, onBackground = ink, surface = enamel, onSurface = ink, surfaceVariant = seal, onSurfaceVariant = faded,
    surfaceTint = Color.Transparent, surfaceContainerLowest = paper, surfaceContainerLow = paper, surfaceContainer = paper,
    surfaceContainerHigh = paper, surfaceContainerHighest = paper, outline = faded, outlineVariant = seal,
    error = late, onError = onInk, inverseSurface = ink, inverseOnSurface = enamel, inversePrimary = enamel,
)

@Composable
fun LembrouTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = if (dark) NightPalette else DayPalette
    CompositionLocalProvider(LocalPalette provides colors) {
        MaterialTheme(
            colorScheme = colors.scheme(), typography = AppTypography,
            shapes = Shapes(
                extraSmall = RoundedCornerShape(3.dp), small = RoundedCornerShape(6.dp), medium = RoundedCornerShape(10.dp),
                large = RoundedCornerShape(16.dp), extraLarge = RoundedCornerShape(20.dp),
            ),
            content = content,
        )
    }
}
