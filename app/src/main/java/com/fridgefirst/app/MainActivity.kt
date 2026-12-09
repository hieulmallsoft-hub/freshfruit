package com.fridgefirst.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.fridgefirst.app.data.AppState
import com.fridgefirst.app.data.FreshStatus
import com.fridgefirst.app.i18n.LocalLang
import com.fridgefirst.app.i18n.tr
import com.fridgefirst.app.notify.ExpiryScheduler
import com.fridgefirst.app.ui.components.FFBottomBar
import com.fridgefirst.app.ui.components.CelebrationOverlay
import com.fridgefirst.app.ui.components.CuteSnackbar
import com.fridgefirst.app.ui.components.LocalCelebrate
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import com.fridgefirst.app.ui.components.LocalNavScope
import com.fridgefirst.app.ui.components.AiActions
import com.fridgefirst.app.ui.components.CuteBackdrop
import com.fridgefirst.app.ui.components.AiFridgeAssistant
import com.fridgefirst.app.ui.components.LocalSharedScope
import com.fridgefirst.app.ui.components.LocalSharedTag
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import com.fridgefirst.app.ui.components.Tab
import com.fridgefirst.app.ui.screens.*
import com.fridgefirst.app.ui.theme.FridgeFirstTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    companion object { const val EXTRA_OPEN = "open" }

    private val openRequest = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        openRequest.value = intent?.getStringExtra(EXTRA_OPEN)
        setContent {
            val vm: FridgeViewModel = viewModel()
            val state by vm.state.collectAsStateWithLifecycle()
            CompositionLocalProvider(LocalLang provides state.settings.language) {
                FridgeFirstTheme(state.settings.theme) {
                    CelebrationOverlay { FridgeApp(vm, state, openRequest) }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openRequest.value = intent.getStringExtra(EXTRA_OPEN)
    }
}

private object R_ {
    const val SPLASH = "splash"
    const val ONBOARD = "onboarding"
    const val AUTH = "auth"
    const val HOME = "home"
    const val FRIDGE = "fridge?list={list}&status={status}"
    const val ADD = "add?id={id}"
    const val DETAIL = "detail/{id}"
    const val SHOP = "shopping"
    const val NOTIF = "notifications"
    const val PROFILE = "profile"
    const val RECEIPT = "receipt"
    const val STATS = "stats"
    const val RECIPES = "recipes?food={food}"
    const val RECIPE = "recipe/{id}"
    fun recipes(foodId: String? = null) = if (foodId == null) "recipes" else "recipes?food=$foodId"
    fun recipe(id: String) = "recipe/$id"
    fun fridge(list: Boolean = false, status: StatFilter = StatFilter.ALL) = "fridge?list=$list&status=${status.name}"
    fun add(id: String? = null) = if (id == null) "add" else "add?id=$id"
    fun detail(id: String) = "detail/$id"
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun FridgeApp(vm: FridgeViewModel, state: AppState, openRequest: MutableState<String?>) {
    val nav = rememberNavController()
    val ctx = LocalContext.current
    val lang = state.settings.language
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    fun toast(msg: String) = scope.launch { snack.currentSnackbarData?.dismiss(); snack.showSnackbar(tr(lang, msg)) }
    // Confetti for the moments worth celebrating: food saved from waste, groceries in, meals cooked.
    val celebrate = LocalCelebrate.current
    val cloudState by vm.cloud.state.collectAsStateWithLifecycle()
    val cloudActions = remember(vm, lang) {
        fun err(e: String?) { if (e != null) scope.launch { snack.currentSnackbarData?.dismiss(); snack.showSnackbar(tr(lang, e)) } }
        com.fridgefirst.app.ui.screens.CloudActions(
            signIn = { nav.navigate(R_.AUTH) { launchSingleTop = true } },
            signOut = { scope.launch { vm.cloud.signOut(); vm.setAuthSkipped(false); toast("Signed out") } },
            deleteAccount = { scope.launch { vm.cloud.deleteAccount()?.let(::err) ?: run { vm.setAuthSkipped(false); toast("Account deleted") } } },
            createInvite = { done -> scope.launch { val (code, e) = vm.cloud.createInvite(); err(e); done(code) } },
            shareInvite = { code -> share(ctx, tr(lang, "Join our family fridge on FridgeFirst with this code: %s").format(code), "FridgeFirst") },
            join = { code, bring, done -> scope.launch {
                val e = vm.cloud.joinHousehold(code, bring)
                err(e); if (e == null) { toast("You joined the family fridge"); celebrate() }
                done(e == null)
            } },
            leave = { scope.launch { vm.cloud.leaveHousehold()?.let(::err) ?: toast("You left the family") } },
        )
    }

    val authActions = remember(vm, lang) {
        com.fridgefirst.app.ui.screens.AuthActions(
            google = { scope.launch {
                vm.cloud.signIn(ctx as android.app.Activity)?.let { e -> snack.currentSnackbarData?.dismiss(); snack.showSnackbar(tr(lang, e)) }
            } },
            signIn = { email, pw, done -> scope.launch { done(vm.cloud.signInEmail(email, pw)) } },
            signUp = { name, email, pw, done -> scope.launch { done(vm.cloud.signUpEmail(name, email, pw)) } },
            resetPassword = { email, done -> scope.launch { done(vm.cloud.resetPassword(email)) } },
        )
    }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val tabRoute = when {
        route == null -> null
        route.startsWith("fridge") -> Tab.FRIDGE.route
        else -> route
    }
    val showBottom = tabRoute in listOf(Tab.HOME.route, Tab.FRIDGE.route, Tab.SHOPPING.route, Tab.PROFILE.route, R_.NOTIF)
    val alertCount = state.foods.count { it.status(state.settings.remindDays) != FreshStatus.FRESH }

    // Deep link from a system notification.
    LaunchedEffect(openRequest.value, state.loaded, route) {
        if (openRequest.value == "notifications" && state.loaded && route != null && route != R_.SPLASH && route != R_.ONBOARD && route != R_.AUTH) {
            nav.navigate(R_.NOTIF) { launchSingleTop = true }
            openRequest.value = null
        }
    }

    fun goTab(t: Tab) {
        val target = if (t == Tab.FRIDGE) R_.fridge() else t.route
        nav.navigate(target) {
            popUpTo(R_.HOME) { saveState = t != Tab.FRIDGE }
            launchSingleTop = true
            restoreState = t != Tab.FRIDGE
        }
    }

    Box(Modifier.fillMaxSize()) {
    CuteBackdrop()
    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        snackbarHost = { SnackbarHost(snack) { CuteSnackbar(it) } },
        bottomBar = {
            if (showBottom) FFBottomBar(tabRoute, state.shopping.count { !it.bought }, ::goTab) { nav.navigate(R_.add()) }
        },
        contentWindowInsets = WindowInsets(0),
    ) { pad ->
        SharedTransitionLayout { CompositionLocalProvider(LocalSharedScope provides this) {
        NavHost(
            nav, startDestination = R_.SPLASH,
            // Bottom tabs slide toward the tab you picked; other screens fade in while growing slightly,
            // and going back reverses it.
            enterTransition = {
                tabShift(initialState, targetState)?.let { d ->
                    slideInHorizontally(spring(dampingRatio = 0.86f, stiffness = 420f)) { it / 3 * d } + fadeIn(tween(240))
                } ?: (fadeIn(tween(260)) + scaleIn(tween(320, easing = FastOutSlowInEasing), initialScale = 0.94f))
            },
            exitTransition = {
                tabShift(initialState, targetState)?.let { d ->
                    slideOutHorizontally(spring(dampingRatio = 0.86f, stiffness = 420f)) { -it / 3 * d } + fadeOut(tween(200))
                } ?: fadeOut(tween(180))
            },
            popEnterTransition = {
                tabShift(initialState, targetState)?.let { d ->
                    slideInHorizontally(spring(dampingRatio = 0.86f, stiffness = 420f)) { it / 3 * d } + fadeIn(tween(240))
                } ?: (fadeIn(tween(260)) + scaleIn(tween(320, easing = FastOutSlowInEasing), initialScale = 1.04f))
            },
            popExitTransition = {
                tabShift(initialState, targetState)?.let { d ->
                    slideOutHorizontally(spring(dampingRatio = 0.86f, stiffness = 420f)) { -it / 3 * d } + fadeOut(tween(200))
                } ?: (fadeOut(tween(180)) + scaleOut(tween(220), targetScale = 0.94f))
            },
            modifier = Modifier.padding(pad).then(
                if (route == R_.SPLASH || route == R_.ONBOARD || route == R_.AUTH || route == R_.DETAIL || route == R_.ADD || route == R_.RECEIPT) Modifier
                else Modifier.statusBarsPadding()
            ),
        ) {
            // Every destination publishes its animation scope + shared-picture tag for Modifier.sharedFood.
            fun screen(
                route: String,
                arguments: List<NamedNavArgument> = emptyList(),
                content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit,
            ) = composable(route, arguments) { e ->
                val tag = remember(e) {
                    baseRoute(if (route == R_.DETAIL) nav.previousBackStackEntry?.destination?.route else route)
                }
                CompositionLocalProvider(LocalNavScope provides this, LocalSharedTag provides tag) { content(e) }
            }
            screen(R_.SPLASH) {
                SplashScreen(ready = state.loaded) {
                    val next = when {
                        !state.settings.onboarded -> R_.ONBOARD
                        vm.wantsSignIn() -> R_.AUTH
                        else -> R_.HOME
                    }
                    nav.navigate(next) { popUpTo(R_.SPLASH) { inclusive = true } }
                }
            }
            screen(R_.ONBOARD) {
                OnboardingScreen {
                    // Re-watching the intro from Profile: just go back there.
                    if (state.settings.onboarded) { nav.popBackStack(); return@OnboardingScreen }
                    // First run: offer an account next (when the cloud is set up), otherwise straight in.
                    if (vm.wantsSignIn()) {
                        nav.navigate(R_.AUTH) { popUpTo(R_.ONBOARD) { inclusive = true } }
                    } else {
                        vm.completeOnboarding()
                        nav.navigate(R_.HOME) { popUpTo(R_.ONBOARD) { inclusive = true } }
                    }
                }
            }
            screen(R_.AUTH) {
                // At launch it leads on to Home; opened from Profile it just goes back there.
                val atLaunch = remember { nav.previousBackStackEntry == null }
                var left by remember { mutableStateOf(false) }
                fun leave(skipped: Boolean) {
                    if (left) return
                    left = true
                    vm.setAuthSkipped(skipped)
                    if (atLaunch) nav.navigate(R_.HOME) { popUpTo(R_.AUTH) { inclusive = true } } else nav.popBackStack()
                }
                LaunchedEffect(cloudState.user) {
                    cloudState.user?.let { u -> toast(tr(lang, "Signed in as %s").format(u.name)); leave(skipped = false) }
                }
                AuthScreen(
                    busy = cloudState.busy, actions = authActions,
                    skipLabel = tr(lang, if (atLaunch) "Continue without an account" else "Not now"),
                    onSkip = { leave(skipped = true) },
                )
            }
            screen(R_.HOME) {
                LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT >= 33 && state.settings.notificationsEnabled) {
                        notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                HomeScreen(
                    state, alertCount,
                    onBell = { nav.navigate(R_.NOTIF) },
                    onStat = { nav.navigate(R_.fridge(list = true, status = it)) },
                    onUseFirst = { nav.navigate(R_.fridge(list = true, status = StatFilter.ALL)) },
                    onItem = { nav.navigate(R_.detail(it.id)) },
                    onAddFood = { nav.navigate(R_.add()) },
                    onShopping = { goTab(Tab.SHOPPING) },
                    onShare = { shareFridge(ctx, state) },
                    onRecipes = { nav.navigate(R_.recipes()) },
                    onRecipe = { nav.navigate(R_.recipe(it)) },
                    onStats = { nav.navigate(R_.STATS) },
                )
            }
            screen(
                R_.FRIDGE,
                arguments = listOf(
                    navArgument("list") { type = NavType.BoolType; defaultValue = false },
                    navArgument("status") { type = NavType.StringType; defaultValue = StatFilter.ALL.name },
                ),
            ) { e ->
                FridgeScreen(
                    state,
                    initialList = e.arguments?.getBoolean("list") ?: false,
                    initialStatus = runCatching { StatFilter.valueOf(e.arguments?.getString("status")!!) }.getOrDefault(StatFilter.ALL),
                    onBack = { nav.popBackStack() },
                    onItem = { nav.navigate(R_.detail(it.id)) },
                    onAdd = { nav.navigate(R_.add()) },
                )
            }
            screen(R_.ADD, arguments = listOf(navArgument("id") { type = NavType.StringType; nullable = true; defaultValue = null })) { e ->
                val existing = vm.food(e.arguments?.getString("id"))
                AddFoodScreen(
                    existing = existing,
                    onBack = { nav.popBackStack() },
                    onNewCameraUri = vm::newCameraUri,
                    onSavePhotoUri = vm::savePhoto,
                    onSavePhotoUrl = vm::savePhotoFromUrl,
                    onDiscardPhoto = vm::discardPhoto,
                    onScanReceipt = { nav.navigate(R_.RECEIPT) { popUpTo(R_.ADD) { inclusive = true } } },
                    onSave = {
                        vm.saveFood(it)
                        nav.popBackStack()
                        toast(if (existing == null) "Food added" else "Changes saved")
                        if (existing == null) celebrate()
                    },
                )
            }
            screen(R_.DETAIL, arguments = listOf(navArgument("id") { type = NavType.StringType })) { e ->
                val id = e.arguments?.getString("id")!!
                val item = state.foods.firstOrNull { it.id == id }
                if (item == null) {
                    LaunchedEffect(Unit) { nav.popBackStack() }
                    return@screen
                }
                FoodDetailScreen(
                    item, state.settings.remindDays,
                    onBack = { nav.popBackStack() },
                    onUseOne = { if (vm.useOne(id)) { toast("All used up!"); celebrate() } else toast("Used one") },
                    onMarkUsed = { vm.markUsed(id); toast("Marked as used. Nice, no waste!"); celebrate() },
                    onMoveToShopping = { vm.moveToShopping(id); toast("Added to shopping list") },
                    onEdit = { nav.navigate(R_.add(id)) },
                    onDelete = { wasted -> vm.deleteFood(id, wasted); toast(if (wasted) "Logged as thrown away" else "Deleted") },
                    onRecipes = { nav.navigate(R_.recipes(id)) },
                    onOpened = { opened ->
                        if (opened) {
                            val before = item.expiryDate
                            val after = item.opened().expiryDate
                            vm.setOpened(id, true)
                            if (after.isBefore(before)) {
                                scope.launch { snack.currentSnackbarData?.dismiss(); snack.showSnackbar(tr(lang, "Opened: now use by %s").format(after.format(DATE_FMT))) }
                            } else toast("Opened. The package date still comes first.")
                        } else vm.setOpened(id, false)
                    },
                    onShare = {
                        share(ctx, "${item.emoji} ${item.name} · ${item.quantityText}\n${tr(lang, "Expires on %s").format(item.expiryDate.format(DATE_FMT))}")
                    },
                )
            }
            screen(R_.SHOP) {
                ShoppingScreen(
                    state,
                    onBack = { nav.popBackStack() },
                    onToggle = { id ->
                        val ticking = state.shopping.firstOrNull { it.id == id }?.bought == false
                        val lastOne = ticking && state.shopping.count { !it.bought } == 1
                        vm.toggleBought(id)
                        if (lastOne) { celebrate(); toast("Shopping done! Great job 🎉") }
                    },
                    onQty = vm::changeShoppingQty,
                    onDelete = { vm.deleteShopping(it); toast("Item removed") },
                    onAdd = { n, c, q, u -> vm.addShopping(n, c, q, u) },
                    onClearBought = vm::clearBought,
                    onAddToFridge = {
                        val n = vm.addBoughtToFridge()
                        if (n > 0) celebrate()
                        scope.launch { snack.showSnackbar(tr(lang, "%d items added to your fridge").format(n)) }
                    },
                    onShare = {
                        val text = state.shopping.filter { !it.bought }.joinToString("\n") { "☐ ${it.emoji} ${it.name} — ${it.quantity} ${it.unit}" }
                        share(ctx, "🛒 ${tr(lang, "Shopping List")}\n$text")
                    },
                )
            }
            screen(R_.NOTIF) {
                NotificationsScreen(
                    state,
                    onBack = { nav.popBackStack() },
                    onItem = { nav.navigate(R_.detail(it.id)) },
                    onSettings = { s -> vm.updateSettings { s } },
                    onTestNotification = {
                        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        ExpiryScheduler.runNow(ctx)
                        ExpiryScheduler.notify(ctx, "FridgeFirst", tr(lang, "Notifications are working! 🎉"))
                    },
                    onClearHistory = vm::clearNotifications,
                )
            }
            screen(R_.PROFILE) {
                ProfileScreen(
                    state,
                    onBack = { nav.popBackStack() },
                    onBell = { nav.navigate(R_.NOTIF) },
                    onSettings = vm::updateSettings,
                    onExport = { share(ctx, vm.exportBackup(), "FridgeFirst backup") },
                    onImport = { json -> vm.importBackup(json).also { if (it) toast("Backup restored") } },
                    onLoadSample = { vm.loadSampleData(); toast("Sample data loaded") },
                    onClearAll = { vm.clearAllData(); toast("All data deleted") },
                    onShareFridge = { shareFridge(ctx, state) },
                    onStats = { nav.navigate(R_.STATS) },
                    onIntro = { nav.navigate(R_.ONBOARD) },
                    cloud = cloudState,
                    cloudActions = cloudActions,
                )
            }
            screen(R_.RECEIPT) {
                ReceiptScreen(
                    onBack = { nav.popBackStack() },
                    onNewCameraUri = vm::newCameraUri,
                    onAdd = { items ->
                        vm.addFoods(items)
                        nav.popBackStack()
                        celebrate()
                        scope.launch { snack.showSnackbar(tr(lang, "%d items added to your fridge").format(items.size)) }
                    },
                )
            }
            screen(R_.STATS) { StatsScreen(state, onBack = { nav.popBackStack() }) }
            screen(R_.RECIPES, arguments = listOf(navArgument("food") { type = NavType.StringType; nullable = true; defaultValue = null })) { e ->
                var focus by remember { mutableStateOf(e.arguments?.getString("food")) }
                RecipesScreen(
                    state, focusFood = state.foods.firstOrNull { it.id == focus },
                    onBack = { nav.popBackStack() },
                    onRecipe = { nav.navigate(R_.recipe(it)) },
                    onClearFocus = { focus = null },
                )
            }
            screen(R_.RECIPE, arguments = listOf(navArgument("id") { type = NavType.StringType })) { e ->
                RecipeDetailScreen(
                    state, e.arguments?.getString("id")!!,
                    onBack = { nav.popBackStack() },
                    onCook = { ids ->
                        vm.cookRecipe(ids)
                        nav.popBackStack()
                        toast("Enjoy your meal! Ingredients updated.")
                        celebrate()
                    },
                    onAddMissing = { items -> vm.addShoppingItems(items); toast("Added to shopping list") },
                )
            }
        }
        } }
    }
    // The AI fridge assistant floats over every screen except the splash and the intro.
    AiFridgeAssistant(
        state,
        visible = state.loaded && route != null && route != R_.SPLASH && route != R_.ONBOARD && route != R_.AUTH,
        actions = AiActions(
            openFood = { nav.navigate("detail/$it") },
            openRecipe = { nav.navigate(R_.recipe(it)) },
            openRecipes = { nav.navigate(R_.recipes()) },
            openShopping = { goTab(Tab.SHOPPING) },
            addFood = { nav.navigate(R_.add()) },
            askCloud = if (cloudState.householdId != null) { q, history ->
                vm.cloud.ask(q, lang.code, history).getOrNull()
            } else null,
        ),
    )
    }
}

/** "detail/{id}" -> "detail", "fridge?list=..." -> "fridge". */
private fun baseRoute(route: String?): String = route.orEmpty().substringBefore('?').substringBefore('/')

private val TAB_ORDER = listOf("home", "fridge", "shopping", "profile")

/** +1 when moving to a tab on the right, -1 to the left, null when this isn't a tab-to-tab move. */
private fun tabShift(from: NavBackStackEntry, to: NavBackStackEntry): Int? {
    val a = TAB_ORDER.indexOf(baseRoute(from.destination.route))
    val b = TAB_ORDER.indexOf(baseRoute(to.destination.route))
    return if (a < 0 || b < 0 || a == b) null else if (b > a) 1 else -1
}

private fun share(ctx: Context, text: String, subject: String? = null) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
        if (subject != null) putExtra(Intent.EXTRA_SUBJECT, subject)
    }
    runCatching { ctx.startActivity(Intent.createChooser(send, null)) }
        .onFailure { Toast.makeText(ctx, "No app to share with", Toast.LENGTH_SHORT).show() }
}

private fun shareFridge(ctx: Context, state: AppState) {
    val lang = state.settings.language
    val lines = state.foods.sortedBy { it.expiryDate }.joinToString("\n") {
        "${it.emoji} ${it.name} · ${it.quantityText} · ${tr(lang, it.storage.label)} · ${it.expiryDate.format(DATE_FMT)}"
    }
    share(ctx, "🧊 ${tr(lang, "Our fridge")} (FridgeFirst)\n\n$lines", "FridgeFirst")
}
