package lvl.core.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import lvl.core.data.db.LvlDatabase
import lvl.core.model.PlannedExercise
import lvl.core.model.PlannedSet
import lvl.core.model.Routine
import lvl.core.model.RoutineDay
import lvl.core.stats.ActivityDay
import lvl.core.stats.Stat
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HunterRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, LvlDatabase::class.java).allowMainThreadQueries().build()
    private val clock = Clock.systemUTC()
    private val log = EventLog(db, db.sessions(), db.body(), db.activity(), clock)
    private val exercises = ExerciseRepository(context, db.exercises(), SettingsRepository(context))
    private val routines = RoutineRepository(db.routines())
    private val sessions = SessionRepository(db, db.sessions(), routines, exercises, clock, log)
    private val hunter = HunterRepository(db, HistoryRepository(db.sessions()), exercises, db.activity(), log, clock, SettingsRepository(context))

    @After fun close() = db.close()

    @Test fun syncOnlyRecordsDaysThatChanged() = runTest {
        val day = LocalDate.of(2026, 11, 1)
        hunter.sync(listOf(ActivityDay(day, 8_000, 30, 140)))
        hunter.sync(listOf(ActivityDay(day, 8_000, 30, 140)))
        assertThat(db.sessions().events().count { it.type == "activity_synced" }).isEqualTo(1)
        hunter.sync(listOf(ActivityDay(day, 9_000, 30, 140)))
        assertThat(db.sessions().events().count { it.type == "activity_synced" }).isEqualTo(2)
        log.rebuild()
        assertThat(hunter.observeActivity().first().single().steps).isEqualTo(9_000)
    }

    @Test fun sleepTimingAndStagesSurviveARebuild() = runTest {
        val day = LocalDate.of(2026, 11, 2)
        val d = ActivityDay(day, 8_000, 0, sleepMinutes = 430, bedtimeMinute = 670, awakeMinutes = 25, deepRemMinutes = 140)
        hunter.sync(listOf(d))
        log.rebuild()
        assertThat(hunter.observeActivity().first().single()).isEqualTo(d)
    }

    @Test fun aLoggedWorkoutRaisesStatsAndBodyGroups() = runTest {
        exercises.seedCatalogue()
        val id = routines.save(Routine(name = "R", active = true, days = listOf(RoutineDay(name = "A", exercises = listOf(
            PlannedExercise("og:0043", List(3) { PlannedSet(reps = 5, weightKg = 100.0) }),
            PlannedExercise("og:0662", List(2) { PlannedSet(reps = 15) }),
        )))))
        val w = sessions.start(NextDay(routines.get(id)!!, 0))
        sessions.active()!!.sets.forEach { sessions.logSet(it.id) }
        sessions.finish(w)
        val state = hunter.observeState().first()
        assertThat(state.stats.getValue(Stat.STR).xp).isGreaterThan(0.0)
        assertThat(state.stats.getValue(Stat.VIT).xp).isGreaterThan(0.0)
        assertThat(state.groups.getValue(lvl.core.model.BodyGroup.LEGS).xp).isGreaterThan(state.groups.getValue(lvl.core.model.BodyGroup.ARMS).xp)
        assertThat(state.level).isAtLeast(1)
        // Just finished, so the trained stats are surging.
        assertThat(state.recovery.effects).contains(lvl.core.stats.StatusEffect.POST_WORKOUT_SURGE)
        assertThat(state.recovery.surgeStats).containsAtLeast(Stat.STR, Stat.VIT)
    }
}
