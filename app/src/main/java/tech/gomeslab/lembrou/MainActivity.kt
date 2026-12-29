package tech.gomeslab.lembrou

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import tech.gomeslab.lembrou.core.di.appEntry
import tech.gomeslab.lembrou.core.navigation.AppNavHost
import tech.gomeslab.lembrou.core.navigation.CalendarRoute
import tech.gomeslab.lembrou.core.navigation.EditRoute
import tech.gomeslab.lembrou.core.ui.theme.LembrouTheme
import java.time.LocalDate

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    /** Tela pedida de fora, pelo widget ou pela criação rápida. */
    private val wanted = MutableStateFlow<Any?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Refeita pelo Android, a tela já está onde devia; vinda dos Recentes, o pedido antigo não vale mais.
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) wanted.value = intent.route()
        setContent {
            val route by wanted.collectAsStateWithLifecycle()
            LembrouTheme { Surface(Modifier.fillMaxSize()) { AppNavHost(route) { wanted.value = null } } }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        wanted.value = intent.route()
    }

    /** Abrir o app também conserta: se o celular tiver derrubado os alarmes, uma rodada arma tudo de novo. */
    override fun onStart() {
        super.onStart()
        val entry = appEntry
        entry.scope().launch { entry.alerts().sync() }
    }

    private fun Intent.route(): Any? {
        val path = data?.schemeSpecificPart?.split("/") ?: return null
        val detail = path.getOrNull(1).orEmpty()
        return when (path.first()) {
            EDIT -> detail.toLongOrNull()?.let { EditRoute(id = it) }
            CALENDAR -> CalendarRoute(detail.takeIf { runCatching { LocalDate.parse(it) }.isSuccess }.orEmpty())
            NEW -> EditRoute(title = getStringExtra(TITLE).orEmpty())
            else -> null
        }
    }

    companion object {
        private const val EDIT = "edit"
        private const val CALENDAR = "calendar"
        private const val NEW = "new"
        private const val TITLE = "title"

        /**
         * Como tocar no ícone do app: volta para onde a pessoa estava. Montado à mão porque
         * `getLaunchIntentForPackage` não acha a tela enquanto o celular não é desbloqueado pela primeira vez.
         */
        fun home(context: Context): Intent = Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)

        fun edit(context: Context, id: Long): Intent = open(context, "$EDIT/$id")
        fun calendar(context: Context, day: LocalDate? = null): Intent = open(context, "$CALENDAR/${day ?: ""}")
        fun new(context: Context, title: String): Intent = open(context, NEW).putExtra(TITLE, title)

        private fun open(context: Context, path: String) =
            Intent(context, MainActivity::class.java).setData("lembrou:$path".toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
