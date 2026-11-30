package lvl.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseDao {
    @Query("SELECT * FROM exercise ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercise")
    suspend fun all(): List<ExerciseEntity>

    @Query("SELECT * FROM exercise WHERE id = :id")
    suspend fun get(id: String): ExerciseEntity?

    @Query("SELECT * FROM exercise WHERE custom = 1")
    suspend fun customs(): List<ExerciseEntity>

    @Query("DELETE FROM exercise WHERE custom = 1")
    suspend fun deleteCustom()

    @Query("SELECT COUNT(*) FROM exercise WHERE custom = 0")
    suspend fun builtInCount(): Int

    @Upsert
    suspend fun upsert(items: List<ExerciseEntity>)
}

@Dao
interface RoutineDao {
    @Query("SELECT * FROM routine ORDER BY active DESC, createdAt DESC")
    fun observeRoutines(): Flow<List<RoutineEntity>>

    @Query("SELECT * FROM routine_day ORDER BY routineId, position")
    fun observeDays(): Flow<List<RoutineDayEntity>>

    @Query("SELECT * FROM routine")
    suspend fun allRoutines(): List<RoutineEntity>

    @Query("SELECT * FROM routine_day ORDER BY routineId, position")
    suspend fun allDays(): List<RoutineDayEntity>

    @Query("DELETE FROM routine")
    suspend fun deleteAll()

    @Insert
    suspend fun insertDayEntities(days: List<RoutineDayEntity>)

    @Query("SELECT * FROM routine WHERE id = :id")
    suspend fun routine(id: Long): RoutineEntity?

    @Query("SELECT * FROM routine_day WHERE routineId = :routineId ORDER BY position")
    suspend fun days(routineId: Long): List<RoutineDayEntity>

    @Insert
    suspend fun insert(routine: RoutineEntity): Long

    @Upsert
    suspend fun upsert(routine: RoutineEntity)

    @Insert
    suspend fun insertDays(days: List<RoutineDayEntity>)

    @Query("DELETE FROM routine_day WHERE routineId = :routineId")
    suspend fun deleteDays(routineId: Long)

    @Query("DELETE FROM routine WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE routine SET active = (id = :id)")
    suspend fun setActive(id: Long)

    /** Replaces a routine and all its days in one go. Returns the routine id. */
    @Transaction
    suspend fun save(routine: RoutineEntity, days: List<RoutineDayEntity>): Long {
        val id = if (routine.id == 0L) insert(routine) else routine.id.also { upsert(routine) }
        deleteDays(id)
        insertDays(days.mapIndexed { i, d -> d.copy(id = 0, routineId = id, position = i) })
        return id
    }
}
