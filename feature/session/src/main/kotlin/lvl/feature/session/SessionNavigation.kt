package lvl.feature.session

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument

object SessionRoutes {
    const val SESSION = "session"
    const val RESULTS = "results/{id}"
    fun results(id: String) = "results/$id"
}

/**
 * [onPickExercise] opens the exercise library as a picker; it writes the chosen id to the
 * session entry's savedStateHandle under [pickedKey].
 */
fun NavGraphBuilder.sessionGraph(nav: NavController, pickedKey: String, onPickExercise: () -> Unit, home: String) {
    composable(SessionRoutes.SESSION) { entry ->
        SessionScreen(
            pickedExercise = entry.savedStateHandle.getStateFlow(pickedKey, null),
            onPickExercise = onPickExercise,
            onPickConsumed = { entry.savedStateHandle[pickedKey] = null },
            onFinished = { id ->
                nav.navigate(if (id != null) SessionRoutes.results(id) else home) {
                    popUpTo(SessionRoutes.SESSION) { inclusive = true }
                }
            },
        )
    }
    composable(SessionRoutes.RESULTS, listOf(navArgument("id") { type = NavType.StringType })) {
        ResultsScreen(onDone = { nav.popBackStack() })
    }
}
