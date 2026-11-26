package com.shamoil.fairsplit

import com.shamoil.fairsplit.ui.components.FitText
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.navigation.NavBackStackEntry
import com.shamoil.fairsplit.ui.components.Motion
import com.shamoil.fairsplit.ui.components.LedgerKind
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.Add
import com.shamoil.fairsplit.data.LedgerRef
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.shamoil.fairsplit.ui.AppViewModel
import com.shamoil.fairsplit.ui.Session
import com.shamoil.fairsplit.ui.components.Loading
import com.shamoil.fairsplit.ui.components.UpdateDialog
import com.shamoil.fairsplit.ui.components.ScreenScaffold
import com.shamoil.fairsplit.ui.screens.AddExpenseScreen
import com.shamoil.fairsplit.ui.screens.BuyoutScreen
import com.shamoil.fairsplit.ui.screens.ExcuseScreen
import com.shamoil.fairsplit.ui.screens.ExpenseDetailScreen
import com.shamoil.fairsplit.ui.screens.GroupEditScreen
import com.shamoil.fairsplit.ui.screens.HomeScreen
import com.shamoil.fairsplit.ui.screens.InsightsScreen
import com.shamoil.fairsplit.ui.screens.LedgerScreen
import com.shamoil.fairsplit.ui.screens.MoneyScreen
import com.shamoil.fairsplit.ui.screens.Nav
import com.shamoil.fairsplit.ui.screens.OnboardingScreen
import com.shamoil.fairsplit.ui.screens.Routes
import com.shamoil.fairsplit.ui.screens.SettingsScreen
import com.shamoil.fairsplit.ui.screens.SettleScreen
import com.shamoil.fairsplit.ui.screens.SignInScreen
import com.shamoil.fairsplit.ui.screens.DutiesScreen
import com.shamoil.fairsplit.ui.screens.PersonalScreen
import com.shamoil.fairsplit.ui.screens.AddPersonalScreen
import com.shamoil.fairsplit.ui.screens.WalkthroughScreen
import com.shamoil.fairsplit.ui.screens.refOf
import com.shamoil.fairsplit.ui.theme.FairSplitTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        // Animated splash: shown until the account and home have loaded (at most 2.5 s),
        // then the logo grows and fades into the app.
        val splash = installSplashScreen()
        val started = SystemClock.uptimeMillis()
        splash.setKeepOnScreenCondition {
            vm.session.value is Session.Loading && SystemClock.uptimeMillis() - started < 2500
        }
        splash.setOnExitAnimationListener { view ->
            val icon = view.iconView
            icon.animate().scaleX(1.35f).scaleY(1.35f).alpha(0f).setDuration(320L).start()
            view.view.animate().alpha(0f).setStartDelay(80L).setDuration(320L)
                .withEndAction { view.remove() }.start()
        }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Release builds look for a newer version each time the app starts.
        if (vm.updater.isReleaseBuild && savedInstanceState == null) vm.checkForUpdate(manual = false)
        setContent {
            FairSplitTheme {
                // A surface under everything so screens without a scaffold still get the theme's
                // background and text colour (sign-in, onboarding, loading).
                Surface(color = MaterialTheme.colorScheme.background) { AppRoot(vm) }
            }
        }
    }
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.tabSwitch() =
    initialState.destination.route in Routes.tabs && targetState.destination.route in Routes.tabs

private fun nearbyPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 33 -> arrayOf(
        Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_ADVERTISE,
        Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.NEARBY_WIFI_DEVICES,
    )
    Build.VERSION.SDK_INT >= 31 -> arrayOf(
        Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_ADVERTISE,
        Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.ACCESS_FINE_LOCATION,
    )
    else -> arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
}

@Composable
private fun AppRoot(vm: AppViewModel) {
    val session by vm.session.collectAsState()
    val tourSeen by vm.tourSeen.collectAsState()
    val update by vm.update.collectAsState()
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) vm.resumeUpdate() }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    UpdateDialog(update, onUpdate = vm::startUpdate, onAllow = vm::allowInstalls, onLater = vm::dismissUpdate)
    when (val s = session) {
        Session.Loading -> Loading()
        Session.SignedOut -> SignInScreen()
        is Session.NoFlat -> OnboardingScreen(vm, s)
        is Session.Ready -> if (!tourSeen) WalkthroughScreen(s.flat, vm::finishTour) else MainNav(vm)
    }
}

