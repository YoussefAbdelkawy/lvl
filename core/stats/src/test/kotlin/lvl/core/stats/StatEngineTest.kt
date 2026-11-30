package lvl.core.stats

import com.google.common.truth.Truth.assertThat
import java.time.LocalDate
import kotlin.math.ln
import lvl.core.model.Muscle
import lvl.core.model.SetType
import lvl.core.model.StatFeed
import lvl.core.model.WorkoutSource
import org.junit.Test

class StatEngineTest {
    private val d0 = LocalDate.of(2026, 1, 5)
    private fun set(
        day: LocalDate = d0.plusDays(30), kg: Double? = 100.0, reps: Int? = 5, ex: String = "bench",
        feeds: StatFeed = StatFeed.STRENGTH, type: SetType = SetType.WORKING, source: WorkoutSource = WorkoutSource.LIVE,
        primary: List<Muscle> = listOf(Muscle.CHEST), seconds: Int? = null,
    ) = SetRecord(day, ex, feeds, primary, listOf(Muscle.TRICEPS), type, source, kg, reps, seconds)

    /** A first set before [d0] ends the calibration window before the sets under test. */
    private val calibrated = listOf(set(day = d0.minusDays(30), kg = 20.0, reps = 1, ex = "other"))

    @Test fun levelCurveIsFastEarlyAndSlowLater() {
        assertThat(StatEngine.level(0.0)).isEqualTo(0)
        assertThat(StatEngine.level(100.0)).isEqualTo(5)
        assertThat(StatEngine.level(1_000.0)).isEqualTo(19)
        assertThat(StatEngine.level(10_000.0)).isEqualTo(79)
        assertThat(StatEngine.xpFor(5)).isWithin(1e-6).of(100.0)
        assertThat(StatEngine.value(StatEngine.xpFor(10)).level).isEqualTo(10)
    }

    @Test fun intensityIsClampedAndAFirstSetCountsAsHard() {
        assertThat(StatEngine.intensity(100.0, null)).isEqualTo(1.0)
        assertThat(StatEngine.intensity(10.0, 100.0)).isEqualTo(0.5)
        assertThat(StatEngine.intensity(200.0, 100.0)).isEqualTo(1.05)
        assertThat(StatEngine.intensity(90.0, 100.0)).isWithin(1e-9).of(0.9)
    }

    @Test fun effortHasDiminishingReturnsAfterSixSetsAndCapsRepsAt15() {
        val sixth = StatEngine.effort(1.0, 10, 6)
        assertThat(sixth).isWithin(1e-9).of(1.0)
        assertThat(StatEngine.effort(1.0, 10, 7)).isWithin(1e-9).of(0.85)
        assertThat(StatEngine.effort(1.0, 10, 8)).isWithin(1e-9).of(0.85 * 0.85)
        assertThat(StatEngine.effort(1.0, 30, 1)).isEqualTo(StatEngine.effort(1.0, 15, 1))
        assertThat(StatEngine.effort(0.5, 10, 1)).isWithin(1e-9).of(0.25)
        assertThat(StatEngine.effort(1.0, 3, 1)).isWithin(1e-9).of(Math.sqrt(0.3))
    }

    @Test fun prBonusIsRatioBased() {
        assertThat(StatEngine.prBonus(102.5, 100.0)).isWithin(1e-6).of(200.0)
        assertThat(StatEngine.prBonus(105.0, 100.0)).isGreaterThan(StatEngine.prBonus(305.0, 300.0))
        assertThat(StatEngine.prBonus(100.0, 100.0)).isEqualTo(0.0)
        assertThat(StatEngine.prBonus(90.0, 100.0)).isEqualTo(0.0)
        assertThat(StatEngine.prBonus(110.0, 100.0)).isWithin(1e-6).of(200 * ln(1.1) / ln(1.025))
    }

    @Test fun repRangesRouteToStrOrVit() {
        assertThat(StatEngine.routeStrength(3)).containsExactly(Stat.STR, 1.0)
        assertThat(StatEngine.routeStrength(6)).containsExactly(Stat.STR, 0.5, Stat.VIT, 0.5)
        assertThat(StatEngine.routeStrength(12)).containsExactly(Stat.VIT, 1.0)
    }

    @Test fun warmupsGiveNoXp() {
        val s = StatEngine.compute(calibrated + set(type = SetType.WARMUP), emptyList(), d0.plusDays(30))
        val base = StatEngine.compute(calibrated, emptyList(), d0.plusDays(30))
        assertThat(s.stats).isEqualTo(base.stats)
    }

