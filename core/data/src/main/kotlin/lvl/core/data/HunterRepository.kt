package lvl.core.data

import androidx.room.withTransaction
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import lvl.core.data.db.ActivityDao
import lvl.core.data.db.LvlDatabase
import lvl.core.model.Exercise
import lvl.core.stats.ActivityDay
import lvl.core.stats.HunterState
import lvl.core.stats.SetRecord
import lvl.core.stats.StatEngine

/** Feeds the stat engine from the event-derived tables. Nothing about stats is stored: it is recomputed. */
@Singleton
class HunterRepository @Inject constructor(
    private val db: LvlDatabase,
    private val history: HistoryRepository,
    private val exercises: ExerciseRepository,
    private val activityDao: ActivityDao,
    private val log: EventLog,
    private val clock: Clock,
) {
    fun observeActivity(): Flow<List<ActivityDay>> = activityDao.observeAll().map { list ->
        list.map { ActivityDay(LocalDate.parse(it.day), it.steps, it.cardioMinutes, it.avgHeartRate) }
    }

    /** Records the days that changed since the last sync. Health Connect is read elsewhere (it is Android-only). */
    suspend fun sync(days: List<ActivityDay>) = db.withTransaction {
        days.forEach { d ->
            val old = activityDao.get(d.day.toString())
            if (old == null || old.steps != d.steps || old.cardioMinutes != d.cardioMinutes || old.avgHeartRate != d.avgHeartRate) {
                log.record(Event.ActivitySynced(d.day.toString(), d.steps, d.cardioMinutes, d.avgHeartRate))
            }
        }
    }

    /** The engine's input: every done set of every finished workout, on the day it happened where it happened. */
    fun observeRecords(): Flow<List<SetRecord>> = combine(history.observeWorkouts(), exercises.observeAll()) { workouts, ex ->
        toRecords(workouts, ex.associateBy { it.id })
    }

    fun observeState(): Flow<HunterState> = combine(observeRecords(), observeActivity()) { sets, activity ->
        StatEngine.compute(sets, activity, LocalDate.now(clock.withZone(ZoneId.systemDefault())))
    }.flowOn(Dispatchers.Default)

    companion object {
        fun toRecords(workouts: List<LoggedWorkout>, exercises: Map<String, Exercise>): List<SetRecord> = workouts.flatMap { w ->
            val day = Instant.ofEpochMilli(w.workout.startedAt).atZone(ZoneId.of(w.workout.zone)).toLocalDate()
            w.sets.mapNotNull { s ->
                val e = exercises[s.exerciseId] ?: return@mapNotNull null
                SetRecord(day, e.id, e.feeds, e.primary, e.secondary, s.type, w.workout.source, s.weightKg, s.reps, s.seconds, s.meters)
            }
        }.sortedBy { it.day }
    }
}
