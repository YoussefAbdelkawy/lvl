package lvl.core.stats

import java.time.LocalDate
import java.time.YearMonth
import lvl.core.model.SetType

/**
 * The weekly streak (spec section 10): a week counts when it has at least [target] training days. Never daily.
 *
 * @property weeks finished weeks in a row that met the goal or were covered by a Rest Token, plus this week once it
 *   meets the goal. This week never breaks the streak while it is still running.
 * @property best the longest streak ever, kept as a record.
 * @property tokensLeft Rest Tokens left this calendar month.
 * @property thisWeek training days so far this week.
 */
data class Streak(val weeks: Int, val best: Int, val tokensLeft: Int, val thisWeek: Int, val target: Int) {
    val thisWeekDone get() = thisWeek >= target

    companion object {
        val NONE = Streak(0, 0, StreakEngine.TOKENS_PER_MONTH, 0, 1)
    }
}

object StreakEngine {
    /** Automatic Rest Tokens per calendar month. A token covers one missed week without breaking the streak. */
    const val TOKENS_PER_MONTH = 2

    /**
     * Walks every finished week from the first training week to last week. A missed week spends a token from the
     * month that week starts in; with none left, the streak ends. A covered week keeps the streak but doesn't add to it.
     * A missed week with an Under the Weather day in it ([restDays]) is covered for free, without a token.
     */
    fun compute(sets: List<SetRecord>, target: Int, today: LocalDate, restDays: Set<LocalDate> = emptySet()): Streak {
        val goal = target.coerceIn(1, 7)
        val days = sets.filter { it.type != SetType.WARMUP }.map { it.day }.toSortedSet()
        val thisWeekStart = QuestEngine.weekStart(today)
        val thisWeek = days.count { it >= thisWeekStart && it <= today }
        val used = mutableMapOf<YearMonth, Int>()
        var run = 0
        var best = 0
        val first = days.firstOrNull()
        if (first != null) {
            var week = QuestEngine.weekStart(first)
            while (week < thisWeekStart) {
                val count = days.subSet(week, week.plusDays(7)).size
                val month = YearMonth.from(week)
                when {
                    count >= goal -> run++
                    restDays.any { it >= week && it < week.plusDays(7) } -> Unit
                    (used[month] ?: 0) < TOKENS_PER_MONTH -> used.merge(month, 1, Int::plus)
                    else -> run = 0
                }
                best = maxOf(best, run)
                week = week.plusWeeks(1)
            }
        }
        val current = run + if (thisWeek >= goal) 1 else 0
        val tokensLeft = TOKENS_PER_MONTH - (used[YearMonth.from(today)] ?: 0)
        return Streak(current, maxOf(best, current), tokensLeft.coerceAtLeast(0), thisWeek, goal)
    }
}
