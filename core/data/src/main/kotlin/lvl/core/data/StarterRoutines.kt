package lvl.core.data

import java.time.DayOfWeek
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import lvl.core.model.AthleteMode
import lvl.core.model.PlannedExercise
import lvl.core.model.PlannedSet
import lvl.core.model.Routine
import lvl.core.model.RoutineDay
import lvl.core.model.SetType

data class StarterRoutine(val key: String, val blurb: String, val daysPerWeek: Int, val routine: Routine)

/** Classic splits to start from. Athlete modes only change the order they are suggested in. */
object StarterRoutines {
    private fun sets(n: Int, reps: Int) = List(n) { PlannedSet(SetType.WORKING, reps = reps) }
    private fun time(n: Int, seconds: Int) = List(n) { PlannedSet(SetType.WORKING, seconds = seconds) }
    private fun ex(id: String, n: Int, reps: Int, rest: Int = 90, superset: Int? = null) =
        PlannedExercise(id, sets(n, reps), superset, rest)
    private fun cardio(id: String, minutes: Int) = PlannedExercise(id, listOf(PlannedSet(seconds = minutes * 60)), restSeconds = 0)
    private fun day(name: String, vararg e: PlannedExercise, on: Set<DayOfWeek> = emptySet()) = RoutineDay(name = name, exercises = e.toList(), weekdays = on)

    private const val SQUAT = "og:0043"; private const val BENCH = "og:0025"; private const val DEADLIFT = "og:0032"
    private const val ROW = "og:0027"; private const val OHP = "og:1162"; private const val PULLUP = "og:0652"
    private const val CHINUP = "og:1326"; private const val DB_BENCH = "og:0289"; private const val INCLINE_DB = "og:0314"
    private const val PULLDOWN = "og:0150"; private const val CABLE_ROW = "og:0861"; private const val LATERAL = "og:0334"
    private const val CURL = "og:0031"; private const val PUSHDOWN = "og:0201"; private const val RDL = "og:0085"
    private const val LEG_PRESS = "og:2224"; private const val LEG_CURL = "og:0586"; private const val LEG_EXT = "og:0585"
    private const val CALF = "og:0605"; private const val PLANK = "og:0463"; private const val HLR = "og:0472"
    private const val RUN = "lvl:running"; private const val LUNGE = "og:4295"; private const val HIP_THRUST = "og:1060"
    private const val HAMMER = "og:0313"; private const val OH_TRI = "og:0194"; private const val FACE_PULL = "og:5609"
    private const val FRONT_SQUAT = "og:0042"; private const val CG_BENCH = "og:0030"; private const val THRUSTER = "og:3305"
    private const val KB_SWING = "og:0549"; private const val BURPEE = "og:1160"; private const val BOX_JUMP = "og:3650"
    private const val HANG_CLEAN = "og:5704"; private const val ROWER = "lvl:rowing-machine"; private const val PUSHUP = "og:0662"
    private const val GOBLET = "og:1760"; private const val BSS = "og:2290"; private const val SL_RDL = "og:1757"
    private const val BIKE = "lvl:cycling"; private const val DEAD_BUG = "og:0276"; private const val HIP_FLEXOR = "og:1053"
    private const val WGS = "og:4633"; private const val CROSSOVER = "og:8141"

