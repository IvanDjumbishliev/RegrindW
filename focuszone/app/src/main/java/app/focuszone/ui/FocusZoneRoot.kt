package app.focuszone.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.focuszone.core.SessionPhase
import app.focuszone.services.FocusForegroundService
import app.focuszone.ui.screens.ActiveSessionScreen
import app.focuszone.ui.screens.AppPickerScreen
import app.focuszone.ui.screens.ArZoneScreen
import app.focuszone.ui.screens.DashboardScreen
import app.focuszone.ui.screens.PlacementScreen
import app.focuszone.ui.screens.ResultScreen
import app.focuszone.ui.screens.SettingsScreen
import app.focuszone.ui.screens.SetupScreen
import app.focuszone.ui.screens.StatisticsScreen
import app.focuszone.ui.theme.FocusBlueBright
import app.focuszone.ui.theme.FocusTextFaint
import app.focuszone.ui.theme.FocusTextMuted
import app.focuszone.ui.theme.FocusZoneTheme
import app.focuszone.ui.components.FocusBackground

private object Routes {
    const val HOME = "home"
    const val STATS = "stats"
    const val SETTINGS = "settings"
    const val APPS = "apps"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

@Composable
fun FocusZoneRoot(
    onOpenWallet: () -> Unit,
    viewModel: FocusViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val restored by viewModel.restored.collectAsStateWithLifecycle()
    FocusZoneTheme(themeMode = settings.themeMode) {
        val session by viewModel.session.collectAsStateWithLifecycle()
        val remaining by viewModel.remainingMs.collectAsStateWithLifecycle()
        val motionStatus by viewModel.motionStatus.collectAsStateWithLifecycle()
        val context = LocalContext.current
        val current = session
        val phase = current?.phase
        var keepAr by remember(current?.id) { mutableStateOf(false) }
        var showResultStatistics by rememberSaveable { mutableStateOf(false) }

        val needsService = phase is SessionPhase.AwaitingPlacement ||
            phase is SessionPhase.LockedIn ||
            phase is SessionPhase.MovementDetected ||
            phase is SessionPhase.Warning ||
            phase is SessionPhase.Resuming
        LaunchedEffect(session?.id, needsService) {
            if (needsService) FocusForegroundService.start(context)
        }
        LaunchedEffect(phase is SessionPhase.ZonePlaced) {
            if (phase is SessionPhase.ZonePlaced) viewModel.finishZone()
        }

        FocusBackground {
            val scanning = phase is SessionPhase.ScanningSurface
            if (current != null && (scanning || (keepAr && needsService && !current.timerOnly))) {
                FocusZoneTheme {
                    ArZoneScreen(viewModel, current.id, editing = scanning) {
                        keepAr = true
                        viewModel.finishZone()
                    }
                }
            }
            if (!restored) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else Box(
                if (phase is SessionPhase.ScanningSurface || phase == null || phase is SessionPhase.Idle)
                    Modifier.fillMaxSize()
                else Modifier.fillMaxSize().then(
                    if (keepAr && needsService) Modifier.background(androidx.compose.material3.MaterialTheme.colorScheme.background)
                    else Modifier,
                ).safeDrawingPadding(),
            ) { when (phase) {
                null,
                is SessionPhase.Idle,
                -> MainShell(
                    viewModel,
                    settings,
                    showResultStatistics,
                    onOpenWallet = onOpenWallet,
                    onStatisticsShown = { showResultStatistics = false },
                )

                is SessionPhase.Configuring -> SetupScreen(viewModel, session!!, settings)

                is SessionPhase.ScanningSurface -> Unit

                is SessionPhase.ZonePlaced -> Box(Modifier.fillMaxSize())

                is SessionPhase.AwaitingPlacement -> PlacementScreen(
                    viewModel = viewModel,
                    session = session!!,
                    motionStatus = motionStatus,
                )

                is SessionPhase.LockedIn,
                is SessionPhase.MovementDetected,
                is SessionPhase.Warning,
                is SessionPhase.Resuming,
                -> ActiveSessionScreen(
                    viewModel = viewModel,
                    session = session!!,
                    remainingMs = remaining,
                    motionStatus = motionStatus,
                )

                is SessionPhase.Completed,
                is SessionPhase.Interrupted,
                is SessionPhase.Cancelled,
                -> ResultScreen(viewModel, session!!) {
                    showResultStatistics = true
                    viewModel.clearResult()
                }
            } }
        }
    }
}

@Composable
private fun MainShell(
    viewModel: FocusViewModel,
    settings: app.focuszone.core.FocusSettings,
    showStatistics: Boolean,
    onOpenWallet: () -> Unit,
    onStatisticsShown: () -> Unit,
) {
    val navController = rememberNavController()
    val statistics by viewModel.statistics.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val apps by viewModel.installedApps.collectAsStateWithLifecycle()
    val loadingApps by viewModel.loadingApps.collectAsStateWithLifecycle()
    val tabs = listOf(
        Tab(Routes.HOME, "Home", Icons.Rounded.Home),
        Tab(Routes.STATS, "Insights", Icons.Rounded.Insights),
        Tab(Routes.SETTINGS, "Settings", Icons.Rounded.Settings),
    )
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBar = currentRoute != Routes.APPS
    LaunchedEffect(showStatistics) {
        if (showStatistics) {
            navController.navigate(Routes.STATS) { launchSingleTop = true }
            onStatisticsShown()
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = {
            if (showBar) {
                NavigationBar(
                    containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp,
                ) {
                    tabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    tab.icon,
                                    contentDescription = tab.label,
                                    tint = if (selected) FocusBlueBright else FocusTextFaint,
                                )
                            },
                            label = {
                                Text(
                                    tab.label,
                                    color = if (selected) FocusBlueBright else FocusTextMuted,
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = Color(0x1F2F6BFF),
                            ),
                        )
                    }
                    NavigationBarItem(
                        selected = false,
                        onClick = onOpenWallet,
                        icon = { Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null) },
                        label = { Text("Wallet") },
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            NavHost(navController = navController, startDestination = Routes.HOME) {
                composable(Routes.HOME) {
                    DashboardScreen(
                        viewModel = viewModel,
                        statistics = statistics,
                        settings = settings,
                        history = history,
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                        onOpenStatistics = { navController.navigate(Routes.STATS) },
                    )
                }
                composable(Routes.STATS) {
                    StatisticsScreen(
                        statistics = statistics,
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    )
                }
                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        viewModel = viewModel,
                        settings = settings,
                        onOpenApps = { navController.navigate(Routes.APPS) },
                        onBack = {
                            if (!navController.popBackStack()) {
                                navController.navigate(Routes.HOME)
                            }
                        },
                    )
                }
                composable(Routes.APPS) {
                    AppPickerScreen(
                        viewModel = viewModel,
                        settings = settings,
                        apps = apps,
                        loading = loadingApps,
                        onBack = { navController.popBackStack() },
                    )
                }
            }
        }
    }
}
