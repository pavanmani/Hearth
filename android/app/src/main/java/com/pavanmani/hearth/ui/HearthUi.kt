package com.pavanmani.hearth.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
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
import com.pavanmani.hearth.Place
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
import com.pavanmani.hearth.money.GoalForm
import com.pavanmani.hearth.money.GoalScreen
import com.pavanmani.hearth.money.GoalsScreen
import com.pavanmani.hearth.money.HoldingForm
import com.pavanmani.hearth.money.HoldingScreen
import com.pavanmani.hearth.money.InvestScreen
import com.pavanmani.hearth.money.MoneyLinks
import com.pavanmani.hearth.money.MoneySection
import com.pavanmani.hearth.money.OverviewScreen
import com.pavanmani.hearth.money.RecurringForm
import com.pavanmani.hearth.money.SubscriptionsScreen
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
@Serializable private object MoneySubscriptions
@Serializable private object MoneyGoals
@Serializable private data class ShowGoal(val id: String)
@Serializable private data class EditGoal(val id: String? = null)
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
    val subscription: Boolean = false,
)
@Serializable private object NotesTab
@Serializable private object NotesHome
@Serializable private data class EditNote(val id: String? = null)

private val menu = listOf(
    MenuItem(TodayTab, TodayHome, "Today", R.drawable.ic_sun, TodayStyle),
    MenuItem(MealsTab, MealsHome, "Meals", R.drawable.ic_cooking_pot, MealsStyle),
    MenuItem(MoneyTab, MoneyHome, "Money", R.drawable.ic_wallet, MoneyStyle),
    MenuItem(TrackerTab, TrackerHome, "Tracker", R.drawable.ic_list_checks, TrackerStyle),
    MenuItem(NotesTab, NotesHome, "Notes", R.drawable.ic_notebook_pen, NotesStyle),
)

/** Screens with their own buttons at the bottom, so the menu steps aside. */
private val forms = listOf(
    EditRecipe::class, EditActivity::class, EditEntry::class, EditAccount::class, EditHolding::class, EditRecurring::class, EditGoal::class,
    EditNote::class,
)

/** The frame around every screen: the current screen, the floating menu, and messages. */
@Composable
fun HearthUi(app: HearthApp) {
    val navController = rememberNavController()
    val ready by app.ready.collectAsStateWithLifecycle()
    val error by app.error.collectAsStateWithLifecycle()
    val current by navController.currentBackStackEntryAsState()

    val snackbar = remember { SnackbarHostState() }
    ShowMessages(app, snackbar)
    LifecycleResumeEffect(Unit) {
        app.change { app.enterAutopay() }
        onPauseOrDispose { }
    }

    // A Box stacks its children, so the menu and messages lie on top of the screen.
    Box(Modifier.fillMaxSize().background(Paper)) {
        if (ready) Screens(app, navController)
        else if (error == null) Text("Loading…", Modifier.statusBarsPadding().padding(24.dp), color = Muted)

        val inForm = forms.any { current?.destination?.hasRoute(it) == true }
        AnimatedVisibility(
            visible = ready && !inForm,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(tween(FADE)) + slideInVertically { it / 2 },
            exit = fadeOut(tween(FADE)) + slideOutVertically { it / 2 },
        ) {
            FloatingMenu(
                menu,
                isSelected = { item -> current?.destination?.hierarchy?.any { it.hasRoute(item.route::class) } == true },
                onSelect = { item ->
                    // Tapping the page you are in returns to its first screen.
                    val inside = current?.destination?.hierarchy?.any { it.hasRoute(item.route::class) } == true
                    val wentHome = inside && navController.popBackStack(item.home, inclusive = false)
                    if (!wentHome) navController.openTab(item.route)
                },
            )
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).imePadding().navigationBarsPadding().padding(start = 8.dp, end = 8.dp, bottom = 84.dp)) {
            Snackbar(it, shape = CircleShape, containerColor = MessageColor, contentColor = Color.White, actionColor = LeafBright)
        }
        error?.let { ErrorBanner(it, onDismiss = { app.error.value = null }) }
    }
}

