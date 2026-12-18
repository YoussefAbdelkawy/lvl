package lvl.core.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import java.time.Clock
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import lvl.core.data.db.LvlDatabase
import lvl.core.data.io.Csv
import lvl.core.data.io.DataTransfer
import lvl.core.data.io.ExerciseMatcher
import lvl.core.data.io.WorkoutImport
import lvl.core.model.BodyMetric
import lvl.core.model.SetType
import lvl.core.model.WeightUnit
import lvl.core.model.WorkoutSource
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorkoutImportTest {
    private fun sample(name: String) = javaClass.classLoader!!.getResource("import/$name")!!.readText()

    // --- parsing --------------------------------------------------------------------------------------

    @Test fun strongCommaExport() {
        val p = WorkoutImport.parse(sample("strong.csv"), WeightUnit.KG)
        assertThat(p.source).isEqualTo("Strong")
        assertThat(p.skippedRows).isEqualTo(1)
        val (upper, legs) = p.workouts
        assertThat(upper.name).isEqualTo("Upper A")
        assertThat(upper.start).isEqualTo(LocalDateTime.of(2026, 4, 2, 18, 5))
        assertThat(upper.minutes).isEqualTo(65)
        assertThat(legs.minutes).isEqualTo(52)
        assertThat(upper.sets.first { it.exercise == "Plank" }.seconds).isEqualTo(60)
        assertThat(legs.sets.first { it.exercise == "Running (Treadmill)" }.meters).isEqualTo(3000)
    }

    @Test fun strongPoundsWhenTheUserSaysSo() {
        val p = WorkoutImport.parse(sample("strong.csv"), WeightUnit.LB)
        assertThat(p.workouts[0].sets[0].weightKg).isWithin(1e-6).of(60 * WeightUnit.KG_PER_LB)
    }

    @Test fun strongSemicolonExportWithMarkers() {
        val p = WorkoutImport.parse(sample("strong-semicolon.csv"), WeightUnit.LB)
        val sets = p.workouts.single().sets
        // Note and Rest Timer rows are not sets; units come from the header, whatever the user's setting.
        assertThat(sets.filter { it.exercise.startsWith("Bench") }.map { it.type to it.weightKg })
            .containsExactly(SetType.WARMUP to 40.0, SetType.WORKING to 60.0, SetType.FAILURE to 60.0).inOrder()
        assertThat(p.workouts.single().minutes).isEqualTo(62)
        assertThat(sets.last().meters).isEqualTo(40)
    }

    @Test fun hevyExportWithSetTypes() {
        val p = WorkoutImport.parse(sample("hevy.csv"), WeightUnit.LB)
        assertThat(p.source).isEqualTo("Hevy")
        val w = p.workouts.single()
        assertThat(w.minutes).isEqualTo(60)
        assertThat(w.sets.map { it.type }).containsExactly(SetType.WARMUP, SetType.WORKING, SetType.DROP, SetType.WORKING, SetType.FAILURE).inOrder()
        assertThat(w.sets[1].weightKg).isEqualTo(60.0)
    }

    @Test fun hevyFrenchMonths() {
        val p = WorkoutImport.parse(sample("hevy-fr.csv"), WeightUnit.KG)
        assertThat(p.workouts.map { it.start.toLocalDate().toString() }).containsExactly("2025-08-21", "2025-12-12", "2026-02-03").inOrder()
    }

    @Test fun otherFilesAreRefusedWithAReason() {
        val e = runCatching { WorkoutImport.parse("a,b,c\n1,2,3", WeightUnit.KG) }.exceptionOrNull()
        assertThat(e).hasMessageThat().contains("Strong or Hevy")
    }

    @Test fun csvHandlesQuotesAndLineBreaks() {
        val rows = Csv.parse("a,b\n\"x, \"\"y\"\"\",\"line\nbreak\"\n")
        assertThat(rows).containsExactly(listOf("a", "b"), listOf("x, \"y\"", "line\nbreak")).inOrder()
        assertThat(Csv.parse(Csv.line(listOf("x, \"y\"", 3)))).containsExactly(listOf("x, \"y\"", "3"))
        // Excel on Windows starts UTF-8 files with a byte-order mark; the first header must still read "a".
        assertThat(Csv.parse(0xFEFF.toChar() + "a;b\n1;2").first()).containsExactly("a", "b")
    }

    // --- matching and storing -------------------------------------------------------------------------

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, LvlDatabase::class.java).allowMainThreadQueries().build()
    private val clock = Clock.systemUTC()
    private val settings = SettingsRepository(context)
    private val exercises = ExerciseRepository(context, db.exercises(), settings)
    private val log = EventLog(db, db.sessions(), db.body(), db.activity(), clock)
    private val history = HistoryRepository(db.sessions())
    private fun transfer(d: LvlDatabase = db, l: EventLog = log, ex: ExerciseRepository = exercises) =
        DataTransfer(d, d.sessions(), d.routines(), d.exercises(), ex, HistoryRepository(d.sessions()), settings, l)

    @After fun close() = db.close()

    @Test fun namesMatchTheCatalogue() = runTest {
        exercises.seedCatalogue()
        val lib = exercises.all()
        fun id(n: String) = ExerciseMatcher.match(n, lib)?.id
        assertThat(id("Bench Press (Barbell)")).isEqualTo("og:0025")
        assertThat(id("Squat (Barbell)")).isEqualTo("og:0043")
        assertThat(id("Lateral Raise (Dumbbell)")).isEqualTo("og:0334")
        assertThat(id("Triceps Pushdown")).isEqualTo("og:0201")
        assertThat(id("Running (Treadmill)")).isEqualTo("lvl:running")
        assertThat(id("Zercher Carry Thing")).isNull()
    }

    @Test fun importingTwiceAddsNothingNewAndUnknownNamesBecomeCustom() = runTest {
        exercises.seedCatalogue()
        val first = transfer().import(sample("strong-semicolon.csv"), WeightUnit.KG, ZoneOffset.UTC)
        assertThat(first.added).isEqualTo(1)
        assertThat(first.newExercises).containsExactly("Zercher Carry Thing")
        val again = transfer().import(sample("strong-semicolon.csv"), WeightUnit.KG, ZoneOffset.UTC)
        assertThat(again.added).isEqualTo(0)
        assertThat(again.alreadyThere).isEqualTo(1)
        assertThat(again.newExercises).isEmpty()
        val w = history.observeWorkouts().first().single()
        assertThat(w.workout.source).isEqualTo(WorkoutSource.IMPORT)
        assertThat(w.sets.none { it.isPr }).isTrue()
        // Imported lifts are the baseline for records.
        assertThat(HistoryRepository.records(listOf(w)).first { it.exerciseId == "og:0025" }.heaviest.weightKg).isEqualTo(60.0)
    }

    @Test fun backupRestoresEverythingIntoAnEmptyApp() = runTest {
        exercises.seedCatalogue()
        transfer().import(sample("hevy.csv"), WeightUnit.KG, ZoneOffset.UTC)
        transfer().import(sample("strong-semicolon.csv"), WeightUnit.KG, ZoneOffset.UTC)
        BodyRepository(db, db.body(), log, clock).log(BodyMetric.BODYWEIGHT, 80.0)
        RoutineRepository(db.routines()).save(StarterRoutines.all.first().routine.copy(active = true))
        val file = transfer().backup()

        val fresh = Room.inMemoryDatabaseBuilder(context, LvlDatabase::class.java).allowMainThreadQueries().build()
        val freshLog = EventLog(fresh, fresh.sessions(), fresh.body(), fresh.activity(), clock)
        val freshEx = ExerciseRepository(context, fresh.exercises(), settings)
        freshEx.seedCatalogue()
        transfer(fresh, freshLog, freshEx).restore(file)

        assertThat(HistoryRepository(fresh.sessions()).observeWorkouts().first().map { it.workout.name })
            .containsExactlyElementsIn(history.observeWorkouts().first().map { it.workout.name })
        assertThat(BodyRepository(fresh, fresh.body(), freshLog, clock).observeAll().first().single().value).isEqualTo(80.0)
        assertThat(RoutineRepository(fresh.routines()).all().single { it.active }.days).hasSize(3)
        assertThat(freshEx.all().filter { it.custom }.map { it.name }).containsExactly("Zercher Carry Thing")
        fresh.close()
    }

    @Test fun deleteEverythingLeavesAFreshInstallButKeepsTheCatalogue() = runTest {
        exercises.seedCatalogue()
        val catalogue = exercises.all().count { !it.custom }
        transfer().import(sample("strong-semicolon.csv"), WeightUnit.KG, ZoneOffset.UTC)
        BodyRepository(db, db.body(), log, clock).log(BodyMetric.BODYWEIGHT, 80.0)
        RoutineRepository(db.routines()).save(StarterRoutines.all.first().routine.copy(active = true))
        settings.setUnit(WeightUnit.LB)
        settings.setOnboarded(true)

        transfer().deleteEverything()

        assertThat(history.observeWorkouts().first()).isEmpty()
        assertThat(db.sessions().events()).isEmpty()
        assertThat(BodyRepository(db, db.body(), log, clock).observeAll().first()).isEmpty()
        assertThat(RoutineRepository(db.routines()).all()).isEmpty()
        assertThat(exercises.all().none { it.custom }).isTrue()
        assertThat(exercises.all().count { !it.custom }).isEqualTo(catalogue)
        val s = settings.current()
        assertThat(s.unit).isEqualTo(Settings().unit)
        assertThat(s.onboarded).isFalse()
        settings.clear()
    }

    @Test fun aBadBackupChangesNothing() = runTest {
        exercises.seedCatalogue()
        transfer().import(sample("hevy.csv"), WeightUnit.KG, ZoneOffset.UTC)
        val before = history.observeWorkouts().first().size
        assertThat(runCatching { transfer().restore("{\"app\":\"other\"}") }.exceptionOrNull()).hasMessageThat().contains("isn't an lvl backup")
        assertThat(runCatching { transfer().restore("not json") }.isFailure).isTrue()
        assertThat(history.observeWorkouts().first()).hasSize(before)
    }

    @Test fun csvExportHasOneRowPerSet() = runTest {
        exercises.seedCatalogue()
        transfer().import(sample("hevy.csv"), WeightUnit.KG, ZoneOffset.UTC)
        val rows = Csv.parse(transfer().exportCsv())
        assertThat(rows.first()).contains("weight_kg")
        assertThat(rows).hasSize(1 + 5)
        assertThat(rows[2]).containsAtLeast("QA", "Barbell Bench Press", "working", "60.0", "5").inOrder()
    }
}
