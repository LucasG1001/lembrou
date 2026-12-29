package tech.gomeslab.lembrou.core.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import kotlinx.serialization.Serializable
import tech.gomeslab.lembrou.feature.alert.ui.CheckScreen
import tech.gomeslab.lembrou.feature.calendar.ui.CalendarScreen
import tech.gomeslab.lembrou.feature.reminder.ui.CategoriesScreen
import tech.gomeslab.lembrou.feature.reminder.ui.DoneScreen
import tech.gomeslab.lembrou.feature.reminder.ui.EditScreen
import tech.gomeslab.lembrou.feature.reminder.ui.ListScreen
import tech.gomeslab.lembrou.feature.settings.ui.SettingsScreen
import java.time.LocalDate

@Serializable data object ListRoute
@Serializable data class EditRoute(val id: Long = 0, val title: String = "", val date: String = "")
@Serializable data class CalendarRoute(val day: String = "")
@Serializable data object DoneRoute
@Serializable data object CategoriesRoute
@Serializable data object SettingsRoute
@Serializable data object CheckRoute

@Composable
fun AppNavHost() {
    val nav = rememberNavController()
    // Toque duplo em voltar não pode esvaziar a pilha.
    val back: () -> Unit = { if (nav.previousBackStackEntry != null) nav.popBackStack() }
    fun go(route: Any) = nav.navigate(route) { launchSingleTop = true }
    NavHost(nav, ListRoute, enterTransition = { fadeIn() }, exitTransition = { fadeOut() }) {
        composable<ListRoute> {
            ListScreen(
                onEdit = { go(EditRoute(id = it)) },
                onNew = { go(EditRoute(title = it)) },
                onCalendar = { go(CalendarRoute(it?.toString().orEmpty())) },
                onDone = { go(DoneRoute) },
                onSettings = { go(SettingsRoute) },
                onCheck = { go(CheckRoute) },
            )
        }
        composable<EditRoute> { EditScreen(back) }
        composable<CalendarRoute> { entry ->
            val day = entry.toRoute<CalendarRoute>().day.ifEmpty { null }?.let(LocalDate::parse)
            CalendarScreen(day, back, onEdit = { go(EditRoute(id = it)) }, onNew = { go(EditRoute(date = it.toString())) })
        }
        composable<DoneRoute> { DoneScreen(back) }
        composable<SettingsRoute> { SettingsScreen(back, onCheck = { go(CheckRoute) }, onCategories = { go(CategoriesRoute) }) }
        composable<CheckRoute> { CheckScreen(back) }
        composable<CategoriesRoute> { CategoriesScreen(back) }
    }
}
