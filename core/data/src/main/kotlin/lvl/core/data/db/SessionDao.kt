package lvl.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    @Insert
    suspend fun append(event: EventEntity): Long

    @Query("SELECT * FROM event ORDER BY id")
    suspend fun events(): List<EventEntity>

    @Query("SELECT * FROM event WHERE type IN (:types) ORDER BY id")
    fun observeEventsOfType(types: List<String>): Flow<List<EventEntity>>

    @Insert
    suspend fun insertEvents(events: List<EventEntity>)

    @Query("DELETE FROM event")
    suspend fun clearEvents()

    @Upsert
    suspend fun upsertWorkout(w: WorkoutEntity)

    @Upsert
    suspend fun upsertSets(sets: List<WorkoutSetEntity>)

    @Query("SELECT * FROM workout WHERE id = :id")
    suspend fun workout(id: String): WorkoutEntity?

    @Query("SELECT * FROM workout WHERE status = 'ACTIVE' ORDER BY startedAt DESC LIMIT 1")
    fun observeActive(): Flow<WorkoutEntity?>

    @Query("SELECT * FROM workout WHERE status = 'ACTIVE' ORDER BY startedAt DESC LIMIT 1")
    suspend fun active(): WorkoutEntity?

    @Query("SELECT * FROM workout_set WHERE workoutId = :workoutId ORDER BY slot, position")
    fun observeSets(workoutId: String): Flow<List<WorkoutSetEntity>>

    @Query("SELECT * FROM workout_set WHERE workoutId = :workoutId ORDER BY slot, position")
    suspend fun sets(workoutId: String): List<WorkoutSetEntity>

    @Query("SELECT * FROM workout_set WHERE id = :id")
    suspend fun set(id: String): WorkoutSetEntity?

    @Query("DELETE FROM workout_set WHERE id = :id")
    suspend fun deleteSet(id: String)

    @Query("UPDATE workout SET restEndsAt = :at WHERE id = :id")
    suspend fun setRestEndsAt(id: String, at: Long?)

    /** Done sets of an exercise in the most recent finished workout that has any, in order. */
    @Query(
        """
        SELECT s.* FROM workout_set s WHERE s.done = 1 AND s.exerciseId = :exerciseId AND s.workoutId = (
            SELECT w.id FROM workout w JOIN workout_set x ON x.workoutId = w.id
            WHERE w.status = 'FINISHED' AND x.exerciseId = :exerciseId AND x.done = 1
            ORDER BY w.startedAt DESC LIMIT 1
        ) ORDER BY s.slot, s.position
        """,
    )
    suspend fun lastSets(exerciseId: String): List<WorkoutSetEntity>

    /** Done sets that may count toward PRs: finished or active live/imported workouts, warm-ups excluded. */
    @Query(
        """
        SELECT s.* FROM workout_set s JOIN workout w ON w.id = s.workoutId
        WHERE s.exerciseId = :exerciseId AND s.done = 1 AND s.type != 'WARMUP'
          AND w.source != 'PLANNED' AND w.status != 'DISCARDED' AND s.id != :excludeSetId
          AND s.weightKg IS NOT NULL AND s.reps IS NOT NULL
        """,
    )
    suspend fun prCandidates(exerciseId: String, excludeSetId: String): List<WorkoutSetEntity>

    @Query("SELECT * FROM workout WHERE status = 'FINISHED' ORDER BY startedAt DESC")
    fun observeFinished(): Flow<List<WorkoutEntity>>

    @Query("SELECT * FROM workout WHERE status = 'FINISHED' ORDER BY startedAt DESC LIMIT 1")
    suspend fun lastFinished(): WorkoutEntity?

    @Query("DELETE FROM workout")
    suspend fun clearWorkouts()

    @Query("DELETE FROM workout WHERE id = :id")
    suspend fun deleteWorkout(id: String)

    /** Every done set of every finished workout, oldest first. Feeds history, charts, records and stats. */
    @Query(
        """
        SELECT s.* FROM workout_set s JOIN workout w ON w.id = s.workoutId
        WHERE w.status = 'FINISHED' AND s.done = 1 ORDER BY w.startedAt, s.slot, s.position
        """,
    )
    fun observeFinishedSets(): Flow<List<WorkoutSetEntity>>
}