    val all: List<StarterRoutine> = listOf(
        StarterRoutine(
            "full-body", "Three full-body days. The best start for most people.", 3,
            Routine(
                name = "Full Body 3×",
                days = listOf(
                    day("Full Body A", ex(SQUAT, 3, 8, 150), ex(BENCH, 3, 8, 120), ex(ROW, 3, 10), ex(PLANK, 0, 0).copy(sets = time(3, 45)), on = setOf(MONDAY)),
                    day("Full Body B", ex(RDL, 3, 8, 150), ex(OHP, 3, 8, 120), ex(PULLDOWN, 3, 10), ex(LUNGE, 2, 10), on = setOf(WEDNESDAY)),
                    day("Full Body C", ex(LEG_PRESS, 3, 10, 120), ex(INCLINE_DB, 3, 10), ex(CABLE_ROW, 3, 10), ex(CURL, 2, 12, 60, 1), ex(PUSHDOWN, 2, 12, 60, 1), on = setOf(FRIDAY)),
                ),
            ),
        ),
        StarterRoutine(
            "upper-lower", "Four days: two upper, two lower.", 4,
            Routine(
                name = "Upper / Lower",
                days = listOf(
                    day("Upper 1", ex(BENCH, 4, 6, 150), ex(ROW, 4, 8, 120), ex(OHP, 3, 8), ex(PULLUP, 3, 8), ex(CURL, 2, 12, 60, 1), ex(PUSHDOWN, 2, 12, 60, 1), on = setOf(MONDAY)),
                    day("Lower 1", ex(SQUAT, 4, 6, 180), ex(RDL, 3, 8, 150), ex(LEG_CURL, 3, 12), ex(CALF, 3, 12, 60), ex(HLR, 3, 10, 60), on = setOf(TUESDAY)),
                    day("Upper 2", ex(INCLINE_DB, 3, 10), ex(PULLDOWN, 3, 10), ex(LATERAL, 3, 15, 60), ex(CABLE_ROW, 3, 12), ex(HAMMER, 2, 12, 60, 1), ex(OH_TRI, 2, 12, 60, 1), on = setOf(THURSDAY)),
                    day("Lower 2", ex(DEADLIFT, 3, 5, 180), ex(LEG_PRESS, 3, 10, 120), ex(LUNGE, 3, 10), ex(LEG_EXT, 3, 12, 60), ex(CALF, 3, 15, 60), on = setOf(FRIDAY)),
                ),
            ),
        ),
        StarterRoutine(
            "ppl", "Push, pull, legs, twice a week. For lifters with time to train often.", 6,
            Routine(
                name = "Push Pull Legs",
                days = listOf(
                    day("Push", ex(BENCH, 4, 8, 150), ex(OHP, 3, 8, 120), ex(INCLINE_DB, 3, 10), ex(LATERAL, 3, 15, 60), ex(PUSHDOWN, 3, 12, 60)),
                    day("Pull", ex(DEADLIFT, 3, 5, 180), ex(PULLUP, 3, 8, 120), ex(CABLE_ROW, 3, 10), ex(FACE_PULL, 3, 15, 60), ex(CURL, 3, 12, 60)),
                    day("Legs", ex(SQUAT, 4, 8, 180), ex(RDL, 3, 10, 150), ex(LEG_PRESS, 3, 12, 120), ex(LEG_CURL, 3, 12), ex(CALF, 4, 12, 60)),
                ),
            ),
        ),
        StarterRoutine(
            "strength-5x5", "Squat, bench and deadlift, few lifts, heavy weights. Add a little each time.", 3,
            Routine(
                name = "Strength 5×5",
                days = listOf(
                    day("Day A", ex(SQUAT, 5, 5, 180), ex(BENCH, 5, 5, 180), ex(ROW, 5, 5, 150), on = setOf(MONDAY, FRIDAY)),
                    day("Day B", ex(SQUAT, 5, 5, 180), ex(OHP, 5, 5, 180), ex(DEADLIFT, 1, 5, 180), on = setOf(WEDNESDAY)),
                ),
            ),
        ),
        StarterRoutine(
            "powerlifting", "Heavy singles and triples on the big three, with back-off sets and accessories.", 4,
            Routine(
                name = "Powerlifting Base",
                days = listOf(
                    day("Squat", ex(SQUAT, 1, 3, 240).copy(sets = sets(1, 3) + sets(4, 5)), ex(FRONT_SQUAT, 3, 6, 150), ex(LEG_CURL, 3, 10), ex(PLANK, 0, 0).copy(sets = time(3, 45)), on = setOf(MONDAY)),
                    day("Bench", ex(BENCH, 1, 3, 240).copy(sets = sets(1, 3) + sets(4, 5)), ex(CG_BENCH, 3, 6, 150), ex(ROW, 4, 8), ex(FACE_PULL, 3, 15, 60), on = setOf(TUESDAY)),
                    day("Deadlift", ex(DEADLIFT, 1, 2, 300).copy(sets = sets(1, 2) + sets(3, 4)), ex(RDL, 3, 6, 150), ex(PULLUP, 3, 8), ex(HLR, 3, 10, 60), on = setOf(THURSDAY)),
                    day("Volume", ex(SQUAT, 4, 8, 150), ex(BENCH, 4, 8, 150), ex(PULLDOWN, 3, 10), ex(CURL, 3, 12, 60, 1), ex(PUSHDOWN, 3, 12, 60, 1), on = setOf(SATURDAY)),
                ),
            ),
        ),
        StarterRoutine(
            "runner", "Three runs plus two short strength days that keep legs and core strong.", 5,
            Routine(
                name = "Runner + Strength",
                days = listOf(
                    day("Easy run", cardio(RUN, 30), on = setOf(MONDAY)),
                    day("Strength A", ex(GOBLET, 3, 10), ex(SL_RDL, 3, 8), ex(CALF, 3, 15, 60), ex(DEAD_BUG, 3, 10, 45), on = setOf(TUESDAY)),
                    day("Intervals", cardio(RUN, 25), ex(HIP_FLEXOR, 0, 0).copy(sets = time(2, 45), restSeconds = 15), on = setOf(THURSDAY)),
                    day("Strength B", ex(BSS, 3, 8), ex(HIP_THRUST, 3, 10), ex(PUSHUP, 3, 12, 60), ex(PLANK, 0, 0).copy(sets = time(3, 45)), on = setOf(FRIDAY)),
                    day("Long run", cardio(RUN, 60), ex(WGS, 0, 0).copy(sets = time(2, 45), restSeconds = 15), on = setOf(SATURDAY)),
                ),
            ),
        ),
        StarterRoutine(
            "conditioning", "Mixed lifting and conditioning. Short, intense sessions.", 4,
            Routine(
                name = "Mixed Conditioning",
                days = listOf(
                    day("Lift + Engine", ex(HANG_CLEAN, 5, 3, 120), ex(FRONT_SQUAT, 3, 6, 120), cardio(ROWER, 12)),
                    day("Gymnastic + Sprint", ex(PULLUP, 5, 8, 60, 1), ex(PUSHUP, 5, 15, 60, 1), ex(BOX_JUMP, 4, 8, 60), ex(BURPEE, 3, 12, 60)),
                    day("Heavy + Swing", ex(DEADLIFT, 4, 5, 150), ex(OHP, 4, 6, 120), ex(KB_SWING, 4, 20, 60), ex(THRUSTER, 3, 10, 90)),
                    day("Long engine", cardio(BIKE, 30), ex(HLR, 3, 12, 60)),
                ),
            ),
        ),
        StarterRoutine(
            "hybrid", "Two lifting days, two endurance days, one mixed day.", 5,
            Routine(
                name = "Hybrid Athlete",
                days = listOf(
                    day("Lower strength", ex(SQUAT, 4, 5, 180), ex(RDL, 3, 8, 150), ex(CALF, 3, 12, 60), on = setOf(MONDAY)),
                    day("Zone 2", cardio(RUN, 40), on = setOf(TUESDAY)),
                    day("Upper strength", ex(BENCH, 4, 5, 180), ex(PULLUP, 4, 6, 150), ex(OHP, 3, 8), ex(CROSSOVER, 3, 12, 60), on = setOf(WEDNESDAY)),
                    day("Tempo", cardio(RUN, 30), on = setOf(FRIDAY)),
                    day("Mixed", ex(KB_SWING, 4, 15, 60), ex(BSS, 3, 10), cardio(ROWER, 15), on = setOf(SATURDAY)),
                ),
            ),
        ),
    )

    private val order = mapOf(
        AthleteMode.LIFTER to listOf("full-body", "upper-lower", "ppl"),
        AthleteMode.POWERLIFTER to listOf("strength-5x5", "powerlifting"),
        AthleteMode.RUNNER to listOf("runner", "hybrid"),
        AthleteMode.CROSSFIT to listOf("conditioning", "hybrid"),
        AthleteMode.HYBRID to listOf("hybrid", "runner", "upper-lower"),
    )

    /** Every template, the ones that suit [mode] first. */
    fun suggestedFor(mode: AthleteMode): List<StarterRoutine> {
        val first = order.getValue(mode)
        return all.sortedBy { first.indexOf(it.key).let { i -> if (i < 0) Int.MAX_VALUE else i } }
    }
}
