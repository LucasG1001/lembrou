package tech.gomeslab.lembrou.feature.widget

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import tech.gomeslab.lembrou.MainActivity
import tech.gomeslab.lembrou.core.di.appEntry
import tech.gomeslab.lembrou.core.ui.theme.LembrouTheme
import tech.gomeslab.lembrou.feature.reminder.domain.DayTimes
import tech.gomeslab.lembrou.feature.reminder.domain.Draft
import tech.gomeslab.lembrou.feature.reminder.domain.text
import tech.gomeslab.lembrou.feature.reminder.ui.Composer
import java.time.LocalDateTime

/** O "+" do widget: só a barra de criar, com o teclado aberto, por cima da tela inicial. */
class QuickAddActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // O fundo escurecido pede hora e bateria em branco, também no tema claro.
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        val entry = appEntry
        setContent {
            LembrouTheme {
                val times by remember { entry.settings().settings.map { it.times } }.collectAsStateWithLifecycle(DayTimes())
                val now by entry.clock().minutes.collectAsStateWithLifecycle(entry.clock().now())
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .45f)).pointerInput(Unit) { detectTapGestures { finish() } }, Alignment.BottomCenter) {
                    // Toque num vão da barra não é toque fora dela.
                    Box(Modifier.pointerInput(Unit) { detectTapGestures { } }) {
                        Composer(now, times, ::save, { startActivity(MainActivity.new(this@QuickAddActivity, it)); finish() }, focused = true)
                    }
                }
            }
        }
    }

    private fun save(title: String, at: LocalDateTime) {
        val entry = appEntry
        entry.scope().launch { entry.reminders().save(Draft(title, date = at.toLocalDate(), time = at.toLocalTime())) }
        Toast.makeText(this, "Salvo para ${at.text(entry.clock().now().toLocalDate())}.", Toast.LENGTH_SHORT).show()
        finish()
    }
}
