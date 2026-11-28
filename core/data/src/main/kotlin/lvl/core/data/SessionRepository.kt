package lvl.core.data

import androidx.room.withTransaction
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import lvl.core.data.db.EventEntity
import lvl.core.data.db.LvlDatabase
import lvl.core.data.db.SessionDao
import lvl.core.data.db.WorkoutEntity
import lvl.core.data.db.WorkoutSetEntity
import lvl.core.model.Exercise
import lvl.core.model.PlannedExercise
import lvl.core.model.Routine
import lvl.core.model.SetType
import lvl.core.model.Workout
import lvl.core.model.WorkoutSet
import lvl.core.model.WorkoutSource
import lvl.core.model.WorkoutStatus
import lvl.core.model.WeightUnit
import lvl.core.stats.Plates
import lvl.core.stats.Swaps
import lvl.core.stats.Warmups
import lvl.core.stats.e1rm
import lvl.core.stats.isPr

data class ActiveSession(val workout: Workout, val sets: List<WorkoutSet>)

data class LogResult(val isPr: Boolean, val restEndsAt: Long?)

/** Which day of which routine is up next. */
data class NextDay(val routine: Routine, val dayIndex: Int) {
    val day get() = routine.days[dayIndex]
}

/**
 * Everything about a workout in progress. Every change is written to Room at once, so a killed app
 * resumes exactly where it was. Facts (a set done, a workout finished) also go into the event log.
 */
