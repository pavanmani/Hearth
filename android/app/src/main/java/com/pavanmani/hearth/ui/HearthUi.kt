package com.pavanmani.hearth.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.R
import com.pavanmani.hearth.notes.NoteForm
import com.pavanmani.hearth.notes.NotesScreen
import com.pavanmani.hearth.tracker.ActivityForm
import com.pavanmani.hearth.tracker.TrackerScreen
import kotlinx.serialization.Serializable

// The app's addresses, like URLs on the web. A null id means "make a new one".
@Serializable private object TrackerTab
@Serializable private object TrackerHome
@Serializable private data class EditActivity(val id: String? = null)
@Serializable private object NotesTab
@Serializable private object NotesHome
@Serializable private data class EditNote(val id: String? = null)

private class Tab(val route: Any, val label: String, @param:DrawableRes val icon: Int)

private val tabs = listOf(
    Tab(TrackerTab, "Tracker", R.drawable.ic_list_checks),
    Tab(NotesTab, "Notes", R.drawable.ic_notebook_pen),
)

/** The frame around every screen: the error banner, the current screen, and the tabs at the bottom. */
@Composable
fun HearthUi(app: HearthApp) {
    val navController = rememberNavController()
    val ready by app.ready.collectAsStateWithLifecycle()
    val error by app.error.collectAsStateWithLifecycle()

    Scaffold(containerColor = Paper, bottomBar = { BottomTabs(navController) }) { padding ->
        Column(Modifier.padding(padding).consumeWindowInsets(padding).imePadding()) {
            error?.let { ErrorBanner(it, onDismiss = { app.error.value = null }) }
            if (ready) {
                Screens(app, navController)
            } else if (error == null) {
                Text("Loading…", Modifier.padding(24.dp), color = Muted)
            }
        }
    }
}

@Composable
private fun Screens(app: HearthApp, navController: NavHostController) {
    // Only the screen in front may go back, so a quick double tap can't go back twice.
    fun goBack() {
        val current = navController.currentBackStackEntry ?: return
        if (current.lifecycle.currentState == Lifecycle.State.RESUMED) navController.popBackStack()
    }

    NavHost(navController, startDestination = TrackerTab) {
        navigation<TrackerTab>(startDestination = TrackerHome) {
            composable<TrackerHome> {
                TrackerScreen(app, onEdit = { navController.navigate(EditActivity(it)) { launchSingleTop = true } })
            }
            composable<EditActivity> { ActivityForm(app, it.toRoute<EditActivity>().id, onDone = ::goBack) }
        }
        navigation<NotesTab>(startDestination = NotesHome) {
            composable<NotesHome> {
                NotesScreen(app, onEdit = { navController.navigate(EditNote(it)) { launchSingleTop = true } })
            }
            composable<EditNote> { NoteForm(app, it.toRoute<EditNote>().id, onDone = ::goBack) }
        }
    }
}

@Composable
private fun BottomTabs(navController: NavHostController) {
    val current by navController.currentBackStackEntryAsState()
    NavigationBar(containerColor = Surface) {
        for (tab in tabs) {
            val selected = current?.destination?.hierarchy?.any { it.hasRoute(tab.route::class) } == true
            NavigationBarItem(
                selected = selected,
                onClick = {
                    if (selected) {
                        // Tapping the open tab returns to its first screen.
                        navController.popBackStack(if (tab.route == NotesTab) NotesHome else TrackerHome, inclusive = false)
                    } else {
                        // Each tab remembers where you were.
                        navController.navigate(tab.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                },
                icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                label = { Text(tab.label) },
            )
        }
    }
}

@Composable
private fun ErrorBanner(message: String, onDismiss: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(ChiliSoft).padding(start = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(message, Modifier.weight(1f), color = Chili)
        IconButton(onClick = onDismiss) {
            Icon(painterResource(R.drawable.ic_x), contentDescription = "Dismiss", tint = Chili)
        }
    }
}
