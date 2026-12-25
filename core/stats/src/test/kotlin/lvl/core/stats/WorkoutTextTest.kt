package lvl.core.stats

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import lvl.core.model.Equipment
import lvl.core.model.Exercise
import lvl.core.model.Muscle
import lvl.core.model.StatFeed
import lvl.core.model.Tracking
import lvl.core.model.WeightUnit
import org.junit.Test

/** Runs against the real catalogue, because the names in it are what makes matching hard. */
class WorkoutTextTest {
    private val library: List<Exercise> =
        Json.parseToJsonElement(File("../data/src/main/assets/exercises.json").readText()).jsonArray.map { it.jsonObject }.map { o ->
            fun s(k: String) = o.getValue(k).jsonPrimitive.content
            fun muscles(k: String) = o.getValue(k).jsonArray.map { Muscle.valueOf(it.jsonPrimitive.content) }
            Exercise(s("id"), s("name"), Equipment.valueOf(s("equipment")), muscles("primary"), muscles("secondary"), Tracking.valueOf(s("tracking")), StatFeed.valueOf(s("feeds")))
        }
    private val byId = library.associateBy { it.id }

    /** "Name sets x amount [@kg]" per exercise, as the plan would hold it. */
    private fun read(text: String, unit: WeightUnit = WeightUnit.KG, lib: List<Exercise> = library): List<String> =
        WorkoutText.parse(text, lib, unit).exercises.map { d ->
            val e = lib.firstOrNull { it.id == d.exerciseId } ?: return@map "? (${d.said}) ${d.sets.sets}"
            val plan = d.sets.toPlan(e, 90)
            val amounts = plan.sets.map { it.reps ?: it.seconds ?: it.meters }.distinct().joinToString("/")
            "${e.name} ${plan.sets.size}x$amounts" + (plan.sets.first().weightKg?.let { " @$it" } ?: "")
        }

    private fun check(text: String, vararg expected: String) = assertWithMessage(text).that(read(text)).containsExactlyElementsIn(expected).inOrder()

    @Test fun setsAndRepsInTheUsualForms() {
        val bench = "Barbell Bench Press 4x8"
        for (t in listOf("bench press 4x8", "bench press 4 x 8", "4x8 bench press", "4 sets of 8 bench press", "bench press four sets of eight reps",
            "bench press 4 by 8", "bench press, 4 sets, 8 reps", "4 sets of bench press for 8 reps", "Bench Press: 4 sets 8 reps", "bench 4 8",
            "bench press 4 sets of 8 reps each", "bench press for sets of 8")) check(t, bench)
    }

    @Test fun mastersOwnWay() {
        check("I want to do bench press and squats, each 4 sets", "Barbell Bench Press 4x10", "Barbell Full Squat 4x10")
        check("I want to do bench press and squats, 4 sets each", "Barbell Bench Press 4x10", "Barbell Full Squat 4x10")
        check("each 4 sets, bench press, squats", "Barbell Bench Press 4x10", "Barbell Full Squat 4x10")
        check("bench 8 reps, squats 5 reps, 4 sets each", "Barbell Bench Press 4x8", "Barbell Full Squat 4x5")
        check("3 sets of 10 each of leg press and lunges", "Sled 45 Degrees Leg Press 3x10", "Dumbbell Lunge 3x10")
    }

    @Test fun dictationHasNoCommas() {
        check(
            "bench press four sets of eight incline dumbbell press three sets of ten lateral raises three by fifteen tricep pushdowns three sets of twelve",
            "Barbell Bench Press 4x8", "Dumbbell Incline Bench Press 3x10", "Dumbbell Lateral Raise 3x15", "Cable Pushdown 3x12",
        )
        check(
            "3 sets of 10 lat pulldowns 4 sets of 12 seated cable rows 3 sets of 15 face pulls",
            "Cable Bar Lateral Pulldown 3x10", "Cable Seated Row 4x12", "Cable Standing Face Pull 3x15",
        )
        check(
            "bench press squats deadlifts and pull ups three sets each",
            "Barbell Bench Press 3x10", "Barbell Full Squat 3x10", "Barbell Deadlift 3x10", "Pull-up 3x10",
        )
    }

