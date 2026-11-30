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

enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    Today("today", "Today", Icons.Filled.Home),
    Train(TrainRoutes.HOME, "Train", Icons.Filled.DateRange),
    Hunter("hunter", "Hunter", Icons.Filled.Person),
    Gates("gates", "Gates", Icons.Filled.Star),
}

object Routes {
    const val HEALTH_DEBUG = "debug/health"
}

@HiltViewModel
class AppViewModel @Inject constructor(private val sessions: SessionRepository) : ViewModel() {
    private var checked = false

    /** Reopens a workout left open, e.g. when the app was killed mid-session. Once per launch. */
    fun resumeOpenWorkout(open: () -> Unit) {
        if (checked) return
        checked = true
        viewModelScope.launch { if (sessions.active() != null) open() }
    }
}

@Composable
fun LvlApp(vm: AppViewModel = hiltViewModel()) {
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
                TodayScreen(
                    onOpenSession = { nav.navigate(SessionRoutes.SESSION) },
                    onOpenResults = { nav.navigate(SessionRoutes.results(it)) },
                    onOpenTrain = { nav.navigate(Tab.Train.route) },
                )
            }
            sessionGraph(nav, TrainRoutes.PICKED, onPickExercise = { nav.navigate(TrainRoutes.library(pick = true)) }, home = Tab.Today.route)
            trainGraph(nav)
            composable(Tab.Hunter.route) { HunterScreen() }
            composable(Tab.Gates.route) { GatesScreen(onHealthCheck = { nav.navigate(Routes.HEALTH_DEBUG) }) }
            composable(Routes.HEALTH_DEBUG) { HealthDebugScreen() }
        }
    }
}
