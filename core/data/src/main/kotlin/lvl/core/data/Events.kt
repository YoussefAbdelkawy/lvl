package lvl.core.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Training facts, appended to the `event` table and never changed. Draft values of sets not yet done are
 * not facts and live only in the workout_set table. Type names are stored, so never rename a @SerialName.
 */
@Serializable
sealed interface Event {
    @Serializable @SerialName("workout_started")
    data class WorkoutStarted(
        val workoutId: String,
        val routineId: Long?,
        val routineDayId: Long?,
        val name: String,
        val source: String,
        val startedAt: Long,
    ) : Event

    @Serializable @SerialName("set_logged")
    data class SetLogged(
        val workoutId: String,
        val setId: String,
        val slot: Int,
        val position: Int,
        val exerciseId: String,
        val type: String,
        val reps: Int? = null,
        val weightKg: Double? = null,
        val seconds: Int? = null,
        val meters: Int? = null,
        val isPr: Boolean = false,
        val doneAt: Long,
    ) : Event

    @Serializable @SerialName("set_unlogged")
    data class SetUnlogged(val workoutId: String, val setId: String) : Event

    @Serializable @SerialName("workout_finished")
    data class WorkoutFinished(val workoutId: String, val endedAt: Long) : Event

    @Serializable @SerialName("workout_discarded")
    data class WorkoutDiscarded(val workoutId: String) : Event

    /** A finished workout the user removed from their history. */
    @Serializable @SerialName("workout_deleted")
    data class WorkoutDeleted(val workoutId: String) : Event

    /** Bodyweight (kg), body fat (%) or a measurement (cm), see BodyMetric. */
    @Serializable @SerialName("body_logged")
    data class BodyLogged(val id: String, val kind: String, val value: Double, val at: Long) : Event

    @Serializable @SerialName("body_deleted")
    data class BodyDeleted(val id: String) : Event

    /** One day's steps, cardio minutes and heart rate from Health Connect. A later event for the same day replaces it. */
    @Serializable @SerialName("activity_synced")
    data class ActivitySynced(val day: String, val steps: Long, val cardioMinutes: Int, val avgHeartRate: Int? = null) : Event
}

internal val Event.typeName: String
    get() = when (this) {
        is Event.WorkoutStarted -> "workout_started"
        is Event.SetLogged -> "set_logged"
        is Event.SetUnlogged -> "set_unlogged"
        is Event.WorkoutFinished -> "workout_finished"
        is Event.WorkoutDiscarded -> "workout_discarded"
        is Event.WorkoutDeleted -> "workout_deleted"
        is Event.BodyLogged -> "body_logged"
        is Event.BodyDeleted -> "body_deleted"
        is Event.ActivitySynced -> "activity_synced"
    }

/** Events say which kind they are under "event", because set_logged has a field named "type". */
internal val eventJson = kotlinx.serialization.json.Json { classDiscriminator = "event"; ignoreUnknownKeys = true }