    @Test fun setsAreSharedAcrossAListButWeightsAreNot() {
        check("squats, lunges and leg press 4x12", "Barbell Full Squat 4x12", "Dumbbell Lunge 4x12", "Sled 45 Degrees Leg Press 4x12")
        check("4 sets of 12 of squats, lunges and leg press", "Barbell Full Squat 4x12", "Dumbbell Lunge 4x12", "Sled 45 Degrees Leg Press 4x12")
        check("deadlift and squat 5x5 at 100 kg", "Barbell Deadlift 5x5", "Barbell Full Squat 5x5 @100.0")
        check("bench 3x5, curls 4x12", "Barbell Bench Press 3x5", "Dumbbell Biceps Curl 4x12")
    }

    @Test fun weightsRangesAndPerSetReps() {
        check("bench 3x5 at 80", "Barbell Bench Press 3x5 @80.0")
        check("bench 3x5x82.5", "Barbell Bench Press 3x5 @82.5")
        check("squat 100kg 5x5", "Barbell Full Squat 5x5 @100.0")
        assertThat(read("bench 3x5 at 100", WeightUnit.LB).single()).startsWith("Barbell Bench Press 3x5 @45.35")
        check("bench 3 sets of 12, 10, 8 then squats 3x5", "Barbell Bench Press 3x12/10/8", "Barbell Full Squat 3x5")
        val range = WorkoutText.parse("hammer curls 3 sets of 8 to 12 reps", library).exercises.single()
        assertThat(range.sets.toPlan(byId.getValue(range.exerciseId!!), 90).notes).isEqualTo("8-12 reps")
        check("curls 12x3", "Dumbbell Biceps Curl 3x12")
    }

    @Test fun timeDistanceAndRest() {
        check("plank 3 sets of 60 seconds", "Front Plank 3x60")
        check("plank 3x45", "Front Plank 3x45")
        check("20 minutes on the treadmill then farmers walk 4 sets of 30 m", "Running 1x1200", "Farmers Walk 4x30")
        val plans = WorkoutText.parse("bench 5x5 and rows 5x5, rest 3 minutes between sets", library).exercises
        assertThat(plans.map { it.sets.restSeconds }).containsExactly(180, 180)
        val own = WorkoutText.parse("squat 5x5 with 3 minutes rest, curls 3x12 rest 60 seconds", library).exercises
        assertThat(own.map { it.sets.restSeconds }).containsExactly(180, 60).inOrder()
        val run = WorkoutText.parse("run 5k", library).exercises.single()
        assertThat(run.sets.toPlan(byId.getValue("lvl:running"), 90).notes).isEqualTo("5 km")
    }

