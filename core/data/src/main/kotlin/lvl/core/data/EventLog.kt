package lvl.core.data

import androidx.room.withTransaction
import java.time.Clock
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import lvl.core.data.db.ActivityDao
import lvl.core.data.db.ActivityDayEntity
import lvl.core.data.db.BodyDao
import lvl.core.data.db.BodyMetricEntity
import lvl.core.data.db.EventEntity
import lvl.core.data.db.LvlDatabase
import lvl.core.data.db.SessionDao
import lvl.core.data.db.WorkoutEntity
import lvl.core.data.db.WorkoutSetEntity
import lvl.core.model.WorkoutStatus

/**
 * The append-only log of training facts and the one place that turns them into the derived tables.
 * Live writes and [rebuild] share [project], so the two can never disagree. Callers wrap [record] in a transaction
 * together with any draft writes of their own.
 */
@Singleton
class EventLog @Inject constructor(
    private val db: LvlDatabase,
    private val sessions: SessionDao,
    private val body: BodyDao,
    private val activity: ActivityDao,
    private val clock: Clock,
) {
    private fun zone() = ZoneId.systemDefault().id

    suspend fun record(e: Event) {
        sessions.append(EventEntity(type = e.typeName, at = clock.millis(), zone = zone(), payload = eventJson.encodeToString(Event.serializer(), e)))
        project(e)
    }

    /**
     * Rebuilds every derived table from the log alone. Draft values of an open workout are lost, which is why it is
     * only for recovery, restore and tests that prove the log is complete.
     */
    suspend fun rebuild() = db.withTransaction {
        sessions.clearWorkouts()
        body.clear()
        activity.clear()
        sessions.events().forEach { project(eventJson.decodeFromString(Event.serializer(), it.payload)) }
    }

    private suspend fun project(e: Event) {
        val dao = sessions
        when (e) {
            is Event.WorkoutStarted -> if (dao.workout(e.workoutId) == null) dao.upsertWorkout(
                WorkoutEntity(e.workoutId, e.routineId, e.routineDayId, e.name, e.startedAt, null, zone(), e.source, WorkoutStatus.ACTIVE.name, null),
            )
            is Event.SetLogged -> {
                val existing = dao.set(e.setId)
                dao.upsertSets(
                    listOf(
                        (existing ?: WorkoutSetEntity(e.setId, e.workoutId, e.slot, e.position, e.exerciseId, e.type, null, null, null, null, false, null, null, 0, false, "")).copy(
                            exerciseId = e.exerciseId, type = e.type, reps = e.reps, weightKg = e.weightKg, seconds = e.seconds,
                            meters = e.meters, done = true, doneAt = e.doneAt, isPr = e.isPr,
                        ),
                    ),
                )
            }
            is Event.SetUnlogged -> dao.set(e.setId)?.let { dao.upsertSets(listOf(it.copy(done = false, doneAt = null, isPr = false))) }
            is Event.WorkoutFinished -> dao.workout(e.workoutId)?.let { w ->
                dao.sets(w.id).filter { !it.done }.forEach { dao.deleteSet(it.id) }
                dao.upsertWorkout(w.copy(status = WorkoutStatus.FINISHED.name, endedAt = e.endedAt, restEndsAt = null))
            }
            is Event.WorkoutDiscarded -> dao.workout(e.workoutId)?.let { dao.upsertWorkout(it.copy(status = WorkoutStatus.DISCARDED.name, restEndsAt = null)) }
            is Event.WorkoutDeleted -> dao.deleteWorkout(e.workoutId)
            is Event.BodyLogged -> body.upsert(BodyMetricEntity(e.id, e.kind, e.value, e.at))
            is Event.BodyDeleted -> body.delete(e.id)
            is Event.ActivitySynced -> activity.upsert(
                ActivityDayEntity(
                    e.day, e.steps, e.cardioMinutes, e.avgHeartRate, e.sleepMinutes, e.hrvMs, e.restingHr,
                    e.bedtimeMinute, e.awakeMinutes, e.deepRemMinutes,
                ),
            )
            // Read straight from the log by QuestRepository: no derived table.
            is Event.QuestPicked, is Event.QuestsRerolled, is Event.QuestsSkipped, is Event.QuestClaimed -> Unit
            // Read straight from the log by GearRepository: no derived table.
            is Event.GateRun, is Event.GearEquipped, is Event.GearUnequipped, is Event.GearSalvaged, is Event.GearReattuned, is Event.GearRefined, is Event.GearRerolled -> Unit
        }
    }
}
