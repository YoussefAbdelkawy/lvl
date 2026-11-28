package lvl.core.model

/** Where a workout came from. PLANNED = "Did it as planned": full quest credit, 90% stat XP, never a PR. */
enum class WorkoutSource { LIVE, PLANNED, IMPORT }

enum class WorkoutStatus { ACTIVE, FINISHED, DISCARDED }

data class Workout(
    val id: String,
    val routineId: Long?,
    val routineDayId: Long?,
    val name: String,
    val startedAt: Long,
    val endedAt: Long?,
    /** The time zone the workout happened in, so "which day was it" never shifts when travelling. */
    val zone: String,
    val source: WorkoutSource,
    val status: WorkoutStatus,
    /** Epoch millis the current rest ends, so the timer survives the app being killed. */
    val restEndsAt: Long? = null,
)

/** One set in a workout. [slot] is the exercise's position in the workout, [position] the set's within it. */
data class WorkoutSet(
    val id: String,
    val workoutId: String,
    val slot: Int,
    val position: Int,
    val exerciseId: String,
    val type: SetType,
    val reps: Int? = null,
    val weightKg: Double? = null,
    val seconds: Int? = null,
    val meters: Int? = null,
    val done: Boolean = false,
    val doneAt: Long? = null,
    val supersetGroup: Int? = null,
    val restSeconds: Int = 90,
    val isPr: Boolean = false,
    val note: String = "",
)
