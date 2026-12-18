package lvl.app

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import lvl.app.debug.HealthDebugScreen
import lvl.core.designsystem.LvlColors
import lvl.feature.hunter.HunterScreen
import lvl.feature.today.TodayScreen
import lvl.feature.session.SessionRoutes
import lvl.feature.session.sessionGraph
import androidx.compose.runtime.LaunchedEffect
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import lvl.core.data.SessionRepository
import lvl.feature.train.TrainRoutes
import lvl.feature.train.trainGraph
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import lvl.core.data.RoutineRepository
import lvl.core.data.SettingsRepository
import lvl.feature.settings.SettingsScreen
import lvl.feature.onboarding.OnboardingExit
import lvl.feature.onboarding.OnboardingScreen

enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    Today("today", "Today", Icons.Filled.Home),
    Train(TrainRoutes.HOME, "Train", Icons.Filled.DateRange),
    Hunter("hunter", "Hunter", Icons.Filled.Person),
    Gates("gates", "Gates", Icons.Filled.Star),
}

object Routes {
    const val HEALTH_DEBUG = "debug/health"
    const val SETTINGS = "settings"
}

@HiltViewModel
class AppViewModel @Inject constructor(
    private val sessions: SessionRepository,
    settings: SettingsRepository,
    routines: RoutineRepository,
) : ViewModel() {
    private var checked = false

    /**
     * Null while loading. Onboarding shows on a fresh install only: someone who already has routines or workouts
     * (an update from before onboarding existed, or a restored backup) goes straight in.
     */
    val needsOnboarding: StateFlow<Boolean?> = combine(settings.settings, routines.observeAll(), sessions.observeHistory()) { s, r, h ->
        !s.onboarded && r.isEmpty() && h.isEmpty()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Reopens a workout left open, e.g. when the app was killed mid-session. Once per launch. */
    fun resumeOpenWorkout(open: () -> Unit) {
        if (checked) return
        checked = true
        viewModelScope.launch { if (sessions.active() != null) open() }
    }
}

@Composable
fun LvlApp(vm: AppViewModel = hiltViewModel()) {
    val onboarding by vm.needsOnboarding.collectAsStateWithLifecycle()
    var openImport by rememberSaveable { mutableStateOf(false) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    when (onboarding) {
        null -> Box(Modifier.fillMaxSize().background(LvlColors.Background))
        true -> Scaffold(containerColor = LvlColors.Background) { padding ->
            Box(Modifier.padding(padding)) {
                OnboardingScreen(onFinished = { exit ->
                    // Asked once, here, where the reason is clear: the training-day reminder and the rest timer.
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                    openImport = exit == OnboardingExit.IMPORT
                })
            }
        }
        false -> MainApp(vm, openImport, onImportOpened = { openImport = false })
    }
}

@Composable
private fun MainApp(vm: AppViewModel, openImport: Boolean, onImportOpened: () -> Unit) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination?.route
    val fullScreen = current == SessionRoutes.SESSION || current == SessionRoutes.RESULTS
    Scaffold(
        containerColor = LvlColors.Background,
        bottomBar = {
            if (!fullScreen) NavigationBar(containerColor = LvlColors.Panel) {
                Tab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = current?.substringBefore("/")?.substringBefore("?") == tab.route,
                        onClick = {
                            nav.navigate(tab.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(tab.icon, contentDescription = null) },
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = LvlColors.Accent,
                            selectedTextColor = LvlColors.Accent,
                            indicatorColor = LvlColors.Line,
                            unselectedIconColor = LvlColors.Muted,
                            unselectedTextColor = LvlColors.Muted,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = Tab.Today.route, modifier = Modifier.padding(padding)) {
            composable(Tab.Today.route) {
                // Runs here, not above the NavHost, so the graph exists before navigating.
                LaunchedEffect(Unit) { vm.resumeOpenWorkout { nav.navigate(SessionRoutes.SESSION) } }
                LaunchedEffect(openImport) { if (openImport) { onImportOpened(); nav.navigate(TrainRoutes.DATA) } }
                TodayScreen(
                    onOpenSession = { nav.navigate(SessionRoutes.SESSION) },
                    onOpenResults = { nav.navigate(SessionRoutes.results(it)) },
                    onOpenTrain = { nav.navigate(Tab.Train.route) },
                    onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                    onOpenRoutine = { nav.navigate(TrainRoutes.routine(it)) },
                )
            }
            sessionGraph(nav, TrainRoutes.PICKED, onPickExercise = { nav.navigate(TrainRoutes.library(pick = true)) }, home = Tab.Today.route)
            trainGraph(nav)
            composable(Tab.Hunter.route) { HunterScreen() }
            composable(Tab.Gates.route) { GatesScreen(onHealthCheck = { nav.navigate(Routes.HEALTH_DEBUG) }) }
            composable(Routes.HEALTH_DEBUG) { HealthDebugScreen() }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    onBack = { nav.popBackStack() },
                    onOpenData = { nav.navigate(TrainRoutes.DATA) },
                    onOpenHealth = { nav.navigate(Routes.HEALTH_DEBUG) },
                    // With no data left the app shows onboarding on its own; nothing to navigate to.
                    onDeleted = {},
                )
            }
        }
    }
}
