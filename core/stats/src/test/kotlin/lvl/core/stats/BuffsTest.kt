package lvl.core.stats

import com.google.common.truth.Truth.assertThat
import java.time.LocalDate
import lvl.core.model.Muscle
import lvl.core.model.SetType
import lvl.core.model.StatFeed
import lvl.core.model.WorkoutSource
import org.junit.Test

/** The buffs and debuffs Master decided on 2026-12-21, beyond the original four (see RecoveryTest). */
class BuffsTest {
    // A Thursday.
    private val today = LocalDate.of(2026, 12, 17)

    private fun day(
        d: LocalDate,
        steps: Long = 8000,
        sleep: Int? = 440,
        bed: Int? = 660,
        awake: Int? = 20,
        deepRem: Int? = 150,
        hrv: Double? = null,
        rhr: Int? = null,
    ) = ActivityDay(d, steps, 0, sleepMinutes = sleep, hrvMs = hrv, restingHr = rhr, bedtimeMinute = bed, awakeMinutes = awake, deepRemMinutes = deepRem)

    /** 30 ordinary nights before today, with a little day-to-day wobble. */
    private fun past(f: (Int) -> ActivityDay = { day(today.minusDays(it.toLong()), bed = 660 + (it % 3 - 1) * 10, awake = 20 + it % 3, deepRem = 150 + it % 5) }) =
        (1..30).map(f)

    private fun set(d: LocalDate, muscle: Muscle = Muscle.CHEST, kg: Double = 100.0, reps: Int = 5) =
        SetRecord(d, "bench", StatFeed.STRENGTH, listOf(muscle), emptyList(), SetType.WORKING, WorkoutSource.LIVE, kg, reps)

    private fun effects(activity: List<ActivityDay>, sets: List<SetRecord> = emptyList(), ctx: DayContext = DayContext()) =
        Recovery.status(activity, today, sets, ctx).effects

    @Test fun anOrdinaryDayHasNoNewEffects() {
        val e = effects(past() + day(today, bed = 665), ctx = DayContext(trainingDaysPerWeek = 3))
        // Seven steady bedtimes in a row earn Steady Clock; nothing else fires.
        assertThat(e).containsExactly(StatusEffect.STEADY_CLOCK)
    }

    @Test fun bedtimeTwoHoursLateIsANightOwlAndBreaksTheClock() {
        val e = effects(past() + day(today, bed = 790))
        assertThat(e).contains(StatusEffect.NIGHT_OWL)
        val scattered = past { day(today.minusDays(it.toLong()), bed = 600 + (it % 2) * 120) } + day(today, bed = 660)
        assertThat(effects(scattered)).doesNotContain(StatusEffect.STEADY_CLOCK)
    }

    @Test fun moreDeepSleepThanUsualIsADeepSleeper() {
        assertThat(effects(past() + day(today, deepRem = 200))).contains(StatusEffect.DEEP_SLEEPER)
        // Watches without stages never trigger it.
        assertThat(effects(past { day(today.minusDays(it.toLong()), deepRem = null) } + day(today, deepRem = null))).doesNotContain(StatusEffect.DEEP_SLEEPER)
    }

    @Test fun aWakefulNightWithEnoughHoursIsRestless() {
        assertThat(effects(past() + day(today, awake = 45))).contains(StatusEffect.RESTLESS_NIGHT)
        // A short night is Fatigued instead, not both.
        val short = effects(past() + day(today, sleep = 300, awake = 45))
        assertThat(short).contains(StatusEffect.FATIGUED)
        assertThat(short).doesNotContain(StatusEffect.RESTLESS_NIGHT)
    }

    @Test fun stepsDecideActiveAndDeskDays() {
        assertThat(effects(past() + day(today, steps = 11_000))).contains(StatusEffect.ACTIVE_DAY)
        val desk = past().map { if (it.day == today.minusDays(1)) it.copy(steps = 2000) else it } + day(today)
        assertThat(effects(desk)).contains(StatusEffect.DESK_DAY)
        // Zero steps is missing data, never a desk day.
        val none = past().map { if (it.day == today.minusDays(1)) it.copy(steps = 0) else it } + day(today)
        assertThat(effects(none)).doesNotContain(StatusEffect.DESK_DAY)
    }

    @Test fun aWorkoutInTheLastThreeHoursSurgesTheStatsItTrained() {
        val now = 1_000_000_000L
        val ctx = DayContext(lastWorkoutEnd = now - 60 * 60 * 1000, now = now, lastWorkoutStats = setOf(Stat.STR, Stat.VIT))
        val s = Recovery.status(emptyList(), today, emptyList(), ctx)
        assertThat(s.effects).containsExactly(StatusEffect.POST_WORKOUT_SURGE)
        assertThat(s.multipliers[Stat.STR]).isWithin(1e-9).of(1.10)
        assertThat(s.multipliers[Stat.AGI]).isWithin(1e-9).of(1.0)
        val late = ctx.copy(lastWorkoutEnd = now - 4 * 60 * 60 * 1000)
        assertThat(Recovery.status(emptyList(), today, emptyList(), late).effects).isEmpty()
    }

