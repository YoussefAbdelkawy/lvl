package lvl.core.data

import androidx.room.withTransaction
import java.time.Clock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import lvl.core.data.db.BodyDao
import lvl.core.data.db.LvlDatabase
import lvl.core.model.BodyEntry
import lvl.core.model.BodyMetric

@Singleton
class BodyRepository @Inject constructor(
    private val db: LvlDatabase,
    private val dao: BodyDao,
    private val log: EventLog,
    private val clock: Clock,
) {
    /** Every entry, oldest first. Unknown kinds (from a newer backup) are skipped. */
    fun observeAll(): Flow<List<BodyEntry>> = dao.observeAll().map { list ->
        list.mapNotNull { e -> BodyMetric.entries.firstOrNull { it.name == e.kind }?.let { BodyEntry(e.id, it, e.value, e.at) } }
    }

    /** [value] in stored units (kg, cm, %). */
    suspend fun log(metric: BodyMetric, value: Double, at: Long = clock.millis()) = db.withTransaction {
        require(value > 0 && value < 1000) { "out of range" }
        log.record(Event.BodyLogged(UUID.randomUUID().toString(), metric.name, value, at))
    }

    suspend fun delete(id: String) = db.withTransaction { log.record(Event.BodyDeleted(id)) }
}
