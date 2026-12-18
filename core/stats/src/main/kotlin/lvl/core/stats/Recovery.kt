package lvl.core.stats

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * A buff or debuff for today, from last night's sleep, HRV and resting heart rate. [modifiers] change today's
 * effective stats (for the Gates) by a share, e.g. 0.05 = +5%. Effects never touch XP or levels.
 */
enum class StatusEffect(val title: String, val buff: Boolean, val modifiers: Map<Stat, Double>, val advice: String) {
    WELL_RESTED(
        "Well Rested", true, Stat.entries.associateWith { 0.05 },
        "A full night's sleep. Good day to push a top set.",
    ),
    PRIMED(
        "Primed", true, mapOf(Stat.STR to 0.10, Stat.AGI to 0.10),
        "HRV is above your normal: your body has recovered. Go for it.",
    ),
    FATIGUED(
        "Fatigued", false, mapOf(Stat.AGI to -0.10, Stat.SENSE to -0.10),
        "Short sleep. Keep the weights, cut a set or two, and get to bed early.",
    ),
    STRAINED(
        "Strained", false, mapOf(Stat.STR to -0.10, Stat.STA to -0.10),
        "HRV is low or resting heart rate is up compared with your normal. A lighter session or a walk is the smart move.",
    ),
}

/**
 * Today's recovery picture. Null fields mean no data. [hrvZ] is today's HRV against your own baseline in standard
 * deviations (on a log scale); [restingDelta] is today's resting heart rate minus your baseline.
 */
data class RecoveryStatus(
    val effects: List<StatusEffect>,
    val sleepMinutes: Int?,
    val hrvMs: Double?,
    val hrvZ: Double?,
    val restingHr: Int?,
    val restingDelta: Double?,
) {
    /** Today's multiplier per stat: 1.0 plus every effect's share. */
    val multipliers: Map<Stat, Double>
        get() = Stat.entries.associateWith { st -> 1.0 + effects.sumOf { it.modifiers[st] ?: 0.0 } }

    companion object {
        val NONE = RecoveryStatus(emptyList(), null, null, null, null, null)
    }
}

/**
 * Sleep, HRV and resting heart rate, judged against your own history, never population norms. The approach follows
 * HRV-guided training as open-source readiness tools do it (see docs/decisions/0013-recovery.md): log-transform RMSSD,
 * compare with your rolling baseline in standard deviations, and only react to a clear change.
 */
object Recovery {
    const val GOOD_SLEEP_MINUTES = 7 * 60 + 30
    const val POOR_SLEEP_MINUTES = 6 * 60
    /** Nights at or above this earn SENSE XP. */
    const val RESTFUL_SLEEP_MINUTES = 7 * 60
    const val BASELINE_DAYS = 30L
    const val MIN_BASELINE_VALUES = 7
    const val HRV_HIGH_Z = 0.5
    const val HRV_LOW_Z = -1.0
    const val RESTING_UP_BPM = 5.0

    const val SLEEP_SENSE_XP = 3.0
    const val HRV_SENSE_XP = 2.0
    const val RESTING_STA_XP_PER_BPM = 10.0
    const val RESTING_STA_WEEK_CAP = 30.0

    private data class Baseline(val mean: Double, val sd: Double)

    private fun baseline(values: List<Double>): Baseline? {
        if (values.size < MIN_BASELINE_VALUES) return null
        val mean = values.average()
        val sd = sqrt(values.sumOf { (it - mean) * (it - mean) } / (values.size - 1))
        return Baseline(mean, sd)
    }

    private fun window(activity: List<ActivityDay>, day: LocalDate) =
        activity.filter { it.day < day && it.day >= day.minusDays(BASELINE_DAYS) }

    /** HRV z-score for [day]: ln(RMSSD) against the 30 days before it. Null without the day's value or a baseline. */
    fun hrvZ(activity: List<ActivityDay>, day: LocalDate): Double? {
        val today = activity.firstOrNull { it.day == day }?.hrvMs?.takeIf { it > 0 } ?: return null
        val b = baseline(window(activity, day).mapNotNull { it.hrvMs?.takeIf { v -> v > 0 }?.let(::ln) }) ?: return null
        // A floor on the spread, so a very steady baseline doesn't turn a 2% wobble into an alarm.
        return (ln(today) - b.mean) / max(b.sd, 0.05)
    }

    /** Resting heart rate on [day] minus the mean of the 30 days before it. */
    fun restingDelta(activity: List<ActivityDay>, day: LocalDate): Double? {
        val today = activity.firstOrNull { it.day == day }?.restingHr ?: return null
        val b = baseline(window(activity, day).mapNotNull { it.restingHr?.toDouble() }) ?: return null
        return today - b.mean
    }

    fun status(activity: List<ActivityDay>, today: LocalDate): RecoveryStatus {
        val a = activity.firstOrNull { it.day == today } ?: return RecoveryStatus.NONE
        val z = hrvZ(activity, today)
        val rest = restingDelta(activity, today)
        val sleep = a.sleepMinutes
        val effects = buildList {
            if (sleep != null && sleep >= GOOD_SLEEP_MINUTES) add(StatusEffect.WELL_RESTED)
            if (z != null && z >= HRV_HIGH_Z && (sleep == null || sleep >= POOR_SLEEP_MINUTES)) add(StatusEffect.PRIMED)
            if (sleep != null && sleep < POOR_SLEEP_MINUTES) add(StatusEffect.FATIGUED)
            if ((z != null && z <= HRV_LOW_Z) || (rest != null && rest >= RESTING_UP_BPM)) add(StatusEffect.STRAINED)
        }
        return RecoveryStatus(effects, sleep, a.hrvMs, z, a.restingHr, rest)
    }

    /**
     * XP earned from recovery, per day: a restful night and HRV at or above your normal each add SENSE; each week your
     * average resting heart rate is lower than the four weeks before adds STA (capped). Never negative.
     */
    fun xp(activity: List<ActivityDay>): Map<LocalDate, Map<Stat, Double>> {
        val out = mutableMapOf<LocalDate, MutableMap<Stat, Double>>()
        fun add(day: LocalDate, stat: Stat, xp: Double) { if (xp > 0) out.getOrPut(day) { mutableMapOf() }.merge(stat, xp, Double::plus) }
        activity.forEach { a ->
            if ((a.sleepMinutes ?: 0) >= RESTFUL_SLEEP_MINUTES) add(a.day, Stat.SENSE, SLEEP_SENSE_XP)
            val z = hrvZ(activity, a.day)
            if (z != null && z >= 0) add(a.day, Stat.SENSE, HRV_SENSE_XP)
        }
        val byWeek = activity.filter { it.restingHr != null }
            .groupBy { it.day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
            .mapValues { (_, days) -> days.map { it.restingHr!!.toDouble() }.average() }
        byWeek.forEach { (week, avg) ->
            val before = (1L..4L).mapNotNull { byWeek[week.minusWeeks(it)] }
            if (before.size >= 2) {
                val drop = before.average() - avg
                add(week, Stat.STA, min(RESTING_STA_WEEK_CAP, drop * RESTING_STA_XP_PER_BPM))
            }
        }
        return out
    }
}
