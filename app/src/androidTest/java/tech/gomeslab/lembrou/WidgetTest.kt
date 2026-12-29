package tech.gomeslab.lembrou

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Parcel
import android.os.SystemClock
import android.util.SizeF
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import tech.gomeslab.lembrou.core.di.appEntry
import tech.gomeslab.lembrou.core.ui.theme.DayPalette
import tech.gomeslab.lembrou.core.ui.theme.NightPalette
import tech.gomeslab.lembrou.feature.calendar.domain.holidaysBetween
import tech.gomeslab.lembrou.feature.reminder.domain.Category
import tech.gomeslab.lembrou.feature.reminder.domain.MagnetColor
import tech.gomeslab.lembrou.feature.reminder.domain.MagnetShape
import tech.gomeslab.lembrou.feature.reminder.domain.Reminder
import tech.gomeslab.lembrou.feature.widget.WidgetUpdater
import tech.gomeslab.lembrou.feature.widget.widgetLines
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

/** Desenha o widget como a tela inicial faria, sem colocar nada nela. */
@RunWith(AndroidJUnit4::class)
class WidgetTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val now: LocalDateTime = LocalDateTime.parse("2026-12-29T15:00")
    private val holidays = holidaysBetween(now.toLocalDate(), now.toLocalDate().plusDays(7))
    private val categories = MagnetColor.entries.zip(MagnetShape.entries).mapIndexed { index, (color, shape) -> Category(index + 1L, "Categoria $index", color, shape) }.associateBy { it.id }

    /** O primeiro atrasado, os outros a cada 7 horas. */
    private fun reminders(count: Int) = List(count) {
        val at = now.minusHours(6).plusHours(it * 7L)
        Reminder(it + 1L, if (it == 2) "Levar os documentos do carro para renovar o seguro" else "Lembrete ${it + 1}", categoryId = it % 9L, start = at, handledAt = 0)
    }

    private fun themed(dark: Boolean = false, font: Float = 1f): Context = context.createConfigurationContext(
        Configuration(context.resources.configuration).apply {
            fontScale = font
            uiMode = uiMode and Configuration.UI_MODE_NIGHT_MASK.inv() or if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        },
    )

    private fun draw(themed: Context, count: Int, width: Int, height: Int, today: LocalDate = now.toLocalDate()): View {
        val density = themed.resources.displayMetrics.density
        fun exactly(dp: Int) = MeasureSpec.makeMeasureSpec((dp * density).toInt(), MeasureSpec.EXACTLY)
        lateinit var view: View
        instrumentation.runOnMainSync {
            val lines = widgetLines(reminders(count), if (count == 0) emptyList() else holidays, now)
            view = WidgetUpdater(themed).draw(lines, categories, today, height.toFloat()).apply(themed, FrameLayout(themed))
            view.measure(exactly(width), exactly(height))
            view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        }
        return view
    }

    private fun View.texts(): List<TextView> = when {
        !isVisible -> emptyList()
        this is TextView -> listOf(this)
        this is ViewGroup -> children.flatMap { it.texts() }.toList()
        else -> emptyList()
    }

    private fun View.bottomIn(root: View): Int = generateSequence(this) { it.parent as? View }.takeWhile { it != root }.sumOf { it.top } + height

    @Test
    fun mostraOsProximosEQuantosFicaramDeFora() {
        val texts = draw(themed(), 12, 320, 280).texts()
        assertEquals("Terça, 29 de dezembro", texts.first().text)
        assertEquals(listOf("Lembrete 1", "Era às 9:00", "Lembrete 2", "Hoje, 16:00"), texts.drop(1).take(4).map { it.text.toString() })
        assertEquals(DayPalette.late.toArgb(), texts[2].currentTextColor)
        assertEquals(DayPalette.faded.toArgb(), texts[4].currentTextColor)
        // (280 - 72 - 26) / 50 = 3 linhas; os outros 9 lembretes e o feriado viram contagem.
        assertEquals("e mais 10", texts.last().text)
    }

    @Test
    fun vazioDizQueEstaVazio() = assertEquals(listOf("Terça, 29 de dezembro", "Nada para lembrar."), draw(themed(), 0, 320, 280).texts().map { it.text.toString() })

    @Test
    fun nadaFicaCortadoEmNenhumTamanho() {
        for (font in listOf(1f, 1.3f, 1.5f, 2f)) for (height in listOf(150, 200, 240, 330, 500)) for (count in listOf(1, 3, 12)) {
            if (height < 72 + (42 + 26) * font) continue
            val root = draw(themed(font = font), count, 250, height)
            root.texts().forEach {
                val where = "letra $font, altura $height, $count lembretes, \"${it.text}\""
                assertTrue("$where passou do fim: ${it.bottomIn(root)} de ${root.height}", it.bottomIn(root) <= root.height)
                assertTrue("$where cortado: ${it.layout.height} em ${it.height}", it.layout.height <= it.height)
            }
        }
    }

    /** Uma das datas mais compridas, na largura de 4 colunas. */
    @Test
    fun dataInteiraMesmoComLetraGrande() = listOf(1f, 1.3f, 1.5f).forEach { font ->
        val day = draw(themed(font = font), 0, 340, 240, LocalDate.parse("2027-02-22")).findViewById<TextView>(R.id.day)
        assertEquals("letra $font: ${day.text}", 0, day.layout.getEllipsisCount(0))
    }

    @Test
    fun coresIguaisAsDoApp() = mapOf(false to DayPalette, true to NightPalette).forEach { (dark, palette) ->
        val themed = themed(dark)
        mapOf(
            R.color.background to palette.enamel, R.color.ink to palette.ink, R.color.faded to palette.faded,
            R.color.late to palette.late, R.color.on_ink to palette.onInk,
        ).forEach { (id, color) -> assertEquals("${themed.resources.getResourceEntryName(id)}, escuro: $dark", color.toArgb(), themed.getColor(id)) }
    }

    /** O Android recusa pacotes de 1 MB, e aí o widget simplesmente não muda. */
    @Test
    fun cabeNoLimiteDoAndroid() {
        val lines = widgetLines(reminders(60), holidays, now)
        val views = RemoteViews(List(8) { SizeF(300f + it, 700f) }.associateWith { WidgetUpdater(context).draw(lines, categories, now.toLocalDate(), it.height) })
        val parcel = Parcel.obtain()
        try {
            views.writeToParcel(parcel, 0)
            assertTrue("${parcel.dataSize()} bytes", parcel.dataSize() < 500_000)
        } finally {
            parcel.recycle()
        }
    }

    @Test
    fun tocarNoImaMarcaComoFeito() = runBlocking {
        fillSamples()
        val repository = context.appEntry.reminders()
        suspend fun light() = repository.open.first().first { it.title == "Pagar a luz" }
        val before = light()
        lateinit var view: View
        instrumentation.runOnMainSync {
            val lines = widgetLines(listOf(before), emptyList(), LocalDateTime.now())
            view = WidgetUpdater(context).draw(lines, emptyMap(), now.toLocalDate(), 240f).apply(context, FrameLayout(context))
            assertTrue(view.findViewById<View>(R.id.magnet).performClick())
        }
        val limit = SystemClock.uptimeMillis() + 5_000
        while (light().dueAt == before.dueAt && SystemClock.uptimeMillis() < limit) SystemClock.sleep(50)
        assertFalse("Continuou na mesma vez", light().dueAt == before.dueAt)
    }

    /** Imagens para olhar: `adb pull` da pasta do app de teste. */
    @Test
    fun fotos() {
        val folder = File(context.getExternalFilesDir(null), "widget").apply { mkdirs() }
        listOf(false, true).forEach { dark ->
            listOf(Triple(6, 1f, 330), Triple(2, 1f, 240), Triple(6, 1.5f, 330), Triple(0, 1f, 200)).forEach { (count, font, height) ->
                val view = draw(themed(dark, font), count, 340, height)
                val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
                instrumentation.runOnMainSync { view.draw(Canvas(bitmap)) }
                File(folder, "${if (dark) "escuro" else "claro"}-$count-$font.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }
}