/** Animation lengths, in thousandths of a second. */
private const val FADE = 180
private const val SWIPE = 400

private val MessageColor = Color(0xFF17352B)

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

    // A tapped notification or widget opens its page's tab first, so going back leads somewhere sensible.
    val place by app.place.collectAsStateWithLifecycle()
    LaunchedEffect(place) {
        when (val to = place ?: return@LaunchedEffect) {
            Place.Today -> navController.popBackStack(TodayHome, inclusive = false)
            Place.Money -> navController.openTab(MoneyTab)
            Place.NewSpend -> { navController.openTab(MoneyTab); open(EditEntry()) }
            Place.Bills -> { navController.openTab(MoneyTab); open(MoneyBills) }
            is Place.Reminder -> { navController.openTab(NotesTab); open(EditNote(to.id)) }
        }
        app.place.value = null
    }

    NavHost(
        navController, startDestination = TodayTab,
        // Opening a page: it fades in on top of the old one, which stays still underneath.
        enterTransition = { fadeIn(tween(FADE)) },
        exitTransition = { ExitTransition.KeepUntilTransitionsFinished },
        // Going back with a button: the page fades away and the one below is already there.
        popEnterTransition = { EnterTransition.None },
        popExitTransition = { fadeOut(tween(FADE)) },
        // Swiping back: the page shrinks a little as your finger moves, and fades only near the end.
        predictivePopEnterTransition = { EnterTransition.None },
        predictivePopExitTransition = {
            scaleOut(tween(SWIPE, easing = LinearOutSlowInEasing), targetScale = 0.88f) + fadeOut(tween(FADE, delayMillis = SWIPE - FADE))
        },
    ) {
        navigation<TodayTab>(startDestination = TodayHome) {
            page<TodayHome>(TodayStyle) {
                TodayScreen(
                    app,
                    onSettings = { open(Settings) },
                    onLunch = { open(LunchDay(it.toString())) },
                    onEditActivity = { open(EditActivity(it)) },
                    onEditNote = { open(EditNote(it)) },
                    onAllHabits = { navController.openTab(TrackerTab) },
                    onAllNotes = { navController.openTab(NotesTab) },
                    onBill = { open(EditRecurring(it)) },
                    onMoney = { navController.openTab(MoneyTab) },
                )
            }
            page<Settings>(TodayStyle) { SettingsScreen(app, onBack = ::goBack) }
        }
        navigation<MealsTab>(startDestination = MealsHome) {
            page<MealsHome>(MealsStyle) {
                MealsScreen(app, onOpenDay = { open(LunchDay(it.toString())) }, onRecipes = { open(Recipes) })
            }
            page<LunchDay>(MealsStyle) {
                LunchDayScreen(app, LocalDate.parse(it.toRoute<LunchDay>().date), onBack = ::goBack)
            }
            page<Recipes>(MealsStyle) { RecipesScreen(app, onEdit = { open(EditRecipe(it)) }, onBack = ::goBack) }
            page<EditRecipe>(MealsStyle) { RecipeForm(app, it.toRoute<EditRecipe>().id, onDone = ::goBack) }
        }
        navigation<TrackerTab>(startDestination = TrackerHome) {
            page<TrackerHome>(TrackerStyle) {
                TrackerScreen(app, onEdit = { open(EditActivity(it)) })
            }
            page<EditActivity>(TrackerStyle) { ActivityForm(app, it.toRoute<EditActivity>().id, onDone = ::goBack) }
        }
        moneyScreens(app, navController, ::open, ::goBack)
        navigation<NotesTab>(startDestination = NotesHome) {
            page<NotesHome>(NotesStyle) {
                NotesScreen(app, onEdit = { open(EditNote(it)) })
            }
            page<EditNote>(NotesStyle) { NoteForm(app, it.toRoute<EditNote>().id, onDone = ::goBack) }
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
                MoneySection.SUBSCRIPTIONS -> open(MoneySubscriptions)
                MoneySection.GOALS -> open(MoneyGoals)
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
        newSubscription = { open(EditRecurring(subscription = true)) },
        goal = { open(ShowGoal(it)) },
        editGoal = { open(EditGoal(it)) },
        categories = { open(MoneyCategories) },
    )
    navigation<MoneyTab>(startDestination = MoneyHome) {
        page<MoneyHome>(MoneyStyle) { OverviewScreen(app, links) }
        page<MoneyActivity>(MoneyStyle) {
            val start = it.toRoute<MoneyActivity>()
            ActivityScreen(app, links, start.month?.let(YearMonth::parse), start.accountId, start.categoryId, start.tag)
        }
        page<MoneyBills>(MoneyStyle) { BillsScreen(app, links) }
        page<MoneySubscriptions>(MoneyStyle) { SubscriptionsScreen(app, links) }
        page<MoneyGoals>(MoneyStyle) { GoalsScreen(app, links) }
        page<ShowGoal>(MoneyStyle) { GoalScreen(app, it.toRoute<ShowGoal>().id, links, onBack = goBack) }
        page<EditGoal>(MoneyStyle) {
            GoalForm(app, it.toRoute<EditGoal>().id, onDone = goBack, onDeleted = { links.section(MoneySection.GOALS) })
        }
        page<MoneyAccounts>(MoneyStyle) { AccountsScreen(app, links) }
        page<MoneyInvest>(MoneyStyle) { InvestScreen(app, links) }
        page<MoneyCategories>(MoneyStyle) { CategoriesScreen(app, onBack = goBack) }
        page<EditEntry>(MoneyStyle) {
            val start = it.toRoute<EditEntry>()
            EntryForm(app, start.id, EntryStart(EntryType.valueOf(start.type), start.accountId, start.toAccountId, start.holdingId), onDone = goBack)
        }
        page<ShowAccount>(MoneyStyle) { AccountScreen(app, it.toRoute<ShowAccount>().id, links, onBack = goBack) }
        page<EditAccount>(MoneyStyle) {
            AccountForm(app, it.toRoute<EditAccount>().id, onDone = goBack, onDeleted = { links.section(MoneySection.ACCOUNTS) })
        }
        page<ShowHolding>(MoneyStyle) { HoldingScreen(app, it.toRoute<ShowHolding>().id, links, onBack = goBack) }
        page<EditHolding>(MoneyStyle) {
            HoldingForm(app, it.toRoute<EditHolding>().id, onDone = goBack, onDeleted = { links.section(MoneySection.INVEST) })
        }
        page<EditRecurring>(MoneyStyle) {
            val start = it.toRoute<EditRecurring>()
            val item = EntryStart(EntryType.valueOf(start.type), toAccountId = start.toAccountId, holdingId = start.holdingId)
            RecurringForm(app, start.id, item, onEntry = links.entry, onDone = goBack, subscription = start.subscription)
        }
    }
}

/** Shows a tab. Going back from any tab leads to Today. */
private fun NavHostController.openTab(tab: Any) = navigate(tab) {
    popUpTo(graph.findStartDestination().id)
    launchSingleTop = true
}

/** Adds a screen that is drawn in its section's colours. Its corners turn round while it leaves, like a card. */
private inline fun <reified T : Any> NavGraphBuilder.page(style: PageStyle, noinline content: @Composable (NavBackStackEntry) -> Unit) {
    composable<T> { entry ->
        val corner by transition.animateDp({ tween(FADE) }, label = "corner") { if (it == EnterExitState.PostExit) 32.dp else 0.dp }
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    clip = corner > 0.dp
                    shape = RoundedCornerShape(corner)
                }
                .background(Paper),
        ) {
            CompositionLocalProvider(LocalPage provides style) { content(entry) }
        }
    }
}

@Composable
private fun ErrorBanner(message: String, onDismiss: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(ChiliSoft).statusBarsPadding().padding(start = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(message, Modifier.weight(1f), color = Chili)
        IconButton(onClick = onDismiss) {
            Icon(painterResource(R.drawable.ic_x), contentDescription = "Dismiss", tint = Chili)
        }
    }
}
