package lvl.core.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [ExerciseEntity::class, RoutineEntity::class, RoutineDayEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class LvlDatabase : RoomDatabase() {
    abstract fun exercises(): ExerciseDao
    abstract fun routines(): RoutineDao
}