    @Test fun didItAsPlannedEarns90PercentAndNoPrBonus() {
        val live = StatEngine.compute(calibrated + set(), emptyList(), d0.plusDays(30)).stats.getValue(Stat.STR).xp
        val planned = StatEngine.compute(calibrated + set(source = WorkoutSource.PLANNED), emptyList(), d0.plusDays(30)).stats.getValue(Stat.STR).xp
        val base = StatEngine.compute(calibrated, emptyList(), d0.plusDays(30)).stats.getValue(Stat.STR).xp
        assertThat(planned - base).isWithin(1e-6).of((live - base) * 0.9)

        val first = set(day = d0.plusDays(30), kg = 100.0)
        val beaten = set(day = d0.plusDays(32), kg = 110.0)
        val liveBeat = StatEngine.compute(calibrated + first + beaten, emptyList(), d0.plusDays(40)).stats.getValue(Stat.STR).xp
        val plannedBeat = StatEngine.compute(calibrated + first + beaten.copy(source = WorkoutSource.PLANNED), emptyList(), d0.plusDays(40)).stats.getValue(Stat.STR).xp
        assertThat(liveBeat - plannedBeat).isGreaterThan(StatEngine.prBonus(e1rm(110.0, 5), e1rm(100.0, 5)) * 0.99)
    }

    @Test fun staminaIsCappedPerDayAndLoggedCardioIsNotCountedTwice() {
        assertThat(StatEngine.stamina(600, 50_000, 180)).isEqualTo(StatEngine.STA_DAILY_CAP)
        val run = SetRecord(d0, "run", StatFeed.STAMINA, listOf(Muscle.QUADS), emptyList(), SetType.WORKING, WorkoutSource.LIVE, seconds = 30 * 60)
        val both = StatEngine.compute(listOf(run), listOf(ActivityDay(d0, 0, 30)), d0)
        val one = StatEngine.compute(emptyList(), listOf(ActivityDay(d0, 0, 30)), d0)
        assertThat(both.stats.getValue(Stat.STA).xp).isEqualTo(one.stats.getValue(Stat.STA).xp)
    }

    @Test fun statsNeverGoDownWhenTrainingStops() {
        val sets = (0 until 60).map { set(day = d0.plusDays(it * 2L), kg = 100.0 + it) }
        val busy = StatEngine.compute(sets, emptyList(), d0.plusDays(120))
        val later = StatEngine.compute(sets, emptyList(), d0.plusDays(400))
        assertThat(later.stats).isEqualTo(busy.stats)
        // Current Form shows the break instead, as information.
        assertThat(later.form.getValue(Stat.STR)).isLessThan(busy.form.getValue(Stat.STR))
        assertThat(busy.form.getValue(Stat.STR)).isGreaterThan(0.5)
    }

    @Test fun calibrationGivesEveryoneTheSameIntensityAtFirst() {
        val light = StatEngine.compute(listOf(set(day = d0, kg = 40.0)), emptyList(), d0)
        val heavy = StatEngine.compute(listOf(set(day = d0, kg = 140.0)), emptyList(), d0)
        assertThat(light.stats.getValue(Stat.STR).xp).isEqualTo(heavy.stats.getValue(Stat.STR).xp)
    }

    @Test fun bodyGroupsGetPrimaryAndSomeSecondaryCredit() {
        val s = StatEngine.compute(calibrated + set(), emptyList(), d0.plusDays(30))
        val chest = s.groups.getValue(lvl.core.model.BodyGroup.CHEST).xp
        val arms = s.groups.getValue(lvl.core.model.BodyGroup.ARMS).xp
        assertThat(arms).isWithin(1e-6).of(chest * 0.4)
    }

    @Test fun activeWeeksFeedSense() {
        val week = (0 until 3).map { set(day = d0.plusDays(it.toLong()), ex = "e$it") }
        val s = StatEngine.compute(week, emptyList(), d0.plusDays(6))
        assertThat(s.activeWeeks).isEqualTo(1)
        assertThat(s.stats.getValue(Stat.SENSE).xp).isEqualTo(StatEngine.ACTIVE_WEEK_SENSE)
    }

    @Test fun theFirstSetAwakensAtLevelOne() {
        assertThat(StatEngine.compute(emptyList(), emptyList(), d0).level).isEqualTo(0)
        assertThat(StatEngine.compute(listOf(set(day = d0)), emptyList(), d0).level).isEqualTo(1)
    }

    @Test fun buildNames() {
        assertThat(StatEngine.buildName(Stat.entries.associateWith { 0 })).isEqualTo("Unawakened")
        assertThat(StatEngine.buildName(Stat.entries.associateWith { 10 })).isEqualTo("Vanguard")
        assertThat(StatEngine.buildName(mapOf(Stat.STR to 40, Stat.VIT to 30, Stat.AGI to 5, Stat.STA to 10, Stat.SENSE to 10))).isEqualTo("Juggernaut")
        assertThat(StatEngine.buildName(mapOf(Stat.STR to 5, Stat.VIT to 10, Stat.AGI to 30, Stat.STA to 40, Stat.SENSE to 10))).isEqualTo("Windrunner")
        assertThat(StatEngine.buildName(mapOf(Stat.STR to 90, Stat.VIT to 10, Stat.AGI to 5, Stat.STA to 5, Stat.SENSE to 5))).isEqualTo("Ironbreaker")
    }
}
