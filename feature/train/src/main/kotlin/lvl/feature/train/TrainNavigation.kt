package lvl.feature.train

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import lvl.core.model.PlannedExercise

object TrainRoutes {
    const val HOME = "train"
    const val ROUTINE = "train/routine/{id}"
    const val LIBRARY = "train/exercises?pick={pick}"
    const val EXERCISE = "train/exercise/{id}"
    const val HISTORY = "train/history"
    const val WORKOUT = "train/workout/{id}"
    const val RECORDS = "train/records"
    const val BODY = "train/body"
    const val DATA = "train/data"
    const val DESCRIBE = "train/describe?new={new}"
    const val DESCRIBED = "described_exercises"
    const val PICKED = "picked_exercise"

    fun workout(id: String) = "train/workout/$id"

    fun routine(id: Long) = "train/routine/$id"
    fun library(pick: Boolean = false) = "train/exercises?pick=$pick"
    fun describe(newRoutine: Boolean) = "train/describe?new=$newRoutine"
    fun exercise(id: String) = "train/exercise/${android.net.Uri.encode(id)}"
}

/** The Train tab and the screens it opens. */
fun NavGraphBuilder.trainGraph(nav: NavController) {
    composable(TrainRoutes.HOME) {
        TrainScreen(
            onOpenRoutine = { nav.navigate(TrainRoutes.routine(it)) },
            onDescribe = { nav.navigate(TrainRoutes.describe(newRoutine = true)) },
            onOpenLibrary = { nav.navigate(TrainRoutes.library()) },
            onOpen = { nav.navigate(it) },
        )
    }
    composable(TrainRoutes.HISTORY) { HistoryScreen(onOpenWorkout = { nav.navigate(TrainRoutes.workout(it)) }) }
    composable(TrainRoutes.WORKOUT, listOf(navArgument("id") { type = NavType.StringType })) {
        WorkoutDetailScreen(onDone = { nav.popBackStack() })
    }
    composable(TrainRoutes.BODY) { BodyScreen() }
    composable(TrainRoutes.DATA) { DataScreen() }
    composable(TrainRoutes.RECORDS) { RecordsScreen(onOpenExercise = { nav.navigate(TrainRoutes.exercise(it)) }) }
    composable(TrainRoutes.ROUTINE, listOf(navArgument("id") { type = NavType.LongType })) { entry ->
        val picked = entry.savedStateHandle.getStateFlow<String?>(TrainRoutes.PICKED, null)
        RoutineEditorScreen(
            pickedExercise = picked,
            onPickExercise = { nav.navigate(TrainRoutes.library(pick = true)) },
            onPickConsumed = { entry.savedStateHandle[TrainRoutes.PICKED] = null },
            described = entry.savedStateHandle.getStateFlow<String?>(TrainRoutes.DESCRIBED, null),
            onDescribe = { nav.navigate(TrainRoutes.describe(newRoutine = false)) },
            onDescribedConsumed = { entry.savedStateHandle[TrainRoutes.DESCRIBED] = null },
            onDone = { nav.popBackStack() },
        )
    }
    composable(TrainRoutes.DESCRIBE, listOf(navArgument("new") { type = NavType.BoolType; defaultValue = true })) { entry ->
        DescribeScreen(
            forNewRoutine = entry.arguments?.getBoolean("new") != false,
            pickedExercise = entry.savedStateHandle.getStateFlow<String?>(TrainRoutes.PICKED, null),
            onPickExercise = { nav.navigate(TrainRoutes.library(pick = true)) },
            onPickConsumed = { entry.savedStateHandle[TrainRoutes.PICKED] = null },
            onRoutineCreated = { id -> nav.navigate(TrainRoutes.routine(id)) { popUpTo(TrainRoutes.DESCRIBE) { inclusive = true } } },
            onPlanned = { planned ->
                nav.previousBackStackEntry?.savedStateHandle?.set(
                    TrainRoutes.DESCRIBED, Json.encodeToString(ListSerializer(PlannedExercise.serializer()), planned),
                )
                nav.popBackStack()
            },
        )
    }
    composable(TrainRoutes.LIBRARY, listOf(navArgument("pick") { type = NavType.BoolType; defaultValue = false })) { entry ->
        val pick = entry.arguments?.getBoolean("pick") == true
        ExerciseLibraryScreen(
            picking = pick,
            onSelect = { id ->
                if (pick) {
                    nav.previousBackStackEntry?.savedStateHandle?.set(TrainRoutes.PICKED, id)
                    nav.popBackStack()
                } else nav.navigate(TrainRoutes.exercise(id))
            },
            onNewCustom = { nav.navigate(TrainRoutes.exercise("new")) },
        )
    }
    composable(TrainRoutes.EXERCISE, listOf(navArgument("id") { type = NavType.StringType })) {
        ExerciseDetailScreen(onDone = { nav.popBackStack() })
    }
}
