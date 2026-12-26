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
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.R
import com.pavanmani.hearth.meals.LunchDayScreen
import com.pavanmani.hearth.meals.MealsScreen
import com.pavanmani.hearth.meals.RecipeForm
import com.pavanmani.hearth.meals.RecipesScreen
import com.pavanmani.hearth.model.EntryType
import com.pavanmani.hearth.money.AccountForm
import com.pavanmani.hearth.money.AccountScreen
import com.pavanmani.hearth.money.AccountsScreen
import com.pavanmani.hearth.money.ActivityScreen
import com.pavanmani.hearth.money.BillsScreen
import com.pavanmani.hearth.money.CategoriesScreen
import com.pavanmani.hearth.money.EntryForm
import com.pavanmani.hearth.money.EntryStart
import com.pavanmani.hearth.money.HoldingForm
import com.pavanmani.hearth.money.HoldingScreen
import com.pavanmani.hearth.money.InvestScreen
import com.pavanmani.hearth.money.MoneyLinks
import com.pavanmani.hearth.money.MoneySection
import com.pavanmani.hearth.money.OverviewScreen
import com.pavanmani.hearth.money.RecurringForm
import com.pavanmani.hearth.notes.NoteForm
import com.pavanmani.hearth.notes.NotesScreen
import com.pavanmani.hearth.settings.SettingsScreen
import com.pavanmani.hearth.today.TodayScreen
import com.pavanmani.hearth.tracker.ActivityForm
import com.pavanmani.hearth.tracker.TrackerScreen
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.serialization.Serializable

// The app's addresses, like URLs on the web. A null id means "make a new one".
@Serializable private object TodayTab
@Serializable private object TodayHome
@Serializable private object Settings
@Serializable private object MealsTab
@Serializable private object MealsHome
@Serializable private data class LunchDay(val date: String)
@Serializable private object Recipes
@Serializable private data class EditRecipe(val id: String? = null)
@Serializable private object TrackerTab
@Serializable private object TrackerHome
@Serializable private data class EditActivity(val id: String? = null)
@Serializable private object MoneyTab
@Serializable private object MoneyHome
@Serializable private data class MoneyActivity(
    val month: String? = null, val accountId: String? = null, val categoryId: String? = null, val tag: String? = null,
)
@Serializable private object MoneyBills
@Serializable private object MoneyAccounts
@Serializable private object MoneyInvest
@Serializable private object MoneyCategories
@Serializable private data class EditEntry(
    val id: String? = null, val type: String = "EXPENSE", val accountId: String? = null, val toAccountId: String? = null, val holdingId: String? = null,
)
@Serializable private data class ShowAccount(val id: String)
@Serializable private data class EditAccount(val id: String? = null)
@Serializable private data class ShowHolding(val id: String)
@Serializable private data class EditHolding(val id: String? = null)
@Serializable private data class EditRecurring(
    val id: String? = null, val type: String = "EXPENSE", val toAccountId: String? = null, val holdingId: String? = null,
)
@Serializable private object NotesTab
@Serializable private object NotesHome
@Serializable private data class EditNote(val id: String? = null)

private class Tab(val route: Any, val home: Any, val label: String, @param:DrawableRes val icon: Int)

private val tabs = listOf(
    Tab(TodayTab, TodayHome, "Today", R.drawable.ic_sun),
    Tab(MealsTab, MealsHome, "Meals", R.drawable.ic_cooking_pot),
    Tab(TrackerTab, TrackerHome, "Tracker", R.drawable.ic_list_checks),
    Tab(MoneyTab, MoneyHome, "Money", R.drawable.ic_wallet),
    Tab(NotesTab, NotesHome, "Notes", R.drawable.ic_notebook_pen),
)

