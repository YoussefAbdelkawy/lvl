package lvl.core.stats

import com.google.common.truth.Truth.assertThat
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.random.Random
import lvl.core.model.Muscle
import lvl.core.model.SetType
import lvl.core.model.StatFeed
import lvl.core.model.WorkoutSource
import org.junit.Test

/**
 * A year of typical training for three athletes (spec section 18: "simulated test lifters"). Checks that their builds
 * differ, that no stat explodes, and that the stats they train keep growing instead of stalling.
 */
class YearSimulationTest {
    private val start = LocalDate.of(2026, 1, 5) // a Monday
    private val days = (0L until 364L).map { start.plusDays(it) }
    private val rnd = Random(7)

    private fun lift(day: LocalDate, ex: String, muscle: Muscle, kg: Double, reps: Int, sets: Int, feeds: StatFeed = StatFeed.STRENGTH) =
        List(sets) { SetRecord(day, ex, feeds, listOf(muscle), emptyList(), SetType.WORKING, WorkoutSource.LIVE, kg, reps) } +
            SetRecord(day, ex, feeds, listOf(muscle), emptyList(), SetType.WARMUP, WorkoutSource.LIVE, kg * 0.5, 8)

    private fun hold(day: LocalDate, ex: String, muscle: Muscle, seconds: Int, sets: Int) =
        List(sets) { SetRecord(day, ex, StatFeed.SENSE, listOf(muscle), emptyList(), SetType.WORKING, WorkoutSource.LIVE, seconds = seconds) }

    /** Slow linear progress with a little noise, like a real log. */
    private fun kg(base: Double, week: Int) = (base * (1 + week * 0.006) * (1 + rnd.nextDouble(-0.02, 0.02)) / 2.5).toInt() * 2.5

    private fun powerlifter(): Pair<List<SetRecord>, List<ActivityDay>> {
        val sets = days.flatMap { d ->
            val w = ((d.toEpochDay() - start.toEpochDay()) / 7).toInt()
            when (d.dayOfWeek) {
                DayOfWeek.MONDAY -> lift(d, "squat", Muscle.QUADS, kg(140.0, w), 3, 5) + lift(d, "leg curl", Muscle.HAMSTRINGS, kg(40.0, w), 8, 3)
                DayOfWeek.TUESDAY -> lift(d, "bench", Muscle.CHEST, kg(100.0, w), 3, 5) + lift(d, "row", Muscle.UPPER_BACK, kg(80.0, w), 6, 4)
                DayOfWeek.THURSDAY -> lift(d, "deadlift", Muscle.HAMSTRINGS, kg(180.0, w), 2, 5) + lift(d, "pull-up", Muscle.UPPER_BACK, kg(10.0, w), 5, 3)
                DayOfWeek.SATURDAY -> lift(d, "squat", Muscle.QUADS, kg(120.0, w), 5, 4) + lift(d, "bench", Muscle.CHEST, kg(85.0, w), 5, 4)
                else -> emptyList()
            }
        }
        return sets to days.map { ActivityDay(it, 6_000, 0) }
    }

