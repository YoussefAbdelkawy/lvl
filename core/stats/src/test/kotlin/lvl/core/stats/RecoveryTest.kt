package lvl.core.stats

import com.google.common.truth.Truth.assertThat
import java.time.LocalDate
import org.junit.Test

class RecoveryTest {
    private val today = LocalDate.of(2026, 12, 16)

    /** 30 steady days before today: 7 h sleep, HRV wobbling around 50 ms, resting HR 60. */
    private fun history(hrv: (Int) -> Double = { 50.0 + (it % 3 - 1) * 2 }, rhr: Int = 60) = (1..30).map {
        ActivityDay(today.minusDays(it.toLong()), 8000, 0, sleepMinutes = 420, hrvMs = hrv(it), restingHr = rhr)
    }

    private fun todayWith(sleep: Int? = null, hrv: Double? = null, rhr: Int? = null) =
        ActivityDay(today, 0, 0, sleepMinutes = sleep, hrvMs = hrv, restingHr = rhr)

    @Test fun noDataMeansNoEffects() {
        assertThat(Recovery.status(emptyList(), today)).isEqualTo(RecoveryStatus.NONE)
        assertThat(Recovery.status(history(), today).effects).isEmpty()
    }

    @Test fun aLongNightIsWellRestedAndAShortOneIsFatigued() {
        assertThat(Recovery.status(listOf(todayWith(sleep = 480)), today).effects).containsExactly(StatusEffect.WELL_RESTED)
        assertThat(Recovery.status(listOf(todayWith(sleep = 330)), today).effects).containsExactly(StatusEffect.FATIGUED)
        assertThat(Recovery.status(listOf(todayWith(sleep = 400)), today).effects).isEmpty()
    }

    @Test fun hrvWellAboveYourNormalIsPrimedAndWellBelowIsStrained() {
        val high = Recovery.status(history() + todayWith(sleep = 420, hrv = 60.0), today)
        assertThat(high.effects).containsExactly(StatusEffect.PRIMED)
        assertThat(high.hrvZ!!).isGreaterThan(Recovery.HRV_HIGH_Z)
        val low = Recovery.status(history() + todayWith(sleep = 420, hrv = 40.0), today)
        assertThat(low.effects).containsExactly(StatusEffect.STRAINED)
    }

    @Test fun hrvNeedsABaselineFirst() {
        val few = history().take(5) + todayWith(hrv = 20.0)
        assertThat(Recovery.hrvZ(few, today)).isNull()
        assertThat(Recovery.status(few, today).effects).isEmpty()
    }

    @Test fun primedIsCancelledByAPoorNight() {
        val s = Recovery.status(history() + todayWith(sleep = 300, hrv = 60.0), today)
        assertThat(s.effects).containsExactly(StatusEffect.FATIGUED)
    }

    @Test fun restingHeartRateUpFiveIsStrained() {
        assertThat(Recovery.status(history() + todayWith(rhr = 66), today).effects).containsExactly(StatusEffect.STRAINED)
        assertThat(Recovery.status(history() + todayWith(rhr = 63), today).effects).isEmpty()
    }

    @Test fun multipliersAddUp() {
        val s = Recovery.status(listOf(todayWith(sleep = 480)), today)
        assertThat(s.multipliers[Stat.STR]).isWithin(1e-9).of(1.05)
        val both = RecoveryStatus(listOf(StatusEffect.WELL_RESTED, StatusEffect.STRAINED), null, null, null, null, null)
        assertThat(both.multipliers[Stat.STR]).isWithin(1e-9).of(0.95)
        assertThat(both.multipliers[Stat.AGI]).isWithin(1e-9).of(1.05)
    }

    @Test fun restfulNightsAndGoodHrvEarnSenseButBadDaysCostNothing() {
        val xp = Recovery.xp(history() + todayWith(sleep = 300, hrv = 30.0))
        assertThat(xp[today]).isNull()
        // Every history night was 7 h: each earns sleep SENSE.
        assertThat(xp[today.minusDays(1)]!![Stat.SENSE]).isAtLeast(Recovery.SLEEP_SENSE_XP)
    }

    @Test fun aFallingRestingHeartRateEarnsStaCapped() {
        val start = LocalDate.of(2026, 10, 5) // a Monday
        val days = (0L until 42L).map { i ->
            val week = i / 7
            ActivityDay(start.plusDays(i), 0, 0, restingHr = if (week < 4) 62 else if (week == 4L) 60 else 50)
        }
        val xp = Recovery.xp(days)
        assertThat(xp[start.plusWeeks(4)]!![Stat.STA]).isWithin(1e-9).of(20.0)
        assertThat(xp[start.plusWeeks(5)]!![Stat.STA]).isWithin(1e-9).of(Recovery.RESTING_STA_WEEK_CAP)
        assertThat(xp[start.plusWeeks(1)]).isNull() // needs two earlier weeks
    }

    @Test fun recoveryXpFlowsIntoStats() {
        val withSleep = StatEngine.compute(emptyList(), history(), today)
        assertThat(withSleep.stats.getValue(Stat.SENSE).xp).isGreaterThan(0.0)
    }
}
