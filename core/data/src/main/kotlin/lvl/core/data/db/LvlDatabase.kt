package lvl.core.data.db

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        ExerciseEntity::class, RoutineEntity::class, RoutineDayEntity::class,
        EventEntity::class, WorkoutEntity::class, WorkoutSetEntity::class, BodyMetricEntity::class, ActivityDayEntity::class,
    ],
    version = 6,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
    ],
)
abstract class LvlDatabase : RoomDatabase() {
    abstract fun exercises(): ExerciseDao
    abstract fun routines(): RoutineDao
    abstract fun sessions(): SessionDao
    abstract fun body(): BodyDao
    abstract fun activity(): ActivityDao
}
