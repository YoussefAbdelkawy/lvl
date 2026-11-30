package lvl.core.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import lvl.core.data.db.LvlDatabase
import lvl.core.model.PlannedExercise
import lvl.core.model.PlannedSet
import lvl.core.model.Routine
import lvl.core.model.RoutineDay
import lvl.core.model.SetType
import lvl.core.model.WeightUnit
import lvl.core.model.WorkoutSource
import lvl.core.model.WorkoutStatus
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SessionRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, LvlDatabase::class.java).allowMainThreadQueries().build()
    private val clock = object : Clock() {
        var t = Instant.parse("2026-11-02T10:00:00Z")
        override fun instant() = t
        override fun getZone() = ZoneOffset.UTC
        override fun withZone(zone: java.time.ZoneId?) = this
    }
    private val routines = RoutineRepository(db.routines())
    private val exercises = ExerciseRepository(context, db.exercises(), SettingsRepository(context))
    private val log = EventLog(db, db.sessions(), db.body(), db.activity(), clock)
    private val repo = SessionRepository(db, db.sessions(), routines, exercises, clock, log)

    private val bench = "og:0025"
    private val row = "og:0027"
    private val db1 = "og:0289" // dumbbell bench

    private lateinit var routine: Routine

    @Before fun setUp() = runTest {
        exercises.seedCatalogue()
        val id = routines.save(
            Routine(
                name = "Test", active = true,
                days = listOf(
                    RoutineDay(name = "A", exercises = listOf(
                        PlannedExercise(bench, listOf(PlannedSet(SetType.WARMUP, reps = 10, weightKg = 20.0)) + List(3) { PlannedSet(reps = 5, weightKg = 60.0) }, supersetGroup = null, restSeconds = 120),
                        PlannedExercise(row, List(2) { PlannedSet(reps = 8, weightKg = 50.0) }, supersetGroup = 1, restSeconds = 90),
                        PlannedExercise("og:0201", List(2) { PlannedSet(reps = 12, weightKg = 20.0) }, supersetGroup = 1, restSeconds = 90),
                    )),
                    RoutineDay(name = "B", exercises = listOf(PlannedExercise(row, List(3) { PlannedSet(reps = 8) }))),
                    RoutineDay(name = "Sat", exercises = emptyList(), weekdays = setOf(DayOfWeek.SATURDAY)),
                ),
            ),
        )
        routine = routines.get(id)!!
    }

    @After fun close() = db.close()

    private suspend fun startA() = repo.start(NextDay(routine, 0))
    private suspend fun sets(id: String) = repo.workout(id)!!.sets

    @Test fun firstSessionUsesThePlanThenPrefillsFromLastTime() = runTest {
        val first = startA()
        val s1 = sets(first)
        assertThat(s1.filter { it.slot == 0 }.map { it.weightKg }).containsExactly(20.0, 60.0, 60.0, 60.0).inOrder()
        repo.updateSet(s1[1].id, weightKg = 62.5)
        s1.filter { it.slot == 0 }.forEach { repo.logSet(it.id) }
        repo.finish(first)

        val second = startA()
        val s2 = sets(second).filter { it.slot == 0 }
        // Warm-up keeps the plan; working sets copy last time's 62.5 (inherited by the later sets).
        assertThat(s2.map { it.weightKg }).containsExactly(20.0, 62.5, 62.5, 62.5).inOrder()
    }

    @Test fun laterSetsInheritAChangeButDoneSetsDoNot() = runTest {
        val id = startA()
        val s = sets(id).filter { it.slot == 0 }
        repo.logSet(s[1].id)
        repo.updateSet(s[2].id, reps = 6)
        val after = sets(id).filter { it.slot == 0 }
        assertThat(after.map { it.reps }).containsExactly(10, 5, 6, 6).inOrder()
    }

    @Test fun prOnlyWhenBeatingAnEarlierBestAndNeverForWarmups() = runTest {
        val first = startA()
        sets(first).filter { it.slot == 0 }.forEach { assertThat(repo.logSet(it.id).isPr).isFalse() }
        repo.finish(first)
        val second = startA()
        val s = sets(second).filter { it.slot == 0 }
        assertThat(repo.logSet(s[0].id).isPr).isFalse() // warm-up
        repo.updateSet(s[1].id, weightKg = 65.0)
        assertThat(repo.logSet(s[1].id).isPr).isTrue()
        assertThat(sets(second).first { it.id == s[1].id }.isPr).isTrue()
    }

    @Test fun restStartsAfterASetButNotInsideASuperset() = runTest {
        val id = startA()
        val s = sets(id)
        assertThat(repo.logSet(s.first { it.slot == 0 && it.position == 1 }.id).restEndsAt)
            .isEqualTo(clock.millis() + 120_000)
        assertThat(repo.logSet(s.first { it.slot == 1 }.id).restEndsAt).isNull()
        assertThat(repo.logSet(s.first { it.slot == 2 }.id).restEndsAt).isEqualTo(clock.millis() + 90_000)
    }

    @Test fun onlyOneActiveWorkoutAndItSurvivesAsResumable() = runTest {
        val a = startA()
        val b = repo.start(NextDay(routine, 1))
        assertThat(b).isEqualTo(a)
        val logged = sets(a).first()
        repo.logSet(logged.id)
        // A fresh repository over the same database is what the app sees after being killed.
        val reopened = SessionRepository(db, db.sessions(), routines, exercises, clock, log).active()!!
        assertThat(reopened.workout.id).isEqualTo(a)
        assertThat(reopened.sets.first { it.id == logged.id }.done).isTrue()
    }

    @Test fun finishDropsUndoneSetsAndEmptyWorkoutsAreDiscarded() = runTest {
        val a = startA()
        repo.logSet(sets(a).first().id)
        assertThat(repo.finish(a)).isTrue()
        assertThat(sets(a)).hasSize(1)
        assertThat(repo.workout(a)!!.workout.status).isEqualTo(WorkoutStatus.FINISHED)
        val b = startA()
        assertThat(repo.finish(b)).isFalse()
        assertThat(repo.workout(b)!!.workout.status).isEqualTo(WorkoutStatus.DISCARDED)
    }

    @Test fun didItAsPlannedLogsEverythingWithoutPrs() = runTest {
        val first = startA()
        sets(first).forEach { repo.logSet(it.id) }
        repo.finish(first)
        val planned = repo.logAsPlanned(NextDay(routine, 0))
        val w = repo.workout(planned)!!
        assertThat(w.workout.source).isEqualTo(WorkoutSource.PLANNED)
        assertThat(w.workout.status).isEqualTo(WorkoutStatus.FINISHED)
        assertThat(w.sets).hasSize(8)
        assertThat(w.sets.all { it.done && !it.isPr }).isTrue()
        // A later live session still compares against live sets only.
        assertThat(repo.active()).isNull()
    }

    @Test fun rebuildingFromTheEventLogGivesTheSameHistory() = runTest {
        val a = startA()
        val s = sets(a)
        s.take(4).forEach { repo.logSet(it.id) }
        repo.updateSet(s[1].id, reps = 7)
        repo.unlogSet(s[3].id)
        repo.finish(a)
        repo.logAsPlanned(NextDay(routine, 1))
        val before = repo.workout(a)!!
        repo.rebuild()
        val after = repo.workout(a)!!
        assertThat(after.workout).isEqualTo(before.workout.copy(zone = after.workout.zone))
        assertThat(after.sets.map { Triple(it.id, it.reps, it.weightKg) }).containsExactlyElementsIn(before.sets.map { Triple(it.id, it.reps, it.weightKg) })
    }

    @Test fun deletedWorkoutStaysDeletedAfterARebuild() = runTest {
        val a = startA()
        repo.logSet(sets(a).first().id)
        repo.finish(a)
        repo.delete(a)
        assertThat(repo.workout(a)).isNull()
        repo.rebuild()
        assertThat(repo.workout(a)).isNull()
    }

    @Test fun swapMovesOpenSetsToAnAlternativeWithConvertedWeight() = runTest {
        val a = startA()
        val s = sets(a).filter { it.slot == 0 }
        repo.logSet(s[0].id)
        repo.logSet(s[1].id)
        repo.swap(a, 0, exercises.get(db1)!!, WeightUnit.KG)
        val after = sets(a)
        assertThat(after.filter { it.slot == 0 }.map { it.exerciseId }).containsExactly(bench, bench)
        val moved = after.filter { it.slot == 1 }
        assertThat(moved.map { it.exerciseId }).containsExactly(db1, db1)
        assertThat(moved.map { it.weightKg }).containsExactly(25.0, 25.0) // 60 kg barbell → 24 kg per dumbbell, rounded to 2.5
        assertThat(after.filter { it.slot == 2 }.map { it.exerciseId }.distinct()).containsExactly(row)
    }

    @Test fun warmupsRampUpToTheFirstWorkingSet() = runTest {
        val a = startA()
        repo.updateSet(sets(a).first { it.slot == 0 && it.type == SetType.WORKING }.id, weightKg = 100.0)
        repo.addWarmups(a, 0, WeightUnit.KG)
        val slot = sets(a).filter { it.slot == 0 }
        assertThat(slot.filter { it.type == SetType.WARMUP }.map { it.weightKg }).containsExactly(20.0, 40.0, 60.0, 80.0).inOrder()
        assertThat(slot.map { it.position }).isEqualTo(slot.indices.toList())
    }

    @Test fun nextDayPrefersTodaysPinnedDayThenRotation() = runTest {
        val saturday = LocalDate.of(2026, 11, 7)
        assertThat(repo.nextDay(saturday)!!.day.name).isEqualTo("Sat")
        val monday = LocalDate.of(2026, 11, 2)
        assertThat(repo.nextDay(monday)!!.day.name).isEqualTo("A")
        val a = startA()
        repo.logSet(sets(a).first().id)
        repo.finish(a)
        assertThat(repo.nextDay(monday)!!.day.name).isEqualTo("B")
    }

    @Test fun logNextSetLogsTheFirstOpenSet() = runTest {
        val a = startA()
        repo.logNextSet()
        repo.logNextSet()
        assertThat(sets(a).count { it.done }).isEqualTo(2)
    }
}