/** The frame around every screen: the error banner, the current screen, and the tabs at the bottom. */
@Composable
fun HearthUi(app: HearthApp) {
    val navController = rememberNavController()
    val ready by app.ready.collectAsStateWithLifecycle()
    val error by app.error.collectAsStateWithLifecycle()

    val snackbar = remember { SnackbarHostState() }
    ShowMessages(app, snackbar)
    LifecycleResumeEffect(Unit) {
        app.change { app.enterAutopay() }
        onPauseOrDispose { }
    }

    Scaffold(
        containerColor = Paper,
        bottomBar = { BottomTabs(navController) },
        snackbarHost = { SnackbarHost(snackbar) { Snackbar(it, containerColor = Ink, contentColor = Paper, actionColor = LeafSoft) } },
    ) { padding ->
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

/** Shows app.message at the bottom for a few seconds, with Undo when there is something to undo. */
@Composable
private fun ShowMessages(app: HearthApp, snackbar: SnackbarHostState) {
    val message by app.message.collectAsStateWithLifecycle()
    LaunchedEffect(message) {
        val current = message ?: return@LaunchedEffect
        val undo = current.undo
        val length = if (undo == null) SnackbarDuration.Short else SnackbarDuration.Long
        val result = snackbar.showSnackbar(current.text, actionLabel = if (undo == null) null else "Undo", duration = length)
        if (result == SnackbarResult.ActionPerformed && undo != null) app.change(undo)
        app.message.compareAndSet(current, null)
    }
}

@Composable
private fun Screens(app: HearthApp, navController: NavHostController) {
    // Only the screen in front may go back, so a quick double tap can't go back twice.
    fun goBack() {
        val current = navController.currentBackStackEntry ?: return
        if (current.lifecycle.currentState == Lifecycle.State.RESUMED) navController.popBackStack()
    }

    fun open(route: Any) = navController.navigate(route) { launchSingleTop = true }

    val openMoney by app.openMoney.collectAsStateWithLifecycle()
    LaunchedEffect(openMoney) {
        if (openMoney) navController.openTab(MoneyTab)
        app.openMoney.value = false
    }

    NavHost(navController, startDestination = TodayTab) {
        navigation<TodayTab>(startDestination = TodayHome) {
            composable<TodayHome> {
                TodayScreen(
                    app,
                    onSettings = { open(Settings) },
                    onLunch = { open(LunchDay(it.toString())) },
                    onEditActivity = { open(EditActivity(it)) },
                    onEditNote = { open(EditNote(it)) },
                    onAllHabits = { navController.openTab(TrackerTab) },
                    onAllNotes = { navController.openTab(NotesTab) },
                    onBill = { open(EditRecurring(it)) },
                    onAllBills = {
                        navController.openTab(MoneyTab)
                        open(MoneyBills)
                    },
                )
            }
            composable<Settings> { SettingsScreen(app, onBack = ::goBack) }
        }
        navigation<MealsTab>(startDestination = MealsHome) {
            composable<MealsHome> {
                MealsScreen(app, onOpenDay = { open(LunchDay(it.toString())) }, onRecipes = { open(Recipes) })
            }
            composable<LunchDay> {
                LunchDayScreen(app, LocalDate.parse(it.toRoute<LunchDay>().date), onBack = ::goBack)
            }
            composable<Recipes> { RecipesScreen(app, onEdit = { open(EditRecipe(it)) }, onBack = ::goBack) }
            composable<EditRecipe> { RecipeForm(app, it.toRoute<EditRecipe>().id, onDone = ::goBack) }
        }
        navigation<TrackerTab>(startDestination = TrackerHome) {
            composable<TrackerHome> {
                TrackerScreen(app, onEdit = { open(EditActivity(it)) })
            }
            composable<EditActivity> { ActivityForm(app, it.toRoute<EditActivity>().id, onDone = ::goBack) }
        }
        moneyScreens(app, navController, ::open, ::goBack)
        navigation<NotesTab>(startDestination = NotesHome) {
            composable<NotesHome> {
                NotesScreen(app, onEdit = { open(EditNote(it)) })
            }
            composable<EditNote> { NoteForm(app, it.toRoute<EditNote>().id, onDone = ::goBack) }
        }
    }
}

private fun NavGraphBuilder.moneyScreens(app: HearthApp, navController: NavHostController, open: (Any) -> Unit, goBack: () -> Unit) {
    val links = MoneyLinks(
        section = { section ->
            // Going back from any section leads to the overview.
            navController.popBackStack(MoneyHome, inclusive = false)
            when (section) {
                MoneySection.OVERVIEW -> {}
                MoneySection.ACTIVITY -> open(MoneyActivity())
                MoneySection.BILLS -> open(MoneyBills)
                MoneySection.ACCOUNTS -> open(MoneyAccounts)
                MoneySection.INVEST -> open(MoneyInvest)
            }
        },
        activity = { month, accountId, categoryId, tag -> open(MoneyActivity(month, accountId, categoryId, tag)) },
        entry = { open(EditEntry(it)) },
        newEntry = { type, accountId, toAccountId, holdingId -> open(EditEntry(null, type.name, accountId, toAccountId, holdingId)) },
        account = { open(ShowAccount(it)) },
        editAccount = { open(EditAccount(it)) },
        holding = { open(ShowHolding(it)) },
        editHolding = { open(EditHolding(it)) },
        recurring = { open(EditRecurring(it)) },
        newRecurring = { type, toAccountId, holdingId -> open(EditRecurring(null, type.name, toAccountId, holdingId)) },
        categories = { open(MoneyCategories) },
    )
    navigation<MoneyTab>(startDestination = MoneyHome) {
        composable<MoneyHome> { OverviewScreen(app, links) }
        composable<MoneyActivity> {
            val start = it.toRoute<MoneyActivity>()
            ActivityScreen(app, links, start.month?.let(YearMonth::parse), start.accountId, start.categoryId, start.tag)
        }
        composable<MoneyBills> { BillsScreen(app, links) }
        composable<MoneyAccounts> { AccountsScreen(app, links) }
        composable<MoneyInvest> { InvestScreen(app, links) }
        composable<MoneyCategories> { CategoriesScreen(app, onBack = goBack) }
        composable<EditEntry> {
            val start = it.toRoute<EditEntry>()
            EntryForm(app, start.id, EntryStart(EntryType.valueOf(start.type), start.accountId, start.toAccountId, start.holdingId), onDone = goBack)
        }
        composable<ShowAccount> { AccountScreen(app, it.toRoute<ShowAccount>().id, links, onBack = goBack) }
        composable<EditAccount> {
            AccountForm(app, it.toRoute<EditAccount>().id, onDone = goBack, onDeleted = { links.section(MoneySection.ACCOUNTS) })
        }
        composable<ShowHolding> { HoldingScreen(app, it.toRoute<ShowHolding>().id, links, onBack = goBack) }
        composable<EditHolding> {
            HoldingForm(app, it.toRoute<EditHolding>().id, onDone = goBack, onDeleted = { links.section(MoneySection.INVEST) })
        }
        composable<EditRecurring> {
            val start = it.toRoute<EditRecurring>()
            val item = EntryStart(EntryType.valueOf(start.type), toAccountId = start.toAccountId, holdingId = start.holdingId)
            RecurringForm(app, start.id, item, onEntry = links.entry, onDone = goBack)
        }
    }
}

/** Shows a tab. Going back from any tab leads to Today. */
private fun NavHostController.openTab(tab: Any) = navigate(tab) {
    popUpTo(graph.findStartDestination().id)
    launchSingleTop = true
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
                    // Tapping the tab you are in returns to its first screen.
                    val wentHome = selected && navController.popBackStack(tab.home, inclusive = false)
                    if (!wentHome) navController.openTab(tab.route)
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
