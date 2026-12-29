package ru.plasmadynamics.visits.mobile.ui

import android.graphics.Color
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import ru.plasmadynamics.visits.mobile.App

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Светлые значки статус-бара поверх тёмной шапки.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent {
            VisitsTheme {
                VisitsApp()
            }
        }
    }
}

/** Навигация — простой стек экранов без nav-библиотеки (минимальность намеренная). */
private sealed interface Screen {
    data object List : Screen
    data class Details(val visitId: String) : Screen
    data class Checklist(val visitId: String) : Screen
}

@Composable
fun VisitsApp() {
    val context = LocalContext.current
    val container = (context.applicationContext as App).container
    var loggedIn by remember { mutableStateOf(container.authStore.isLoggedIn) }

    // Не вошли — экран входа (регистрации нет: сотрудников создаёт админ).
    if (!loggedIn) {
        LoginScreen(onLoggedIn = { loggedIn = true })
        return
    }

    var screen by remember { mutableStateOf<Screen>(Screen.List) }

    BackHandler(enabled = screen != Screen.List) { screen = Screen.List }

    when (val s = screen) {
        Screen.List -> VisitsScreen(
            onOpenVisit = { screen = Screen.Details(it) },
            onLogout = { loggedIn = false },
        )
        is Screen.Details -> VisitDetailsScreen(
            visitId = s.visitId,
            onBack = { screen = Screen.List },
            onStartCheck = { screen = Screen.Checklist(s.visitId) },
        )
        is Screen.Checklist -> ChecklistScreen(
            visitId = s.visitId,
            onDone = { screen = Screen.List },
        )
    }
}
