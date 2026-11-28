package lvl.core.data

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import lvl.core.data.db.SessionDao
import lvl.core.model.SetType
import lvl.core.model.Workout
import lvl.core.model.WorkoutSet
import lvl.core.model.WorkoutSource
import lvl.core.stats.e1rm

data class LoggedWorkout(val workout: Workout, val sets: List<WorkoutSet>) {
    val workingSets get() = sets.filter { it.type != SetType.WARMUP }
    val volumeKg get() = workingSets.sumOf { (it.weightKg ?: 0.0) * (it.reps ?: 0) }
}

/** One point on an exercise's progress chart: its best estimated 1RM in one workout. */
data class ProgressPoint(val at: Long, val bestE1rm: Double, val topWeightKg: Double, val topReps: Int)

data class ExerciseRecords(
    val exerciseId: String,
    val bestE1rm: Double,
    val bestE1rmSet: WorkoutSet,
    val heaviest: WorkoutSet,
    val mostReps: WorkoutSet,
    val lastAt: Long,
)

/** Read-only views over finished workouts. Everything is derived from the same done sets. */
@Singleton
class HistoryRepository @Inject constructor(private val dao: SessionDao) {

    /** Finished workouts with their done sets, newest first. */
    fun observeWorkouts(): Flow<List<LoggedWorkout>> =
        combine(dao.observeFinished(), dao.observeFinishedSets()) { workouts, sets ->
            val byWorkout = sets.groupBy { it.workoutId }
            workouts.map { w -> LoggedWorkout(w.toModel(), byWorkout[w.id].orEmpty().map { it.toModel() }) }
        }

    companion object {
        /** Sets that may count for charts and records: working sets with a weight and reps, never "Did it as planned". */
        private fun countable(w: LoggedWorkout) = if (w.workout.source == WorkoutSource.PLANNED) emptyList()
        else w.workingSets.filter { (it.weightKg ?: 0.0) > 0 && (it.reps ?: 0) > 0 }

        fun progress(history: List<LoggedWorkout>, exerciseId: String): List<ProgressPoint> =
            history.mapNotNull { w ->
                val sets = countable(w).filter { it.exerciseId == exerciseId }
                val best = sets.maxByOrNull { e1rm(it.weightKg!!, it.reps!!) } ?: return@mapNotNull null
                ProgressPoint(w.workout.startedAt, e1rm(best.weightKg!!, best.reps!!), best.weightKg!!, best.reps!!)
            }.sortedBy { it.at }

        fun records(history: List<LoggedWorkout>): List<ExerciseRecords> =
            history.flatMap { w -> countable(w).map { it to w.workout.startedAt } }
                .groupBy { it.first.exerciseId }
                .map { (id, rows) ->
                    val sets = rows.map { it.first }
                    val best = sets.maxBy { e1rm(it.weightKg!!, it.reps!!) }
                    ExerciseRecords(
                        exerciseId = id,
                        bestE1rm = e1rm(best.weightKg!!, best.reps!!),
                        bestE1rmSet = best,
                        heaviest = sets.maxWith(compareBy<WorkoutSet> { it.weightKg }.thenBy { it.reps }),
                        mostReps = sets.maxWith(compareBy<WorkoutSet> { it.reps }.thenBy { it.weightKg }),
                        lastAt = rows.maxOf { it.second },
                    )
                }
                .sortedByDescending { it.lastAt }
    }
}
