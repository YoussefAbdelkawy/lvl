package lvl.core.stats

import com.google.common.truth.Truth.assertThat
import java.time.LocalDate
import org.junit.Test

class HealthBaseTest {
    private val today = LocalDate.of(2026, 12, 20)

    /** [n] days up to today with a watch's readings: no logged training at all. */
    private fun watch(n: Int = 30, steps: Long = 9000, cardio: Int = 0, sleep: Int? = 450, hrv: Double? = 55.0, rhr: Int? = 58) =
        (0 until n).map { ActivityDay(today.minusDays(it.toLong()), steps, cardio, sleepMinutes = sleep, hrvMs = hrv, restingHr = rhr) }

    @Test fun aWatchAloneGivesNonZeroStats() {
        val s = StatEngine.compute(emptyList(), watch(), today)
        assertThat(s.stats.getValue(Stat.STA).level).isGreaterThan(0)
        assertThat(s.stats.getValue(Stat.VIT).level).isGreaterThan(0)
        assertThat(s.stats.getValue(Stat.SENSE).level).isGreaterThan(0)
        assertThat(s.level).isAtLeast(1)
        assertThat(s.base.keys).containsExactly(Stat.STA, Stat.VIT, Stat.SENSE)
        assertThat(s.base.getValue(Stat.STA).reasons).contains("Resting heart rate 58 bpm")
    }

    @Test fun strengthNeverComesFromHealthData() {
        val s = StatEngine.compute(emptyList(), watch(cardio = 30), today)
        assertThat(s.base).doesNotContainKey(Stat.STR)
        assertThat(s.stats.getValue(Stat.STR).level).isEqualTo(0)
        assertThat(s.base).containsKey(Stat.AGI)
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
        val good = (30 until 60).map { ActivityDay(today.minusDays(it.toLong()), 9000, 0, hrvMs = 80.0, restingHr = 50) }
        val bad = (0 until 30).map { ActivityDay(today.minusDays(it.toLong()), 9000, 0, hrvMs = 30.0, restingHr = 70) }
        val base = HealthBase.compute(good + bad, today)
        assertThat(base.getValue(Stat.VIT).level).isWithin(1e-9).of(HealthBase.hrvLevel(80.0))
        assertThat(base.getValue(Stat.STA).reasons).contains("Resting heart rate 50 bpm")
    }

    @Test fun healthIsOnlyASupplementToTraining() {
        // The fittest possible watch readings still add at most a few levels per stat.
        val best = HealthBase.window(watch(steps = 20000, cardio = 60, sleep = 540, hrv = 150.0, rhr = 40), today)
        best.values.forEach { assertThat(it.level).isAtMost(4.0) }
        // And a base never picks the build: resting heart rate alone gives STA a base but no training style.
        val s = StatEngine.compute(emptyList(), watch(steps = 0, sleep = null, hrv = null, rhr = 50), today)
        assertThat(s.stats.getValue(Stat.STA).level).isGreaterThan(0)
        assertThat(s.build).isEqualTo("Unawakened")
    }

    @Test fun baseIsLeftOutOfForm() {
        val s = StatEngine.compute(emptyList(), watch(sleep = null, hrv = null, steps = 0), today)
        assertThat(s.base.keys).containsExactly(Stat.STA)
        assertThat(s.form.getValue(Stat.STA)).isEqualTo(0.0)
    }
}