@Singleton
class SessionRepository @Inject constructor(
    private val db: LvlDatabase,
    private val dao: SessionDao,
    private val routines: RoutineRepository,
    private val exercises: ExerciseRepository,
    private val clock: Clock,
) {
    private fun now() = clock.millis()
    private fun zone() = ZoneId.systemDefault().id
    private fun newId() = UUID.randomUUID().toString()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeActive(): Flow<ActiveSession?> = dao.observeActive().flatMapLatest { w ->
        if (w == null) flowOf(null) else dao.observeSets(w.id).map { sets -> ActiveSession(w.toModel(), sets.map { it.toModel() }) }
    }

    /** Finished workouts, newest first. */
    fun observeHistory(): Flow<List<Workout>> = dao.observeFinished().map { list -> list.map { it.toModel() } }

    suspend fun active(): ActiveSession? = dao.active()?.let { w -> ActiveSession(w.toModel(), dao.sets(w.id).map { it.toModel() }) }

    /** Today's day of the active routine: a day pinned to today, else the next unpinned one in rotation. */
    suspend fun nextDay(today: LocalDate = LocalDate.now(clock.withZone(ZoneId.systemDefault()))): NextDay? {
        val routine = routines.all().firstOrNull { it.active } ?: return null
        if (routine.days.isEmpty()) return null
        routine.days.indexOfFirst { today.dayOfWeek in it.weekdays }.takeIf { it >= 0 }?.let { return NextDay(routine, it) }
        val rotation = routine.days.indices.filter { routine.days[it].weekdays.isEmpty() }
        if (rotation.isEmpty()) {
            // Everything is pinned and nothing is today: offer the next pinned day.
            val next = (1..7).map { today.plusDays(it.toLong()).dayOfWeek }
                .firstNotNullOf { d -> routine.days.indexOfFirst { d in it.weekdays }.takeIf { it >= 0 } }
            return NextDay(routine, next)
        }
        val lastDayId = dao.lastFinished()?.takeIf { it.routineId == routine.id }?.routineDayId
        val lastIndex = routine.days.indexOfFirst { it.id == lastDayId }
        return NextDay(routine, rotation.firstOrNull { it > lastIndex } ?: rotation.first())
    }

    /** Starts a workout from a routine day, or an empty one. Never starts a second one: returns the open one instead. */
    suspend fun start(next: NextDay?): String = db.withTransaction {
        dao.active()?.let { return@withTransaction it.id }
        val id = newId()
        val started = now()
        val day = next?.day
        val event = Event.WorkoutStarted(id, next?.routine?.id, day?.id, day?.name ?: "Workout", WorkoutSource.LIVE.name, started)
        record(event)
        dao.upsertSets(day?.exercises.orEmpty().flatMapIndexed { slot, pe -> prefill(id, slot, pe) })
        id
    }

    /**
     * The sets a planned exercise starts with: each one copies the same set from last time
     * (weight and reps), falling back to the plan. Warm-ups keep the plan's values.
     */
    private suspend fun prefill(workoutId: String, slot: Int, pe: PlannedExercise): List<WorkoutSetEntity> {
        val last = dao.lastSets(pe.exerciseId).filter { it.type != SetType.WARMUP.name }
        var working = 0
        return pe.sets.mapIndexed { i, ps ->
            val prev = if (ps.type == SetType.WARMUP) null else (last.getOrNull(working) ?: last.lastOrNull()).also { working++ }
            WorkoutSetEntity(
                id = newId(), workoutId = workoutId, slot = slot, position = i, exerciseId = pe.exerciseId,
                type = ps.type.name,
                reps = prev?.reps ?: ps.reps,
                weightKg = prev?.weightKg ?: ps.weightKg,
                seconds = prev?.seconds ?: ps.seconds,
                meters = prev?.meters ?: ps.meters,
                done = false, doneAt = null, supersetGroup = pe.supersetGroup, restSeconds = pe.restSeconds,
                isPr = false, note = pe.notes,
            )
        }
    }

    /** Marks a set done. PRs only count for live sessions and never for warm-ups. */
    suspend fun logSet(setId: String): LogResult = db.withTransaction {
        val s = dao.set(setId) ?: return@withTransaction LogResult(false, null)
        val w = dao.workout(s.workoutId) ?: return@withTransaction LogResult(false, null)
        val pr = w.source == WorkoutSource.LIVE.name && s.type != SetType.WARMUP.name && s.weightKg != null && s.reps != null &&
            isPr(s.weightKg, s.reps, dao.prCandidates(s.exerciseId, s.id).maxOfOrNull { e1rm(it.weightKg!!, it.reps!!) })
        val at = now()
        record(s.copy(isPr = pr).toLogged(at))
        val all = dao.sets(w.id)
        val nextSlotSameSuperset = s.supersetGroup != null &&
            all.any { it.slot > s.slot && it.supersetGroup == s.supersetGroup && !it.done }
        val restEnds = if (nextSlotSameSuperset || s.restSeconds <= 0) null else at + s.restSeconds * 1000L
        dao.setRestEndsAt(w.id, restEnds)
        LogResult(pr, restEnds)
    }

    suspend fun unlogSet(setId: String) = db.withTransaction {
        val s = dao.set(setId) ?: return@withTransaction
        if (s.done) record(Event.SetUnlogged(s.workoutId, s.id))
    }

    /** From the lock screen: logs the first set not yet done. */
    suspend fun logNextSet(): LogResult? {
        val w = dao.active() ?: return null
        val next = dao.sets(w.id).firstOrNull { !it.done } ?: return null
        return logSet(next.id)
    }

    /**
     * Changes a set's values. Later sets of the same exercise that are not done yet inherit the change
     * (warm-ups only pass it to warm-ups, working sets to working sets).
     */
    suspend fun updateSet(setId: String, reps: Int? = null, weightKg: Double? = null, seconds: Int? = null, meters: Int? = null) =
        db.withTransaction {
            val s = dao.set(setId) ?: return@withTransaction
            fun WorkoutSetEntity.apply() = copy(
                reps = reps ?: this.reps, weightKg = weightKg ?: this.weightKg,
                seconds = seconds ?: this.seconds, meters = meters ?: this.meters,
            )
            val updated = s.apply()
            if (s.done) record(updated.toLogged(s.doneAt ?: now())) else dao.upsertSets(listOf(updated))
            val warm = s.type == SetType.WARMUP.name
            val later = dao.sets(s.workoutId).filter {
                it.slot == s.slot && it.position > s.position && !it.done && (it.type == SetType.WARMUP.name) == warm
            }
            dao.upsertSets(later.map { it.apply() })
        }

    suspend fun setType(setId: String, type: SetType) = db.withTransaction {
        val s = dao.set(setId) ?: return@withTransaction
        val updated = s.copy(type = type.name)
        if (s.done) record(updated.toLogged(s.doneAt ?: now())) else dao.upsertSets(listOf(updated))
    }

    suspend fun addSet(workoutId: String, slot: Int) = db.withTransaction {
        val inSlot = dao.sets(workoutId).filter { it.slot == slot }
        val last = inSlot.lastOrNull() ?: return@withTransaction
        dao.upsertSets(listOf(last.copy(id = newId(), position = last.position + 1, done = false, doneAt = null, isPr = false, type = SetType.WORKING.name)))
    }

    suspend fun removeSet(setId: String) = db.withTransaction {
        val s = dao.set(setId) ?: return@withTransaction
        if (s.done) record(Event.SetUnlogged(s.workoutId, s.id))
        dao.deleteSet(s.id)
    }

    suspend fun addExercise(workoutId: String, exercise: Exercise, restSeconds: Int) = db.withTransaction {
        val slot = (dao.sets(workoutId).maxOfOrNull { it.slot } ?: -1) + 1
        val planned = PlannedExercise(exercise.id, List(3) { lvl.core.model.PlannedSet(reps = 10) }, restSeconds = restSeconds)
        dao.upsertSets(prefill(workoutId, slot, planned))
    }

    /**
     * "Machine busy": the sets of [slot] not done yet move to [to] in a new slot right after it.
     * Weights come from the user's own history with [to] when there is some, else are converted between equipment.
     */
    suspend fun swap(workoutId: String, slot: Int, to: Exercise, unit: WeightUnit) = db.withTransaction {
        val all = dao.sets(workoutId)
        val open = all.filter { it.slot == slot && !it.done }
        if (open.isEmpty()) return@withTransaction
        val from = exercises.get(open.first().exerciseId)
        val history = dao.lastSets(to.id).filter { it.type != SetType.WARMUP.name }
        val step = unit.toKg(if (unit == WeightUnit.KG) 2.5 else 5.0)
        val target = if (open.size == all.count { it.slot == slot }) slot else slot + 1
        if (target != slot) dao.upsertSets(all.filter { it.slot > slot }.map { it.copy(slot = it.slot + 1) })
        dao.upsertSets(
            open.mapIndexed { i, s ->
                val mine = history.getOrNull(i) ?: history.lastOrNull()
                s.copy(
                    slot = target, position = i, exerciseId = to.id,
                    weightKg = mine?.weightKg ?: s.weightKg?.let { w -> from?.let { Swaps.convert(w, it.equipment, to.equipment, step) } },
                    reps = mine?.reps ?: s.reps,
                    supersetGroup = if (target == slot) s.supersetGroup else null,
                )
            },
        )
    }

    /** One tap: ramp-up warm-ups before the first working set of [slot]. Replaces warm-ups not done yet. */
    suspend fun addWarmups(workoutId: String, slot: Int, unit: WeightUnit) = db.withTransaction {
        val inSlot = dao.sets(workoutId).filter { it.slot == slot }
        val work = inSlot.firstOrNull { it.type != SetType.WARMUP.name } ?: return@withTransaction
        val weight = work.weightKg ?: return@withTransaction
        val ex = exercises.get(work.exerciseId) ?: return@withTransaction
        val barbell = ex.equipment in setOf(lvl.core.model.Equipment.BARBELL, lvl.core.model.Equipment.SMITH, lvl.core.model.Equipment.EZ_BAR, lvl.core.model.Equipment.TRAP_BAR)
        val step = unit.toKg(Plates.step(unit))
        val ramp = Warmups.generate(weight, Warmups.isCompound(ex.name), if (barbell) unit.toKg(Plates.BAR.getValue(unit)) else null, step)
        if (ramp.isEmpty()) return@withTransaction
        inSlot.filter { it.type == SetType.WARMUP.name && !it.done }.forEach { dao.deleteSet(it.id) }
        val kept = dao.sets(workoutId).filter { it.slot == slot }
        val warm = ramp.map { r ->
            work.copy(id = newId(), type = SetType.WARMUP.name, weightKg = r.weightKg, reps = r.reps, done = false, doneAt = null, isPr = false, restSeconds = 60)
        }
        dao.upsertSets((warm + kept).mapIndexed { i, s -> s.copy(position = i) })
    }

    suspend fun setRest(workoutId: String, endsAt: Long?) = dao.setRestEndsAt(workoutId, endsAt)

    /** Ends the workout. Sets never done are dropped; a workout with nothing done is discarded instead. */
    suspend fun finish(workoutId: String): Boolean = db.withTransaction {
        if (dao.sets(workoutId).none { it.done }) {
            record(Event.WorkoutDiscarded(workoutId))
            false
        } else {
            record(Event.WorkoutFinished(workoutId, now()))
            true
        }
    }

    suspend fun discard(workoutId: String) = db.withTransaction { record(Event.WorkoutDiscarded(workoutId)) }

    /** Removes a finished workout from history (its sets go with it). Kept in the log as a fact of its own. */
    suspend fun delete(workoutId: String) = db.withTransaction { record(Event.WorkoutDeleted(workoutId)) }

    /**
     * "Did it as planned": one tap logs the whole day after the fact, prefilled like a live session.
     * Source PLANNED: full quest credit, 90% stat XP, never a PR. Returns the workout id.
     */
    suspend fun logAsPlanned(next: NextDay, at: Long = now()): String = db.withTransaction {
        val id = newId()
        val day = next.day
        record(Event.WorkoutStarted(id, next.routine.id, day.id, day.name, WorkoutSource.PLANNED.name, at))
        val sets = day.exercises.flatMapIndexed { slot, pe -> prefill(id, slot, pe) }
        dao.upsertSets(sets)
        sets.forEach { record(it.toLogged(at)) }
        record(Event.WorkoutFinished(id, at))
        id
    }

    suspend fun workout(id: String): ActiveSession? = dao.workout(id)?.let { ActiveSession(it.toModel(), dao.sets(id).map { s -> s.toModel() }) }

    // --- event log -----------------------------------------------------------------------------------

    private suspend fun record(e: Event) {
        dao.append(EventEntity(type = e.typeName, at = now(), zone = zone(), payload = eventJson.encodeToString(Event.serializer(), e)))
        project(e)
    }

    /** Applies one event to the derived tables. The same code serves live use and [rebuild]. */
    private suspend fun project(e: Event) {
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
        }
    }

    /**
     * Rebuilds workouts and sets from the event log alone. Draft values of an open workout are lost, which is
     * why it is only for recovery and for tests that prove the log is complete.
     */
    suspend fun rebuild() = db.withTransaction {
        dao.clearWorkouts()
        dao.events().forEach { project(eventJson.decodeFromString(Event.serializer(), it.payload)) }
    }

    private fun WorkoutSetEntity.toLogged(at: Long) =
        Event.SetLogged(workoutId, id, slot, position, exerciseId, type, reps, weightKg, seconds, meters, isPr, at)
}

internal fun WorkoutEntity.toModel() = Workout(
    id, routineId, routineDayId, name, startedAt, endedAt, zone, WorkoutSource.valueOf(source), WorkoutStatus.valueOf(status), restEndsAt,
)

internal fun WorkoutSetEntity.toModel() = WorkoutSet(
    id, workoutId, slot, position, exerciseId, SetType.valueOf(type), reps, weightKg, seconds, meters, done, doneAt, supersetGroup, restSeconds, isPr, note,
)
