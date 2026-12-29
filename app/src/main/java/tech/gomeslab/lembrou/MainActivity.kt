package tech.gomeslab.lembrou

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import dagger.hilt.android.AndroidEntryPoint
import tech.gomeslab.lembrou.core.navigation.AppNavHost
import tech.gomeslab.lembrou.core.ui.theme.LembrouTheme

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LembrouTheme { Surface(Modifier.fillMaxSize()) { AppNavHost() } }
        }
    }
}
