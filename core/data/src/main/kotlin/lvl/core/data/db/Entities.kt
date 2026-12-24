package lvl.core.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "exercise")
data class ExerciseEntity(
    @PrimaryKey val id: String,
    val name: String,
    val equipment: String,
    /** Comma-separated Muscle names. */
    val primary: String,
    val secondary: String,
    val tracking: String,
    val feeds: String,
    val description: String,
    /** JSON list of steps. */
    val instructions: String,
    val custom: Boolean,
)

@Entity(tableName = "routine")
data class RoutineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val notes: String,
    val active: Boolean,
    val createdAt: Long,
)

@Entity(
    tableName = "routine_day",
    foreignKeys = [ForeignKey(RoutineEntity::class, ["id"], ["routineId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("routineId")],
)
data class RoutineDayEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val routineId: Long,
    val position: Int,
    val name: String,
    /** Bit (1 shl (DayOfWeek.value - 1)) per pinned weekday. */
    val weekdays: Int,
    /** JSON list of PlannedExercise. */
    val exercises: String,
)

/** The append-only log of training facts. Every derived table can be rebuilt from it. */
@Entity(tableName = "event", indices = [Index("type"), Index("at")])
data class EventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val at: Long,
    val zone: String,
    /** JSON of the matching class in Events.kt. */
    val payload: String,
)

@Entity(tableName = "workout", indices = [Index("status"), Index("startedAt")])
data class WorkoutEntity(
    @PrimaryKey val id: String,
    val routineId: Long?,
    val routineDayId: Long?,
    val name: String,
    val startedAt: Long,
    val endedAt: Long?,
    val zone: String,
    val source: String,
    val status: String,
    val restEndsAt: Long?,
)

@Entity(
    tableName = "workout_set",
    foreignKeys = [ForeignKey(WorkoutEntity::class, ["id"], ["workoutId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("workoutId"), Index("exerciseId")],
)
data class WorkoutSetEntity(
    @PrimaryKey val id: String,
    val workoutId: String,
    val slot: Int,
    val position: Int,
    val exerciseId: String,
    val type: String,
    val reps: Int?,
    val weightKg: Double?,
    val seconds: Int?,
    val meters: Int?,
    val done: Boolean,
    val doneAt: Long?,
    val supersetGroup: Int?,
    val restSeconds: Int,
    val isPr: Boolean,
    val note: String,
)

/** Bodyweight and measurements, derived from body_logged events. Values are kg, cm or %. */
@Entity(tableName = "body_metric", indices = [Index("kind", "at")])
data class BodyMetricEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val value: Double,
    val at: Long,
)

/** Health Connect activity per day (ISO date), derived from activity_synced events. */
@Entity(tableName = "activity_day")
data class ActivityDayEntity(
    @PrimaryKey val day: String,
    val steps: Long,
    val cardioMinutes: Int,
    val avgHeartRate: Int?,
    val sleepMinutes: Int? = null,
    val hrvMs: Double? = null,
    val restingHr: Int? = null,
    val bedtimeMinute: Int? = null,
    val awakeMinutes: Int? = null,
    val deepRemMinutes: Int? = null,
)
