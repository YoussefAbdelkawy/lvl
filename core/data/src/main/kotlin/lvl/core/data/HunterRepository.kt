package lvl.core.data

import androidx.room.withTransaction
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import lvl.core.data.db.ActivityDayEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import lvl.core.data.db.ActivityDao
import lvl.core.data.db.LvlDatabase
import lvl.core.model.Exercise
import lvl.core.model.WorkoutSource
import lvl.core.stats.ActivityDay
import lvl.core.stats.DayContext
import lvl.core.stats.HunterState
import lvl.core.stats.SetRecord
import lvl.core.stats.StatEngine

/** The hunter just before and just after a workout. Null when the workout is unknown. */
data class Gains(val before: HunterState?, val after: HunterState?)

/** Feeds the stat engine from the event-derived tables. Nothing about stats is stored: it is recomputed. */
@Singleton
class HunterRepository @Inject constructor(
    private val db: LvlDatabase,
    private val history: HistoryRepository,
    private val exercises: ExerciseRepository,
    private val activityDao: ActivityDao,
    private val log: EventLog,
    private val clock: Clock,
    private val settings: SettingsRepository,
) {
    fun observeActivity(): Flow<List<ActivityDay>> = activityDao.observeAll().map { list ->
        list.map {
            ActivityDay(
                LocalDate.parse(it.day), it.steps, it.cardioMinutes, it.avgHeartRate, it.sleepMinutes, it.hrvMs, it.restingHr,
                it.bedtimeMinute, it.awakeMinutes, it.deepRemMinutes,
            )
        }
    }

    /** Records the days that changed since the last sync. Health Connect is read elsewhere (it is Android-only). */
    suspend fun sync(days: List<ActivityDay>) = db.withTransaction {
        days.forEach { d ->
            val old = activityDao.get(d.day.toString())
            val new = ActivityDayEntity(
                d.day.toString(), d.steps, d.cardioMinutes, d.avgHeartRate, d.sleepMinutes, d.hrvMs, d.restingHr,
                d.bedtimeMinute, d.awakeMinutes, d.deepRemMinutes,
            )
            if (old != new) {
                log.record(
                    Event.ActivitySynced(
                        d.day.toString(), d.steps, d.cardioMinutes, d.avgHeartRate, d.sleepMinutes, d.hrvMs, d.restingHr,
                        d.bedtimeMinute, d.awakeMinutes, d.deepRemMinutes,
                    ),
                )
            }
        }
    }

    /** The engine's input: every done set of every finished workout, on the day it happened where it happened. */
    fun observeRecords(): Flow<List<SetRecord>> = combine(history.observeWorkouts(), exercises.observeAll()) { workouts, ex ->
        toRecords(workouts, ex.associateBy { it.id })
    }

    /**
     * The hunter now. Re-checked every few minutes as well as on every change, because some buffs end with time
     * (Post-Workout Surge lasts 3 hours).
     */
    fun observeState(): Flow<HunterState> = combine(
        history.observeWorkouts(),
        exercises.observeAll(),
        observeActivity(),
        settings.settings,
        ticker(),
    ) { workouts, ex, activity, s, _ ->
        val now = clock.millis()
        val today = LocalDate.now(clock.withZone(ZoneId.systemDefault()))
        val byId = ex.associateBy { it.id }
        val last = workouts.filter { it.workout.endedAt != null && it.workout.source != WorkoutSource.IMPORT }.maxByOrNull { it.workout.endedAt!! }
        val context = DayContext(
            trainingDaysPerWeek = s.trainingDays.size,
            lastWorkoutEnd = last?.workout?.endedAt,
            now = now,
            lastWorkoutStats = last?.let { StatEngine.statsTrained(toRecords(listOf(it), byId)) }.orEmpty(),
        )
        StatEngine.compute(toRecords(workouts, byId), activity, today, s.profile(today), context)
    }.flowOn(Dispatchers.Default)

    private fun ticker(): Flow<Long> = flow {
        while (true) {
            emit(clock.millis())
            delay(TICK_MILLIS)
        }
    }

    /**
     * The hunter before and after one workout: everything else logged so far, with and without it.
     * For the Results screen. Later workouts are left out of both, so reopening an old result shows what it gave then.
     */
    suspend fun gains(workoutId: String): Gains = withContext(Dispatchers.Default) {
        val all = history.observeWorkouts().first()
        val target = all.firstOrNull { it.workout.id == workoutId } ?: return@withContext Gains(null, null)
        val upTo = all.filter { it.workout.startedAt <= target.workout.startedAt }
        val ex = exercises.all().associateBy { it.id }
        val activity = observeActivity().first()
        val day = Instant.ofEpochMilli(target.workout.startedAt).atZone(ZoneId.of(target.workout.zone)).toLocalDate()
        val upToActivity = activity.filter { it.day <= day }
        val profile = settings.current().profile(day)
        Gains(
            before = StatEngine.compute(toRecords(upTo - target, ex), upToActivity, day, profile),
            after = StatEngine.compute(toRecords(upTo, ex), upToActivity, day, profile),
        )
    }

    companion object {
        private const val TICK_MILLIS = 5 * 60 * 1000L

        fun toRecords(workouts: List<LoggedWorkout>, exercises: Map<String, Exercise>): List<SetRecord> = workouts.flatMap { w ->
            val day = Instant.ofEpochMilli(w.workout.startedAt).atZone(ZoneId.of(w.workout.zone)).toLocalDate()
            w.sets.mapNotNull { s ->
                val e = exercises[s.exerciseId] ?: return@mapNotNull null
                SetRecord(day, e.id, e.feeds, e.primary, e.secondary, s.type, w.workout.source, s.weightKg, s.reps, s.seconds, s.meters)
            }
        }.sortedBy { it.day }
    }
}