    @Test fun nicknamesAndTypos() {
        val expected = mapOf(
            "rdls" to "Barbell Romanian Deadlift", "ohp" to "Barbell Standing Military Press", "skull crushers" to "Ez Barbell Lying Triceps Extension",
            "pec deck" to "Lever Seated Fly", "leg extensions" to "Lever Leg Extension", "hamstring curls" to "Lever Lying Leg Curl",
            "calf raises" to "Lever Standing Calf Raise", "hip thrusts" to "Barbell Hip Thrust", "dips" to "Chest Dip", "crunches" to "Crunch",
            "db shoulder press" to "Dumbbell Seated Shoulder Press", "dumbbell rows" to "Dumbbell One Arm Bent-over Row",
            "one arm dumbbell row" to "Dumbbell One Arm Bent-over Row", "t-bar row" to "Lever T-bar Reverse Grip Row",
            "bulgarian split squats" to "Dumbbell Bulgarian Split Squat", "chest flyes" to "Dumbbell Fly", "cable flys" to "Cable Middle Fly",
            "pushups" to "Push-up", "push-ups" to "Push-up", "chin ups" to "Chin-up", "preacher curls" to "Barbell Preacher Curl",
            "machine chest press" to "Lever Chest Press", "smith machine squat" to "Smith Squat", "goblet squats" to "Dumbbell Goblet Squat",
            "clean and jerk" to "Barbell Clean And Jerk", "rear delt flyes" to "Dumbbell Rear Delt Fly", "hack squat" to "Lever Hack Squat",
            "brench press" to "Barbell Bench Press", "sqauts" to "Barbell Full Squat", "deadlfits" to "Barbell Deadlift",
            "latteral raises" to "Dumbbell Lateral Raise", "romainian deadlift" to "Barbell Romanian Deadlift", "leg press" to "Sled 45 Degrees Leg Press",
            "bench press with dumbbells" to "Dumbbell Bench Press", "tricep rope pushdown" to "Cable Pushdown (with Rope Attachment)",
            "overhead tricep extensions" to "Dumbbell Seated Triceps Extension", "arnold press" to "Dumbbell Arnold Press",
            "box jumps" to "Jump Box", "hanging leg raises" to "Hanging Leg Raise", "walking lunges" to "Dumbbell Walking Lunge",
            "45 degree leg press" to "Sled 45 Degrees Leg Press", "kettlebell swings" to "Kettlebell Swing", "ab wheel" to "Ab Wheel Rollout",
        )
        val wrong = expected.mapNotNull { (said, name) ->
            val got = WorkoutText.parse("$said 3x10", library).exercises
            val names = got.map { byId[it.exerciseId]?.name }
            if (names == listOf(name)) null else "$said -> $names, wanted $name"
        }
        assertThat(wrong).isEmpty()
    }

    @Test fun everyCatalogueNameFindsItself() {
        val wrong = library.mapNotNull { e ->
            val got = WorkoutText.parse(e.name, library).exercises.map { byId[it.exerciseId]?.name }
            if (got == listOf(e.name)) null else "${e.name} -> $got"
        }
        assertThat(wrong).isEmpty()
    }

    @Test fun unknownExercisesStayAsCardsWithTheirSets() {
        val d = WorkoutText.parse("bench 3x8, zottle wobbles 4 sets of 6, curls 3x12", library)
        assertThat(d.exercises.map { it.said }).containsExactly("bench", "zottle wobbles", "curls").inOrder()
        assertThat(d.exercises[1].exerciseId).isNull()
        assertThat(d.exercises[1].sets).isEqualTo(Prescription(sets = 4, reps = listOf(6)))
    }

    @Test fun closestMatchIsMarkedAsAGuess() {
        fun one(t: String) = WorkoutText.parse(t, library).exercises.single()
        assertThat(one("bench press").sure).isTrue()
        assertThat(one("kettlebell bench press").sure).isFalse()
        assertThat(one("curls").alternatives).isNotEmpty()
    }

    @Test fun chatterIsNotAnExercise() {
        val d = WorkoutText.parse("Okay so today is leg day, I wanna start with squats 5 sets of 5 and then some leg curls, 3 sets of 12 please", library)
        assertThat(d.exercises.map { byId[it.exerciseId]?.name }).containsExactly("Barbell Full Squat", "Lever Lying Leg Curl").inOrder()
        for (t in listOf("", "   ", "hello there", "3 sets", "and, and")) assertThat(WorkoutText.parse(t, library).exercises).isEmpty()
        check("bulgarian split squats 3 sets of 10 each leg, plank", "Dumbbell Bulgarian Split Squat 3x10", "Front Plank 3x45")
    }

    @Test fun ownExercisesWin() {
        val mine = Exercise("custom:1", "Zercher Carry", Equipment.OTHER, listOf(Muscle.ABS), emptyList(), Tracking.DISTANCE, StatFeed.STRENGTH, custom = true)
        assertThat(read("zercher carries 3 sets of 40 meters", lib = library + mine)).containsExactly("Zercher Carry 3x40")
    }

    @Test fun absurdNumbersAreCapped() {
        assertThat(read("bench 500 sets of 99999").single()).isEqualTo("Barbell Bench Press 20x999")
    }
}