    @Test fun aPersonalRecordGlowsAndCounts() {
        val sets = listOf(set(today.minusDays(7), kg = 100.0), set(today, kg = 105.0), set(today, kg = 107.5))
        assertThat(StatEngine.prsByDay(sets)).containsExactly(today, 2)
        val state = StatEngine.compute(sets, emptyList(), today)
        assertThat(state.recovery.effects).contains(StatusEffect.PR_GLOW)
    }

    @Test fun hittingEveryPlannedSessionIsOnARoll() {
        // Thursday with 3 planned a week: 2 due by now.
        val two = listOf(set(today.minusDays(3)), set(today.minusDays(1)))
        assertThat(effects(emptyList(), two, DayContext(trainingDaysPerWeek = 3))).contains(StatusEffect.ON_A_ROLL)
        val one = listOf(set(today.minusDays(1)))
        assertThat(effects(emptyList(), one, DayContext(trainingDaysPerWeek = 3))).doesNotContain(StatusEffect.ON_A_ROLL)
        // 6 a week: 3 due by Thursday, so 2 isn't enough.
        assertThat(effects(emptyList(), two, DayContext(trainingDaysPerWeek = 6))).doesNotContain(StatusEffect.ON_A_ROLL)
    }

    @Test fun theFirstWorkoutAfterAWeekOffIsAComebackForThreeDays() {
        val sets = listOf(set(today.minusDays(12)), set(today.minusDays(2)))
        assertThat(effects(emptyList(), sets)).contains(StatusEffect.COMEBACK)
        assertThat(Recovery.comeback(sets.map { it.day }.toSet(), today.plusDays(1))).isFalse()
        val shortBreak = listOf(set(today.minusDays(6)), set(today))
        assertThat(effects(emptyList(), shortBreak)).doesNotContain(StatusEffect.COMEBACK)
    }

    @Test fun tooMuchVolumeOrTheSameMuscleTwoDaysRunningIsOverreached() {
        val normal = (1..5).flatMap { w -> List(10) { set(today.minusDays(7L * w + 1)) } }
        assertThat(effects(emptyList(), normal + List(10) { set(today.minusDays(1)) })).doesNotContain(StatusEffect.OVERREACHED)
        assertThat(effects(emptyList(), normal + List(16) { set(today.minusDays(it % 3L + 1), Muscle.entries[it % 4]) })).contains(StatusEffect.OVERREACHED)
        val backToBack = List(6) { set(today.minusDays(1)) } + List(6) { set(today) }
        assertThat(effects(emptyList(), backToBack)).contains(StatusEffect.OVERREACHED)
    }

    @Test fun underTheWeatherReplacesStrainedAndPausesTheStreak() {
        val hist = (1..30).map { ActivityDay(today.minusDays(it.toLong()), 8000, 0, sleepMinutes = 420, hrvMs = 50.0 + (it % 3 - 1) * 2, restingHr = 60) }
        val sick = hist + ActivityDay(today, 8000, 0, sleepMinutes = 420, hrvMs = 35.0, restingHr = 70)
        val s = Recovery.status(sick, today)
        assertThat(s.effects).contains(StatusEffect.UNDER_THE_WEATHER)
        assertThat(s.effects).doesNotContain(StatusEffect.STRAINED)
        assertThat(s.restDay).isTrue()
        assertThat(Recovery.weatherDays(sick)).containsExactly(today)
        // A missed week with a sick day in it is covered without spending a token.
        val monday = QuestEngine.weekStart(today)
        val sets = (1..4L).flatMap { w -> List(3) { i -> set(monday.minusWeeks(w).plusDays(i.toLong())) } }
        // The missed week starts in December, like today, so its token would come out of this month.
        val missed = monday.minusWeeks(1)
        val kept = sets.filter { it.day < missed || it.day >= monday }
        val withSick = StreakEngine.compute(kept, 3, today, setOf(missed.plusDays(2)))
        val without = StreakEngine.compute(kept, 3, today)
        assertThat(withSick.tokensLeft).isEqualTo(without.tokensLeft + 1)
    }

    @Test fun buffsCapAtTwentyAndDebuffsAtFifteenAndStaSoftensDebuffs() {
        val stacked = RecoveryStatus(
            listOf(StatusEffect.WELL_RESTED, StatusEffect.PRIMED, StatusEffect.COMEBACK, StatusEffect.UNDER_THE_WEATHER, StatusEffect.STRAINED),
            null, null, null, null, null,
        )
        // STR: +5 +10 +10 = +25, capped at +20. Debuffs -10 -10 = -20, capped at -15.
        assertThat(stacked.multipliers[Stat.STR]).isWithin(1e-9).of(1.05)
        assertThat(Recovery.debuffScale(0)).isEqualTo(1.0)
        assertThat(Recovery.debuffScale(25)).isWithin(1e-9).of(0.8)
        assertThat(Recovery.debuffScale(200)).isEqualTo(0.5)
        val soft = RecoveryStatus(listOf(StatusEffect.FATIGUED), null, null, null, null, null, debuffScale = 0.5)
        assertThat(soft.multipliers[Stat.AGI]).isWithin(1e-9).of(0.95)
    }
}
