package lvl.core.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ActivityDao {
    @Query("SELECT * FROM activity_day ORDER BY day")
    fun observeAll(): Flow<List<ActivityDayEntity>>

    @Query("SELECT * FROM activity_day WHERE day = :day")
    suspend fun get(day: String): ActivityDayEntity?

    @Upsert
    suspend fun upsert(d: ActivityDayEntity)

    @Query("DELETE FROM activity_day")
    suspend fun clear()
}
