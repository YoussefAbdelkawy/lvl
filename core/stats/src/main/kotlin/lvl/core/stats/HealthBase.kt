package lvl.core.stats

import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt
import java.time.LocalDate

/**
 * A stat's starting level from health data, and the reading that set it, e.g. "Resting heart rate 58 bpm".
 * [level] can be fractional; it is turned into XP with [HealthBase.xp].
 */
data class BaseStat(val level: Double, val reasons: List<String>)

/**
 * Base stats: a small top-up from where your body already is. Training is the main source of every stat and decides
 * the build; health data only makes the numbers fit you better, so each base is capped at a few levels (at most 4).
 * Read from the last [WINDOW_DAYS] of Health
 * Connect (resting heart rate, HRV, sleep, steps, cardio), so a fit person who installs lvl doesn't start at zero.
 * See docs/decisions/0015-health-base-stats.md.
 *
 * - STA: resting heart rate (lower is fitter) plus average daily steps.
 * - VIT: HRV (RMSSD, higher means more recovery capacity).
 * - SENSE: average sleep plus how regular it is.
 * - AGI: weekly cardio minutes (the WHO 150 / 300 minute guidelines).
 * - STR: no health reading measures strength, so STR comes from logged sets only.
 *
 * Base stats never go down: the base is the best of every 30-day window in your history, checked weekly, so a bad
 * month can't take a level away.
 */
object HealthBase {
    const val WINDOW_DAYS = 30L
    /** A metric needs this many days with a value in the window before it counts. */
    const val MIN_DAYS = 7

    private fun lerp(x: Double, x0: Double, x1: Double, y0: Double, y1: Double): Double {
        val t = ((x - x0) / (x1 - x0)).coerceIn(0.0, 1.0)
        return y0 + t * (y1 - y0)
    }

    private fun median(values: List<Double>): Double {
        val s = values.sorted()
        return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2
    }

    /** Resting HR 80 bpm or more gives 0, 45 bpm or less gives 3, linear between. */
    fun restingLevel(bpm: Double) = lerp(bpm, 80.0, 45.0, 0.0, 3.0)

    /** 2,000 steps a day gives 0, 12,000 or more gives 1. */
    fun stepsLevel(steps: Double) = lerp(steps, 2000.0, 12000.0, 0.0, 1.0)

    /** HRV on a log scale: 15 ms gives 0, 100 ms or more gives 3. */
    fun hrvLevel(ms: Double) = if (ms <= 15) 0.0 else (3 * ln(ms / 15) / ln(100.0 / 15)).coerceAtMost(3.0)

    /** 5 h asleep gives 0, 8 h or more gives 2. */
    fun sleepLevel(minutes: Double) = lerp(minutes, 300.0, 480.0, 0.0, 2.0)

    /** Night-to-night spread of 2 h or more gives 0, 30 min or less gives 1. */
    fun regularityLevel(sdMinutes: Double) = lerp(sdMinutes, 120.0, 30.0, 0.0, 1.0)

    /** 150 cardio minutes a week gives 2, 300 or more gives 3. */
    fun cardioLevel(weeklyMinutes: Double) =
        if (weeklyMinutes <= 150) lerp(weeklyMinutes, 0.0, 150.0, 0.0, 2.0) else lerp(weeklyMinutes, 150.0, 300.0, 2.0, 3.0)

    /** Base stats from the [WINDOW_DAYS] days up to and including [end]. Stats without enough data are left out. */
    fun window(activity: List<ActivityDay>, end: LocalDate): Map<Stat, BaseStat> {
        val days = activity.filter { it.day <= end && it.day > end.minusDays(WINDOW_DAYS) }
        val out = mutableMapOf<Stat, BaseStat>()

        val resting = days.mapNotNull { it.restingHr?.takeIf { v -> v > 0 }?.toDouble() }
        val steps = days.filter { it.steps > 0 }.map { it.steps.toDouble() }
        val sta = buildList {
            if (resting.size >= MIN_DAYS) add(restingLevel(median(resting)) to "Resting heart rate ${median(resting).toInt()} bpm")
            if (steps.size >= MIN_DAYS) add(stepsLevel(steps.average()) to "%,d steps a day".format(steps.average().toLong()))
        }
        if (sta.isNotEmpty()) out[Stat.STA] = BaseStat(sta.sumOf { it.first }, sta.map { it.second })

        val hrv = days.mapNotNull { it.hrvMs?.takeIf { v -> v > 0 } }
        if (hrv.size >= MIN_DAYS) {
            val m = median(hrv)
            out[Stat.VIT] = BaseStat(hrvLevel(m), listOf("HRV ${m.toInt()} ms"))
        }

        val sleep = days.mapNotNull { it.sleepMinutes?.takeIf { v -> v > 0 }?.toDouble() }
        if (sleep.size >= MIN_DAYS) {
            val mean = sleep.average()
            val sd = sqrt(sleep.sumOf { (it - mean) * (it - mean) } / (sleep.size - 1))
            out[Stat.SENSE] = BaseStat(
                sleepLevel(mean) + regularityLevel(sd),
                listOf("Sleep ${mean.toInt() / 60} h ${mean.toInt() % 60} min a night", "nights vary by ±${sd.toInt()} min"),
            )
        }

        // Cardio counts only once there are enough days of any health data to judge a week by.
        if (days.size >= MIN_DAYS && days.any { it.cardioMinutes > 0 }) {
            val weekly = days.sumOf { it.cardioMinutes } * 7.0 / max(days.size, 7)
            out[Stat.AGI] = BaseStat(cardioLevel(weekly), listOf("${weekly.toInt()} cardio min a week"))
        }
        return out.filterValues { it.level > 0 }
    }

    /**
     * The base for each stat: the best window (ending on any of your data days, checked every 7 days and on [today])
     * so it never drops. Reasons come from the window that set the best level.
     */
    fun compute(activity: List<ActivityDay>, today: LocalDate): Map<Stat, BaseStat> {
        if (activity.isEmpty()) return emptyMap()
        val first = activity.minOf { it.day }
        val ends = generateSequence(first.plusDays(MIN_DAYS - 1L)) { it.plusDays(7) }.takeWhile { it < today }.toList() + today
        val best = mutableMapOf<Stat, BaseStat>()
        ends.forEach { end ->
            window(activity, end).forEach { (stat, b) -> if (b.level > (best[stat]?.level ?: 0.0)) best[stat] = b }
        }
        return best
    }

    /** Inverse of the level curve for fractional levels. */
    fun xp(level: Double): Double = if (level <= 0) 0.0 else 100 * (level / 5.0).pow(1 / 0.6)
}
