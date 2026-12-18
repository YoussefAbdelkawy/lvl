package lvl.core.stats

import com.google.common.truth.Truth.assertThat
import java.time.LocalDate
import lvl.core.model.Muscle
import lvl.core.model.SetType
import lvl.core.model.StatFeed
import lvl.core.model.WorkoutSource
import org.junit.Test

class StreakEngineTest {
    // A Wednesday, so "this week" is Monday 14 to Sunday 20 December 2026.
    private val today = LocalDate.of(2026, 12, 16)
    private val monday = QuestEngine.weekStart(today)

    private fun set(day: LocalDate, type: SetType = SetType.WORKING) =
        SetRecord(day, "bench", StatFeed.STRENGTH, listOf(Muscle.CHEST), emptyList(), type, WorkoutSource.LIVE, 100.0, 5, null)

    /** [count] training days in the week starting [weeksAgo] Mondays back. */
    private fun week(weeksAgo: Long, count: Int) = (0 until count).map { set(monday.minusWeeks(weeksAgo).plusDays(it.toLong())) }

    @Test fun nothingLoggedMeansNoStreakAndFullTokens() {
        assertThat(StreakEngine.compute(emptyList(), 3, today)).isEqualTo(Streak(0, 0, 2, 0, 3))
    }

    @Test fun finishedWeeksThatMeetTheGoalCountAndThisWeekAddsOnceMet() {
        val sets = week(3, 3) + week(2, 3) + week(1, 4)
        assertThat(StreakEngine.compute(sets, 3, today).weeks).isEqualTo(3)
        val withThisWeek = sets + week(0, 3).filter { it.day <= today }
        assertThat(StreakEngine.compute(withThisWeek, 3, today).weeks).isEqualTo(4)
    }

    @Test fun anUnfinishedWeekNeverBreaksTheStreak() {
        val s = StreakEngine.compute(week(2, 3) + week(1, 3), 3, today)
        assertThat(s.weeks).isEqualTo(2)
        assertThat(s.thisWeek).isEqualTo(0)
        assertThat(s.thisWeekDone).isFalse()
    }

    @Test fun aMissedWeekSpendsARestTokenAndKeepsTheStreak() {
        // Weeks starting 16 Nov, 23 Nov, 30 Nov (missed, a November week), 7 Dec.
        val sets = week(4, 3) + week(3, 3) + week(2, 1) + week(1, 3)
        val s = StreakEngine.compute(sets, 3, today)
        assertThat(s.weeks).isEqualTo(3) // the covered week keeps the streak but doesn't add
        assertThat(s.tokensLeft).isEqualTo(2) // the token came from November
    }

    @Test fun aThirdMissedWeekInOneMonthEndsTheStreakButBestIsKept() {
        val good = week(11, 3) + week(10, 3) + week(9, 3) + week(8, 3) + week(7, 3) // 28 Sep to 26 Oct
        // 2, 9 and 16 November are missed: two tokens cover the first two, the third ends the streak.
        val s = StreakEngine.compute(good + week(3, 3) + week(2, 3) + week(1, 3), 3, today)
        assertThat(s.weeks).isEqualTo(3)
        assertThat(s.best).isEqualTo(5)
    }

    @Test fun tokensLeftCountsThisMonthOnly() {
        // 30 Nov is a November week; 7 Dec missed spends a December token.
        val sets = week(3, 3) + week(2, 3) + week(1, 0)
        assertThat(StreakEngine.compute(sets, 3, today).tokensLeft).isEqualTo(1)
    }

    @Test fun warmUpsDoNotCount() {
        val sets = (0..2).map { set(monday.minusWeeks(1).plusDays(it.toLong()), SetType.WARMUP) } + week(2, 3)
        // The warm-up week spends a token instead of counting.
        assertThat(StreakEngine.compute(sets, 3, today).weeks).isEqualTo(1)
    }
}
