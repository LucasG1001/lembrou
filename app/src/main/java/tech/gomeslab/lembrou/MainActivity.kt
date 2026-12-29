package tech.gomeslab.lembrou

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import tech.gomeslab.lembrou.core.navigation.AppNavHost
import tech.gomeslab.lembrou.core.ui.theme.LembrouTheme
import tech.gomeslab.lembrou.feature.alert.alertEntry

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LembrouTheme { Surface(Modifier.fillMaxSize()) { AppNavHost() } }
        }
    }

    /** Abrir o app também conserta: se o celular tiver derrubado os alarmes, uma rodada arma tudo de novo. */
    override fun onStart() {
        super.onStart()
        val entry = alertEntry
        entry.scope().launch { entry.alerts().sync() }
    }
}
