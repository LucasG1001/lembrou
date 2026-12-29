package tech.gomeslab.lembrou.core.ui.components

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.applyCanvas
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withTranslation
import tech.gomeslab.lembrou.core.ui.theme.PlainMagnet
import tech.gomeslab.lembrou.core.ui.theme.Sizes
import tech.gomeslab.lembrou.core.ui.theme.edge
import tech.gomeslab.lembrou.core.ui.theme.face
import tech.gomeslab.lembrou.feature.reminder.domain.Category
import tech.gomeslab.lembrou.feature.reminder.domain.MagnetShape
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val DEPTH = 0.09f

private fun rounded(points: List<Offset>, radius: Float) = Path().apply {
    points.forEachIndexed { index, corner ->
        val before = points[(index + points.size - 1) % points.size]
        val after = points[(index + 1) % points.size]
        val enter = corner + (before - corner) * (radius / (before - corner).getDistance())
        val leave = corner + (after - corner) * (radius / (after - corner).getDistance())
        if (index == 0) moveTo(enter.x, enter.y) else lineTo(enter.x, enter.y)
        quadraticTo(corner.x, corner.y, leave.x, leave.y)
    }
    close()
}

private fun around(count: Int, radius: (Int) -> Float, center: Offset) = List(count) {
    val angle = 2 * PI * it / count - PI / 2
    center + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * radius(it)
}

/** Contorno do ímã num quadrado de lado `s`. */
fun MagnetShape.path(s: Float): Path = when (this) {
    MagnetShape.CIRCLE -> Path().apply { addOval(Rect(s * .04f, s * .04f, s * .96f, s * .96f)) }
    MagnetShape.SQUARE -> rounded(listOf(Offset(s * .08f, s * .08f), Offset(s * .92f, s * .08f), Offset(s * .92f, s * .92f), Offset(s * .08f, s * .92f)), s * .2f)
    MagnetShape.DIAMOND -> rounded(listOf(Offset(s * .5f, 0f), Offset(s, s * .5f), Offset(s * .5f, s), Offset(0f, s * .5f)), s * .16f)
    MagnetShape.TRIANGLE -> rounded(listOf(Offset(s * .5f, s * .02f), Offset(s, s * .93f), Offset(0f, s * .93f)), s * .2f)
    MagnetShape.STAR -> rounded(around(10, { if (it % 2 == 0) s * .54f else s * .29f }, Offset(s * .5f, s * .53f)), s * .08f)
    MagnetShape.FLOWER -> Path().apply {
        around(6, { s * .29f }, Offset(s * .5f, s * .5f)).forEach { addOval(Rect(it, s * .205f)) }
        addOval(Rect(Offset(s * .5f, s * .5f), s * .26f))
    }
    MagnetShape.HEART -> Path().apply {
        moveTo(s * .5f, s * .95f)
        cubicTo(s * .16f, s * .7f, 0f, s * .5f, 0f, s * .31f)
        cubicTo(0f, s * .15f, s * .12f, s * .05f, s * .26f, s * .05f)
        cubicTo(s * .36f, s * .05f, s * .45f, s * .1f, s * .5f, s * .2f)
        cubicTo(s * .55f, s * .1f, s * .64f, s * .05f, s * .74f, s * .05f)
        cubicTo(s * .88f, s * .05f, s, s * .15f, s, s * .31f)
        cubicTo(s, s * .5f, s * .84f, s * .7f, s * .5f, s * .95f)
        close()
    }
    MagnetShape.DROP -> Path().apply {
        moveTo(s * .5f, 0f)
        cubicTo(s * .62f, s * .2f, s * .87f, s * .4f, s * .87f, s * .62f)
        cubicTo(s * .87f, s * .83f, s * .7f, s, s * .5f, s)
        cubicTo(s * .3f, s, s * .13f, s * .83f, s * .13f, s * .62f)
        cubicTo(s * .13f, s * .4f, s * .38f, s * .2f, s * .5f, 0f)
        close()
    }
}

/** O mesmo ímã como imagem, para onde o Compose não chega: notificação e widget. */
fun magnetBitmap(category: Category?, size: Int): Bitmap {
    val face = category?.color?.face ?: PlainMagnet
    val depth = size * DEPTH
    val path = (category?.shape ?: MagnetShape.CIRCLE).path(size - depth).asAndroidPath()
    return createBitmap(size, size).applyCanvas {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        withTranslation(depth / 2, depth) { drawPath(path, paint.apply { color = face.edge.toArgb() }) }
        withTranslation(depth / 2) { drawPath(path, paint.apply { color = face.toArgb() }) }
    }
}

/** Ímã da categoria, com a lateral aparecendo embaixo. Sem categoria, é um botão neutro. */
@Composable
fun Magnet(category: Category?, modifier: Modifier = Modifier, size: Dp = Sizes.magnet, pressed: Boolean = false, checked: Boolean = false) =
    Magnet(category?.color?.face ?: PlainMagnet, category?.shape ?: MagnetShape.CIRCLE, modifier, size, pressed, checked)

@Composable
fun Magnet(face: Color, shape: MagnetShape, modifier: Modifier = Modifier, size: Dp = Sizes.magnet, pressed: Boolean = false, checked: Boolean = false) {
    Spacer(
        modifier.size(size).drawWithCache {
            val depth = this.size.width * DEPTH
            val side = this.size.width - depth
            val path = shape.path(side)
            val check = Path().apply {
                moveTo(side * .32f, side * .52f)
                lineTo(side * .46f, side * .65f)
                lineTo(side * .69f, side * .39f)
            }
            val sink = if (pressed) depth else 0f
            onDrawBehind {
                translate(depth / 2, depth) { drawPath(path, face.edge) }
                translate(depth / 2, sink) {
                    drawPath(path, face)
                    if (checked) drawPath(check, Color.White, style = Stroke(side * .12f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        },
    )
}

@Composable
fun MagnetButton(category: Category?, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, checked: Boolean = false, size: Dp = Sizes.magnet) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    Box(
        modifier.size(Sizes.tap)
            .clickable(source, ripple(bounded = false, radius = Sizes.tap / 2), role = Role.Button) {
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                onClick()
            }
            .semantics { contentDescription = description },
        Alignment.Center,
    ) { Magnet(category, size = size, pressed = pressed || checked, checked = checked) }
}