@Composable
private fun MainNav(vm: AppViewModel) {
    val controller = rememberNavController()
    val nav = remember(controller) { Nav(controller) }
    val snackbar = remember { SnackbarHostState() }
    val flat by vm.flat.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    fun hasNearby() = nearbyPermissions().all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.all { it }) vm.startSync()
        else vm.say("Without nearby access, photos and voice notes won't reach other phones")
    }

    LaunchedEffect(Unit) {
        vm.messages.collect { snackbar.showSnackbar(it) }
    }
    LaunchedEffect(Unit) {
        if (hasNearby()) vm.startSync() else permLauncher.launch(nearbyPermissions())
    }
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> if (hasNearby()) vm.startSync()
                Lifecycle.Event.ON_STOP -> vm.stopSync()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val f = flat ?: return
    val backStack by controller.currentBackStackEntryAsState()
    val current = backStack?.destination?.route

    NavHost(
        controller, startDestination = Routes.HOME,
        // Tabs crossfade; screens opened from a tab slide in from the side and back out.
        enterTransition = {
            if (tabSwitch()) fadeIn(tween(Motion.MEDIUM))
            else slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Start, tween(Motion.MEDIUM)) { it / 5 } + fadeIn(tween(Motion.MEDIUM))
        },
        exitTransition = {
            if (tabSwitch()) fadeOut(tween(Motion.SHORT))
            else slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.Start, tween(Motion.MEDIUM)) { it / 8 } + fadeOut(tween(Motion.SHORT))
        },
        popEnterTransition = {
            slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.End, tween(Motion.MEDIUM)) { it / 8 } + fadeIn(tween(Motion.MEDIUM))
        },
        popExitTransition = {
            slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.End, tween(Motion.MEDIUM)) { it / 5 } + fadeOut(tween(Motion.SHORT))
        },
    ) {
        Routes.tabs.forEach { tab ->
            composable(tab) {
                ScreenScaffold(
                    title = when (tab) {
                        Routes.MONEY -> "Money"
                        Routes.DUTIES -> "Duties"
                        Routes.INSIGHTS -> "Insights"
                        else -> "FairSplit"
                    },
                    snackbar = snackbar,
                    actions = { IconButton(onClick = { nav.go(Routes.SETTINGS) }) { Icon(Icons.Filled.Settings, "Settings") } },
                    floatingActionButton = {
                        if (tab == Routes.MONEY) {
                            // The add button follows the tab: groups add to the main group,
                            // Personal adds to your own ledger, 1-on-1 picks a flatmate first.
                            val groups by vm.myGroups.collectAsState()
                            val kind by vm.moneyTab.collectAsState()
                            val uid by vm.uid.collectAsState()
                            val g = groups.firstOrNull { it.allMembers && !it.archived } ?: groups.firstOrNull { !it.archived }
                            val target = when (kind) {
                                LedgerKind.GROUP -> g?.let { LedgerRef.Group(f.id, it.id) }
                                LedgerKind.MINE -> uid?.let { LedgerRef.Personal(it) }
                                LedgerKind.PAIR -> null
                            }
                            if (target != null) ExtendedFloatingActionButton(
                                onClick = { nav.addExpense(target) },
                                icon = { Icon(Icons.Filled.Add, null) },
                                text = { FitText(if (kind == LedgerKind.MINE) "Add personal expense" else "Add expense") },
                                containerColor = com.shamoil.fairsplit.ui.theme.LocalStatus.current.fab,
                                contentColor = com.shamoil.fairsplit.ui.theme.LocalStatus.current.onFab,
                            )
                        }
                    },
                    bottomBar = {
                        NavigationBar {
                            listOf(
                                Triple(Routes.HOME, "Home", Icons.Filled.Home),
                                Triple(Routes.MONEY, "Money", Icons.Filled.AccountBalanceWallet),
                                Triple(Routes.DUTIES, "Duties", Icons.Filled.Checklist),
                                Triple(Routes.INSIGHTS, "Insights", Icons.AutoMirrored.Filled.ShowChart),
                            ).forEach { (route, label, icon) ->
                                NavigationBarItem(
                                    selected = current == route,
                                    onClick = { nav.go(route) },
                                    icon = {
                                        // The selected tab's icon pops a little when you switch to it.
                                        val scale by androidx.compose.animation.core.animateFloatAsState(
                                            if (current == route) 1.15f else 1f, Motion.bouncy, label = "tabIcon",
                                        )
                                        Icon(icon, null, Modifier.graphicsLayer { scaleX = scale; scaleY = scale })
                                    },
                                    label = { FitText(label) },
                                )
                            }
                        }
                    },
                ) { padding ->
                    when (tab) {
                        Routes.HOME -> HomeScreen(vm, padding, nav)
                        Routes.MONEY -> MoneyScreen(vm, padding, nav)
                        Routes.DUTIES -> DutiesScreen(vm, padding, nav)
                        else -> InsightsScreen(vm, padding)
                    }
                }
            }
        }
        composable(Routes.SETTINGS) { SettingsScreen(vm, nav, snackbar) { permLauncher.launch(nearbyPermissions()) } }
        composable(Routes.LEDGER) { e ->
            LedgerScreen(vm, refOf(e.arguments?.getString("type")!!, e.arguments?.getString("id")!!, f.id, vm.uid.value ?: ""), nav, snackbar)
        }
        composable(Routes.ADD, arguments = listOf(navArgument("edit") { type = NavType.StringType; nullable = true; defaultValue = null })) { e ->
            AddExpenseScreen(vm, refOf(e.arguments?.getString("type")!!, e.arguments?.getString("id")!!, f.id, vm.uid.value ?: ""), e.arguments?.getString("edit"), nav, snackbar)
        }
        composable(Routes.EXPENSE) { e ->
            ExpenseDetailScreen(vm, refOf(e.arguments?.getString("type")!!, e.arguments?.getString("id")!!, f.id, vm.uid.value ?: ""), e.arguments?.getString("eid")!!, nav, snackbar)
        }
        composable(
            Routes.SETTLE,
            arguments = listOf(
                navArgument("from") { type = NavType.StringType; defaultValue = "" },
                navArgument("to") { type = NavType.StringType; defaultValue = "" },
                navArgument("amount") { type = NavType.LongType; defaultValue = 0L },
                navArgument("edit") { type = NavType.StringType; defaultValue = "" },
            ),
        ) { e ->
            SettleScreen(
                vm, refOf(e.arguments?.getString("type")!!, e.arguments?.getString("id")!!, f.id, vm.uid.value ?: ""),
                e.arguments?.getString("from"), e.arguments?.getString("to"), e.arguments?.getLong("amount") ?: 0L, nav, snackbar,
                editId = e.arguments?.getString("edit")?.takeIf { it.isNotEmpty() },
            )
        }
        composable(Routes.GROUP_EDIT, arguments = listOf(navArgument("id") { type = NavType.StringType; nullable = true; defaultValue = null })) { e ->
            GroupEditScreen(vm, e.arguments?.getString("id"), nav, snackbar)
        }
        composable(Routes.BUYOUT) { e -> BuyoutScreen(vm, e.arguments?.getString("groupId")!!, nav, snackbar) }
        composable(Routes.EXCUSE) { ExcuseScreen(vm, nav, snackbar) }
        composable(Routes.PERSONAL) { PersonalScreen(vm, nav, snackbar) }
        composable(Routes.ADD_PERSONAL, arguments = listOf(navArgument("edit") { type = NavType.StringType; nullable = true; defaultValue = null })) { e ->
            AddPersonalScreen(vm, e.arguments?.getString("edit"), nav, snackbar)
        }
    }
}