    private fun runner(): Pair<List<SetRecord>, List<ActivityDay>> {
        val sets = days.flatMap { d ->
            val w = ((d.toEpochDay() - start.toEpochDay()) / 7).toInt()
            when (d.dayOfWeek) {
                DayOfWeek.TUESDAY -> lift(d, "goblet squat", Muscle.QUADS, kg(24.0, w), 12, 3) + hold(d, "plank", Muscle.ABS, 45, 3)
                DayOfWeek.THURSDAY -> lift(d, "sprint", Muscle.HAMSTRINGS, 0.0, 0, 0) +
                    List(6) { SetRecord(d, "sprint", StatFeed.AGILITY, listOf(Muscle.HAMSTRINGS), emptyList(), SetType.WORKING, WorkoutSource.LIVE, meters = 200) }
                DayOfWeek.FRIDAY -> lift(d, "split squat", Muscle.QUADS, kg(20.0, w), 10, 3)
                else -> emptyList()
            }
        }
        val runs = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.SATURDAY)
        val activity = days.map { d -> ActivityDay(d, 11_000, if (d.dayOfWeek in runs) 45 else 0, if (d.dayOfWeek in runs) 150 else null) }
        return sets to activity
    }

    /** Trains every quality: heavy and moderate lifting, jumps, two runs, mobility. */
    private fun balanced(): Pair<List<SetRecord>, List<ActivityDay>> {
        val sets = days.flatMap { d ->
            val w = ((d.toEpochDay() - start.toEpochDay()) / 7).toInt()
            when (d.dayOfWeek) {
                DayOfWeek.MONDAY -> lift(d, "squat", Muscle.QUADS, kg(100.0, w), 5, 4) + lift(d, "bench", Muscle.CHEST, kg(65.0, w), 10, 3) + hold(d, "plank", Muscle.ABS, 45, 2)
                DayOfWeek.WEDNESDAY -> lift(d, "deadlift", Muscle.HAMSTRINGS, kg(120.0, w), 5, 3) + lift(d, "row", Muscle.UPPER_BACK, kg(60.0, w), 10, 3) + hold(d, "stretch", Muscle.HIP_FLEXORS, 60, 3)
                DayOfWeek.FRIDAY -> lift(d, "box jump", Muscle.QUADS, 0.0, 6, 4, StatFeed.AGILITY) + lift(d, "ohp", Muscle.DELTOIDS, kg(45.0, w), 6, 3) + lift(d, "pull-up", Muscle.UPPER_BACK, kg(5.0, w), 8, 3)
                else -> emptyList()
            }
        }
        val runs = setOf(DayOfWeek.TUESDAY, DayOfWeek.SATURDAY)
        val activity = days.map { d -> ActivityDay(d, 8_000, if (d.dayOfWeek in runs) 30 else 0, if (d.dayOfWeek in runs) 140 else null) }
        return sets to activity
    }

    private fun at(data: Pair<List<SetRecord>, List<ActivityDay>>, day: Long): HunterState {
        val until = start.plusDays(day)
        return StatEngine.compute(data.first.filter { it.day <= until }, data.second.filter { it.day <= until }, until)
    }

    private val athletes = mapOf("powerlifter" to powerlifter(), "runner" to runner(), "balanced" to balanced())

    @Test fun buildsDiffer() {
        val builds = athletes.mapValues { at(it.value, 363).build }
        println("Builds after a year: $builds")
        athletes.forEach { (n, d) -> println("$n: " + at(d, 363).stats.mapValues { it.value.level } + " level " + at(d, 363).level) }
        assertThat(builds.values.toSet()).hasSize(3)
    }

    @Test fun eachAthleteLeadsInWhatTheyTrain() {
        fun lead(name: String) = at(athletes.getValue(name), 363).stats.maxBy { it.value.xp }.key
        assertThat(lead("powerlifter")).isEqualTo(Stat.STR)
        assertThat(lead("runner")).isEqualTo(Stat.STA)
        val balanced = at(athletes.getValue("balanced"), 363).stats.mapValues { it.value.level }
        assertThat(balanced.values.max().toDouble() / balanced.values.sum()).isLessThan(0.45)
    }

    @Test fun noStatExplodes() {
        athletes.values.forEach { d ->
            val s = at(d, 363)
            s.stats.values.forEach { assertThat(it.level).isLessThan(150) }
            assertThat(s.stats.getValue(Stat.STA).xp).isAtMost(364 * StatEngine.STA_DAILY_CAP + 52 * StatEngine.ACTIVE_WEEK_SENSE)
        }
    }

    @Test fun trainedStatsKeepGrowingAllYear() {
        val main = mapOf("powerlifter" to Stat.STR, "runner" to Stat.STA, "balanced" to Stat.STR)
        main.forEach { (name, stat) ->
            val levels = listOf(90L, 180L, 270L, 363L).map { at(athletes.getValue(name), it).stats.getValue(stat).level }
            assertThat(levels).isInStrictOrder()
            // Second-half growth is at least a third of the first half's: slower, but no stall.
            assertThat(levels[3] - levels[1]).isAtLeast((levels[1] - 0) / 3)
        }
    }
}
