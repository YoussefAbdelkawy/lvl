package lvl.core.stats

import com.google.common.truth.Truth.assertThat
import java.time.LocalDate
import org.junit.Test

class HealthBaseTest {
    private val today = LocalDate.of(2026, 12, 20)

    /** [n] days up to today with a watch's readings: no logged training at all. */
    private fun watch(
        n: Int = 30, steps: Long = 9000, cardio: Int = 0, avgHr: Int? = null,
        sleep: Int? = 450, hrv: Double? = 55.0, rhr: Int? = 58, sleepWobble: Int = 0,
    ) = (0 until n).map {
        ActivityDay(
            today.minusDays(it.toLong()), steps, cardio, avgHr,
            sleepMinutes = sleep?.let { s -> s + if (it % 2 == 0) sleepWobble else -sleepWobble }, hrvMs = hrv, restingHr = rhr,
        )
    }

    @Test fun aWatchAloneGivesNonZeroStats() {
        val s = StatEngine.compute(emptyList(), watch(), today)
        assertThat(s.stats.getValue(Stat.STA).level).isGreaterThan(0)
        assertThat(s.stats.getValue(Stat.VIT).level).isGreaterThan(0)
        assertThat(s.stats.getValue(Stat.SENSE).level).isGreaterThan(0)
        assertThat(s.base.keys).containsExactly(Stat.STA, Stat.VIT, Stat.SENSE)
        assertThat(s.base.getValue(Stat.STA).inputs.map { it.name }).containsExactly("VO2 max (estimated)", "Daily steps")
    }

    @Test fun vo2MaxFollowsUthAndScoresAgainstFriend2022() {
        // 30 years old: max HR 187; resting 55 bpm gives 15.3 × 187 / 55 = 52.0.
        assertThat(HealthBase.vo2Max(55.0, 30)).isWithin(0.1).of(52.0)
        // FRIEND 2022, men 30–39: 50th percentile 39.7, 90th 55.5.
        assertThat(HealthBase.vo2Score(39.7, 35, Sex.MALE)).isWithin(1e-9).of(0.5)
        assertThat(HealthBase.vo2Score(55.5, 35, Sex.MALE)).isWithin(1e-9).of(0.9)
        assertThat(HealthBase.vo2Score(52.0, 35, Sex.FEMALE)).isGreaterThan(HealthBase.vo2Score(52.0, 35, Sex.MALE))
    }

    @Test fun hrvIsAPercentileForAgeAndSex() {
        // Lifelines medians: men 30–34 have 37 ms, men 60–64 have 19 ms.
        assertThat(HealthBase.hrvScore(37.0, 32, Sex.MALE)).isWithin(1e-6).of(0.5)
        assertThat(HealthBase.hrvScore(37.0, 62, Sex.MALE)).isGreaterThan(0.85)
    }

    @Test fun stepsAndSleepFollowRecentDoseResponse() {
        assertThat(HealthBase.stepsScore(7000.0)).isWithin(1e-9).of(0.85)
        assertThat(HealthBase.stepsScore(15000.0)).isEqualTo(1.0)
        assertThat(HealthBase.sleepScore(450.0)).isEqualTo(1.0)
        assertThat(HealthBase.sleepScore(600.0)).isLessThan(HealthBase.sleepScore(450.0))
    }

    @Test fun profileChangesTheEstimateAndMissingFieldsAreNoted() {
        val unknown = HealthBase.window(watch(), today).getValue(Stat.STA)
        assertThat(unknown.notes).hasSize(2)
        assertThat(StatEngine.compute(emptyList(), watch(), today).health.map { it.name }).contains("HRV (RMSSD)")
        val older = HealthBase.window(watch(), today, Profile(age = 55, sex = Sex.MALE)).getValue(Stat.STA)
        assertThat(older.notes).isEmpty()
        // Same resting HR at 55 is a lower VO2 max, but much better for that age group.
        assertThat(older.level).isGreaterThan(unknown.level)
    }

