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
