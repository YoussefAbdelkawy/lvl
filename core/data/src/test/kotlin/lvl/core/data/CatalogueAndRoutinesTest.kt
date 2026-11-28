package lvl.core.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import java.time.DayOfWeek
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import lvl.core.data.db.LvlDatabase
import lvl.core.model.AthleteMode
import lvl.core.model.Equipment
import lvl.core.model.Exercise
import lvl.core.model.Muscle
import lvl.core.model.StatFeed
import lvl.core.model.Tracking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CatalogueAndRoutinesTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, LvlDatabase::class.java).allowMainThreadQueries().build()
    private val settings = SettingsRepository(context)
    private val exercises = ExerciseRepository(context, db.exercises(), settings)
    private val routines = RoutineRepository(db.routines())

    @After fun close() = db.close()

    @Test
    fun catalogueLoadsAbout250TaggedExercises() = runTest {
        exercises.seedCatalogue()
        val all = exercises.all()
        assertThat(all.size).isIn(200..300)
        assertThat(all.filter { it.primary.isEmpty() }).isEmpty()
        assertThat(all.map { it.feeds }.toSet()).containsExactlyElementsIn(StatFeed.entries)
    }

    @Test
    fun seedingTwiceKeepsCustomExercises() = runTest {
        exercises.seedCatalogue()
        val id = exercises.saveCustom(
            Exercise("", "Sandbag Carry", Equipment.OTHER, listOf(Muscle.TRAPS), emptyList(), Tracking.DISTANCE, StatFeed.STRENGTH),
        )
        exercises.seedCatalogue()
        assertThat(exercises.get(id)?.custom).isTrue()
    }

    @Test
    fun everyStarterRoutineUsesRealExercises() = runTest {
        exercises.seedCatalogue()
        val ids = exercises.all().map { it.id }.toSet()
        StarterRoutines.all.flatMap { it.routine.days }.flatMap { it.exercises }.forEach {
            assertThat(ids).contains(it.exerciseId)
        }
    }

    @Test
    fun everyModeGetsItsOwnTemplateFirst() {
        AthleteMode.entries.forEach { mode ->
            assertThat(StarterRoutines.suggestedFor(mode)).hasSize(StarterRoutines.all.size)
        }
        assertThat(StarterRoutines.suggestedFor(AthleteMode.RUNNER).first().key).isEqualTo("runner")
        assertThat(StarterRoutines.suggestedFor(AthleteMode.POWERLIFTER).first().key).isEqualTo("strength-5x5")
    }

    @Test
    fun routineRoundTripsWithSupersetsWeekdaysAndNotes() = runTest {
        val template = StarterRoutines.all.first { it.key == "full-body" }.routine
        val withNote = template.copy(
            days = template.days.mapIndexed { i, d ->
                if (i == 0) d.copy(exercises = d.exercises.map { it.copy(notes = "elbows tucked") }) else d
            },
        )
        val id = routines.save(withNote)
        val loaded = routines.get(id)!!
        assertThat(loaded.days.map { it.name }).containsExactly("Full Body A", "Full Body B", "Full Body C").inOrder()
        assertThat(loaded.days[0].weekdays).containsExactly(DayOfWeek.MONDAY)
        assertThat(loaded.days[0].exercises.first().notes).isEqualTo("elbows tucked")
        assertThat(loaded.days[2].exercises.mapNotNull { it.supersetGroup }).containsExactly(1, 1)
    }

    @Test
    fun onlyOneRoutineIsActive() = runTest {
        val a = routines.save(StarterRoutines.all[0].routine.copy(active = true))
        val b = routines.save(StarterRoutines.all[1].routine.copy(active = true))
        val all = routines.observeAll().first()
        assertThat(all.single { it.active }.id).isEqualTo(b)
        routines.setActive(a)
        assertThat(routines.observeAll().first().single { it.active }.id).isEqualTo(a)
    }
}