    @Test fun vigorousCardioFeedsAgilityAndCountsDoubleForZoneMinutes() {
        // Resting 58, age 30: HR reserve 129, vigorous from 58 + 77 = 135 bpm.
        val easy = HealthBase.window(watch(cardio = 20, avgHr = 115), today)
        val hard = HealthBase.window(watch(cardio = 20, avgHr = 150), today)
        assertThat(easy).doesNotContainKey(Stat.AGI)
        assertThat(hard).containsKey(Stat.AGI)
        val zone = { m: Map<Stat, BaseStat> -> m.getValue(Stat.STA).inputs.first { it.name == "Zone minutes" }.score }
        assertThat(zone(hard)).isGreaterThan(zone(easy))
    }

    @Test fun regularSleepBeatsIrregularSleepOfTheSameLength() {
        val regular = HealthBase.window(watch(sleepWobble = 10), today).getValue(Stat.SENSE).level
        val irregular = HealthBase.window(watch(sleepWobble = 100), today).getValue(Stat.SENSE).level
        assertThat(regular).isGreaterThan(irregular)
    }

    @Test fun strengthNeverComesFromHealthData() {
        val s = StatEngine.compute(emptyList(), watch(cardio = 30, avgHr = 150), today)
        assertThat(s.base).doesNotContainKey(Stat.STR)
        assertThat(s.stats.getValue(Stat.STR).level).isEqualTo(0)
    }

    @Test fun fitterReadingsGiveHigherBases() {
        val fit = HealthBase.window(watch(rhr = 48, hrv = 90.0), today)
        val unfit = HealthBase.window(watch(rhr = 75, hrv = 25.0), today)
        assertThat(fit.getValue(Stat.STA).level).isGreaterThan(unfit.getValue(Stat.STA).level)
        assertThat(fit.getValue(Stat.VIT).level).isGreaterThan(unfit.getValue(Stat.VIT).level)
    }

    @Test fun aWeekOfDataIsNeededFirst() {
        assertThat(HealthBase.compute(watch(n = 5), today)).isEmpty()
        assertThat(HealthBase.compute(watch(n = 7), today)).isNotEmpty()
    }

    @Test fun aBadMonthNeverLowersTheBase() {
        val good = (30 until 60).map { ActivityDay(today.minusDays(it.toLong()), 9000, 0, hrvMs = 70.0, restingHr = 50) }
        val bad = (0 until 30).map { ActivityDay(today.minusDays(it.toLong()), 9000, 0, hrvMs = 30.0, restingHr = 70) }
        val base = HealthBase.compute(good + bad, today)
        assertThat(base.getValue(Stat.VIT).level).isWithin(1e-9).of(HealthBase.MAX_LEVEL * HealthBase.hrvScore(70.0, Profile.ASSUMED_AGE, null))
        assertThat(base.getValue(Stat.STA).inputs.first().context).contains("resting HR 50 bpm")
    }

    @Test fun healthIsOnlyASupplementToTraining() {
        val best = HealthBase.window(watch(steps = 20000, cardio = 60, avgHr = 170, sleep = 540, hrv = 150.0, rhr = 40), today)
        best.values.forEach { assertThat(it.level).isAtMost(HealthBase.MAX_LEVEL) }
        // A base never picks the build: resting heart rate alone gives STA a base but no training style.
        val s = StatEngine.compute(emptyList(), watch(steps = 0, sleep = null, hrv = null, rhr = 50), today)
        assertThat(s.stats.getValue(Stat.STA).level).isGreaterThan(0)
        assertThat(s.training.getValue(Stat.STA).level).isEqualTo(0)
        assertThat(s.build).isEqualTo("Unawakened")
    }

    @Test fun inputLevelsAddUpToTheBase() {
        val sta = HealthBase.window(watch(cardio = 20, avgHr = 150), today).getValue(Stat.STA)
        assertThat(sta.inputs.sumOf { sta.levelsFrom(it) }).isWithin(1e-9).of(sta.level)
    }

    @Test fun baseIsLeftOutOfForm() {
        val s = StatEngine.compute(emptyList(), watch(sleep = null, hrv = null, steps = 0), today)
        assertThat(s.base.keys).containsExactly(Stat.STA)
        assertThat(s.form.getValue(Stat.STA)).isEqualTo(0.0)
    }
}
