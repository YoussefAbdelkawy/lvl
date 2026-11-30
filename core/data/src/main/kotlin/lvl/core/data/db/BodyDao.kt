package lvl.core.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface BodyDao {
    @Query("SELECT * FROM body_metric ORDER BY at")
    fun observeAll(): Flow<List<BodyMetricEntity>>

    @Upsert
    suspend fun upsert(m: BodyMetricEntity)

    @Query("DELETE FROM body_metric WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM body_metric")
    suspend fun clear()
}
