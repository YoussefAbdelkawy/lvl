package lvl.core.data

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import lvl.core.data.db.RoutineDao
import lvl.core.data.db.RoutineEntity
import lvl.core.model.Routine

@Singleton
class RoutineRepository @Inject constructor(private val dao: RoutineDao) {

    fun observeAll(): Flow<List<Routine>> = combine(dao.observeRoutines(), dao.observeDays()) { routines, days ->
        val byRoutine = days.groupBy { it.routineId }
        routines.map { it.toModel(byRoutine[it.id].orEmpty()) }
    }

    suspend fun all(): List<Routine> = observeAll().first()

    suspend fun get(id: Long): Routine? = dao.routine(id)?.toModel(dao.days(id))

    /** Saves the routine and its days. Returns its id. The first routine saved becomes the active one. */
    suspend fun save(routine: Routine): Long {
        val existing = if (routine.id != 0L) dao.routine(routine.id) else null
        val entity = RoutineEntity(
            id = routine.id,
            name = routine.name,
            notes = routine.notes,
            active = existing?.active ?: routine.active,
            createdAt = existing?.createdAt ?: System.currentTimeMillis(),
        )
        val id = dao.save(entity, routine.days.map { it.toEntity() })
        if (routine.active) dao.setActive(id)
        return id
    }

    suspend fun setActive(id: Long) = dao.setActive(id)

    suspend fun delete(id: Long) = dao.delete(id)
}
