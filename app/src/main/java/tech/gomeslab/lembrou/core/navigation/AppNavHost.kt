package tech.gomeslab.lembrou.core.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import kotlinx.serialization.Serializable
import tech.gomeslab.lembrou.feature.reminder.ui.CategoriesScreen
import tech.gomeslab.lembrou.feature.reminder.ui.DoneScreen
import tech.gomeslab.lembrou.feature.reminder.ui.EditScreen
import tech.gomeslab.lembrou.feature.reminder.ui.ListScreen

@Serializable data object ListRoute
@Serializable data class EditRoute(val id: Long = 0, val title: String = "")
@Serializable data object DoneRoute
@Serializable data object CategoriesRoute

@Composable
fun AppNavHost() {
    val nav = rememberNavController()
    // Toque duplo em voltar não pode esvaziar a pilha.
    val back: () -> Unit = { if (nav.previousBackStackEntry != null) nav.popBackStack() }
    NavHost(nav, ListRoute, enterTransition = { fadeIn() }, exitTransition = { fadeOut() }) {
        composable<ListRoute> {
            ListScreen(
                onEdit = { nav.navigate(EditRoute(id = it)) { launchSingleTop = true } },
                onNew = { nav.navigate(EditRoute(title = it)) { launchSingleTop = true } },
                onDone = { nav.navigate(DoneRoute) { launchSingleTop = true } },
                onCategories = { nav.navigate(CategoriesRoute) { launchSingleTop = true } },
            )
        }
        composable<EditRoute> { EditScreen(back) }
        composable<DoneRoute> { DoneScreen(back) }
        composable<CategoriesRoute> { CategoriesScreen(back) }
    }
}
