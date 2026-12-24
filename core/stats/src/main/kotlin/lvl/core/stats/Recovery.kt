package lvl.core.stats

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * A buff or debuff for today, from recovery data or from training habits. [modifiers] change today's effective stats
 * (for the Gates) by a share, e.g. 0.05 = +5%. [cause] says what triggered it. Effects never touch XP or levels.
 * The set was decided on 2026-12-21 (the loot, gear, Essence and buffs proposal).
 */
enum class StatusEffect(
    val title: String,
    val buff: Boolean,
    val modifiers: Map<Stat, Double>,
    val cause: String,
    val advice: String,
) {
    WELL_RESTED(
        "Well Rested", true, all(0.05), "7.5 h or more asleep.",
        "A full night's sleep. Good day to push a top set.",
    ),
    PRIMED(
        "Primed", true, mapOf(Stat.STR to 0.10, Stat.AGI to 0.10), "HRV is above your normal.",
        "Your body has recovered. Go for it.",
    ),
    /** Its stats are the ones the last session trained; [modifiers] is a placeholder (see [RecoveryStatus.modifiers]). */
    POST_WORKOUT_SURGE(
        "Post-Workout Surge", true, emptyMap(), "You logged a workout in the last 3 hours.",
        "The stats you just trained are running hot. A Gate now hits harder.",
    ),
    PR_GLOW(
        "PR Glow", true, mapOf(Stat.STR to 0.10), "You set a personal record today.",
        "New best. Enjoy it, and log your next session the same way.",
    ),
    ON_A_ROLL(
        "On a Roll", true, all(0.05), "Every planned session done this week so far.",
        "Keep the streak going. Consistency is the real cheat code.",
    ),
    COMEBACK(
        "Comeback", true, all(0.10), "First workout after 7 or more days off (lasts 3 days).",
        "Welcome back. Ease in: the buff does the heavy lifting in the Gates.",
    ),
    ACTIVE_DAY(
        "Active Day", true, mapOf(Stat.STA to 0.05, Stat.AGI to 0.05), "Steps 30% above your 30-day average.",
        "Lots of moving today. Your legs are warmed up.",
    ),
    STEADY_CLOCK(
        "Steady Clock", true, mapOf(Stat.SENSE to 0.05), "Bedtime within 30 minutes of your usual on 5 of the last 7 nights.",
        "A regular bedtime is one of the best things for recovery. Keep it up.",
    ),
    DEEP_SLEEPER(
        "Deep Sleeper", true, mapOf(Stat.SENSE to 0.05, Stat.VIT to 0.05), "More deep and REM sleep than your normal.",
        "High-quality sleep last night. Recovery is working.",
    ),
    FATIGUED(
        "Fatigued", false, mapOf(Stat.AGI to -0.10, Stat.SENSE to -0.10), "Under 6 h asleep.",
        "Short sleep. Keep the weights, cut a set or two, and get to bed early.",
    ),
    STRAINED(
        "Strained", false, mapOf(Stat.STR to -0.10, Stat.STA to -0.10), "HRV is low or resting heart rate is up compared with your normal.",
        "A lighter session or a walk is the smart move.",
    ),
    RESTLESS_NIGHT(
        "Restless Night", false, mapOf(Stat.SENSE to -0.05), "Enough hours, but much more time awake than usual.",
        "Cut screens and caffeine late in the day.",
    ),
    NIGHT_OWL(
        "Night Owl", false, mapOf(Stat.AGI to -0.05), "Bedtime 2 h or more later than your usual.",
        "Aim for your usual time tonight.",
    ),
    OVERREACHED(
        "Overreached", false, mapOf(Stat.VIT to -0.05), "This week's volume is 40% above your 4-week average, or the same muscle group was trained hard 2 days running.",
        "A deload day helps you grow.",
    ),
    DESK_DAY(
        "Desk Day", false, mapOf(Stat.STA to -0.05), "Yesterday's steps were under 30% of your average.",
        "A 20-minute walk clears it.",
    ),
    UNDER_THE_WEATHER(
        "Under the Weather", false, all(-0.10), "Resting heart rate well up and HRV well down together.",
        "Rest. Weekly quests and streaks pause for free while this lasts.",
    ),
}

private fun all(share: Double) = Stat.entries.associateWith { share }

/**
 * Today's recovery picture. Null fields mean no data. [hrvZ] is today's HRV against your own baseline in standard
 * deviations (on a log scale); [restingDelta] is today's resting heart rate minus your baseline. [surgeStats] are the
 * stats behind a Post-Workout Surge. [debuffScale] shrinks debuffs for hunters with high STA (1.0 = full strength).
 */
data class RecoveryStatus(
    val effects: List<StatusEffect>,
    val sleepMinutes: Int?,
    val hrvMs: Double?,
    val hrvZ: Double?,
    val restingHr: Int?,
    val restingDelta: Double?,
    val surgeStats: Set<Stat> = emptySet(),
    val debuffScale: Double = 1.0,
) {
    /** What one effect does today, after STA softening for debuffs. */
    fun modifiers(e: StatusEffect): Map<Stat, Double> {
        val base = if (e == StatusEffect.POST_WORKOUT_SURGE) surgeStats.associateWith { Recovery.SURGE_SHARE } else e.modifiers
        return if (e.buff) base else base.mapValues { it.value * debuffScale }
    }

    /** Today's multiplier per stat: buffs add up to at most +20%, debuffs to at most -15%. */
    val multipliers: Map<Stat, Double>
        get() = Stat.entries.associateWith { st ->
            val up = effects.filter { it.buff }.sumOf { modifiers(it)[st] ?: 0.0 }.coerceAtMost(Recovery.MAX_BUFF)
            val down = effects.filter { !it.buff }.sumOf { modifiers(it)[st] ?: 0.0 }.coerceAtLeast(-Recovery.MAX_DEBUFF)
            1.0 + up + down
        }

    /** Under the Weather pauses weekly quests and streaks (nothing counts as missed while it lasts). */
    val restDay: Boolean get() = StatusEffect.UNDER_THE_WEATHER in effects

    companion object {
        val NONE = RecoveryStatus(emptyList(), null, null, null, null, null)
    }
}

/** What today's effects need beyond Health Connect days and sets. */
data class DayContext(
    /** How many days a week the hunter plans to train (Settings). */
    val trainingDaysPerWeek: Int = 0,
    /** When the most recent workout ended, and the time now (epoch millis). */
    val lastWorkoutEnd: Long? = null,
    val now: Long? = null,
    /** Stats the most recent workout trained. */
    val lastWorkoutStats: Set<Stat> = emptySet(),
    /** Days with a personal record. */
    val prDays: Set<LocalDate> = emptySet(),
    /** The hunter's STA level, for softening debuffs. */
    val staLevel: Int = 0,
)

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

    const val MAX_BUFF = 0.20
    const val MAX_DEBUFF = 0.15
    const val SURGE_SHARE = 0.10
    const val SURGE_MILLIS = 3 * 60 * 60 * 1000L
    const val COMEBACK_GAP_DAYS = 7L
    const val COMEBACK_LASTS_DAYS = 3L
    const val ACTIVE_DAY_RATIO = 1.3
    const val DESK_DAY_RATIO = 0.3
    const val STEADY_WINDOW_MINUTES = 30
    const val NIGHT_OWL_MINUTES = 120
    const val RESTLESS_RATIO = 1.3
    const val RESTLESS_MIN_EXTRA_MINUTES = 10
    const val OVERREACH_RATIO = 1.4
    /** Hard sets on one body group in a day that count as "hard" for Overreached. */
    const val HARD_GROUP_SETS = 6
    const val WEATHER_RESTING_BPM = 8.0
    const val WEATHER_HRV_Z = -1.5

    /** Each 10 STA levels shrinks debuffs by 10%, down to half at most. */
    fun debuffScale(staLevel: Int): Double = (1.0 - 0.1 * (staLevel.coerceAtLeast(0) / 10)).coerceAtLeast(0.5)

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

    fun status(
        activity: List<ActivityDay>,
        today: LocalDate,
        sets: List<SetRecord> = emptyList(),
        context: DayContext = DayContext(),
    ): RecoveryStatus {
        val a = activity.firstOrNull { it.day == today }
        val z = hrvZ(activity, today)
        val rest = restingDelta(activity, today)
        val sleep = a?.sleepMinutes
        val trained = sets.filter { it.type != lvl.core.model.SetType.WARMUP }.map { it.day }.toSortedSet()
        val surge = context.lastWorkoutEnd != null && context.now != null && context.lastWorkoutStats.isNotEmpty() &&
            context.now - context.lastWorkoutEnd in 0..SURGE_MILLIS
        val weather = rest != null && z != null && rest >= WEATHER_RESTING_BPM && z <= WEATHER_HRV_Z
        val effects = buildList {
            // Recovery (no watch, no data: none of these can fire).
            if (sleep != null && sleep >= GOOD_SLEEP_MINUTES) add(StatusEffect.WELL_RESTED)
            if (z != null && z >= HRV_HIGH_Z && (sleep == null || sleep >= POOR_SLEEP_MINUTES)) add(StatusEffect.PRIMED)
            if (steadyClock(activity, today)) add(StatusEffect.STEADY_CLOCK)
            if (deepSleeper(activity, today)) add(StatusEffect.DEEP_SLEEPER)
            // Training habits.
            if (surge) add(StatusEffect.POST_WORKOUT_SURGE)
            if (today in context.prDays) add(StatusEffect.PR_GLOW)
            if (onARoll(trained, today, context.trainingDaysPerWeek)) add(StatusEffect.ON_A_ROLL)
            if (comeback(trained, today)) add(StatusEffect.COMEBACK)
            if (activeDay(activity, today)) add(StatusEffect.ACTIVE_DAY)
            // Debuffs.
            if (weather) {
                // The stronger warning replaces Strained rather than stacking with it.
                add(StatusEffect.UNDER_THE_WEATHER)
            } else if ((z != null && z <= HRV_LOW_Z) || (rest != null && rest >= RESTING_UP_BPM)) {
                add(StatusEffect.STRAINED)
            }
            if (sleep != null && sleep < POOR_SLEEP_MINUTES) add(StatusEffect.FATIGUED)
            else if (restless(activity, today)) add(StatusEffect.RESTLESS_NIGHT)
            if (nightOwl(activity, today)) add(StatusEffect.NIGHT_OWL)
            if (overreached(sets, today)) add(StatusEffect.OVERREACHED)
            if (deskDay(activity, today)) add(StatusEffect.DESK_DAY)
        }
        if (a == null && effects.isEmpty()) return RecoveryStatus.NONE
        return RecoveryStatus(
            effects = effects,
            sleepMinutes = sleep,
            hrvMs = a?.hrvMs,
            hrvZ = z,
            restingHr = a?.restingHr,
            restingDelta = rest,
            surgeStats = if (surge) context.lastWorkoutStats else emptySet(),
            debuffScale = debuffScale(context.staLevel),
        )
    }

    /** Days that were Under the Weather, for pausing streaks. */
    fun weatherDays(activity: List<ActivityDay>): Set<LocalDate> = activity.map { it.day }.filter { day ->
        val rest = restingDelta(activity, day)
        val z = hrvZ(activity, day)
        rest != null && z != null && rest >= WEATHER_RESTING_BPM && z <= WEATHER_HRV_Z
    }.toSet()

    /** Median bedtime over the 30 nights before [today], in minutes after noon (so 23:30 and 00:30 are 60 apart). */
    private fun usualBedtime(activity: List<ActivityDay>, today: LocalDate): Double? {
        val past = window(activity, today).mapNotNull { it.bedtimeMinute }.sorted()
        if (past.size < MIN_BASELINE_VALUES) return null
        return past[past.size / 2].toDouble()
    }

    fun steadyClock(activity: List<ActivityDay>, today: LocalDate): Boolean {
        val usual = usualBedtime(activity, today.plusDays(1)) ?: return false
        val week = activity.filter { it.day > today.minusDays(7) && it.day <= today }.mapNotNull { it.bedtimeMinute }
        return week.count { kotlin.math.abs(it - usual) <= STEADY_WINDOW_MINUTES } >= 5
    }

    fun nightOwl(activity: List<ActivityDay>, today: LocalDate): Boolean {
        val bed = activity.firstOrNull { it.day == today }?.bedtimeMinute ?: return false
        val usual = usualBedtime(activity, today) ?: return false
        return bed - usual >= NIGHT_OWL_MINUTES
    }

    fun deepSleeper(activity: List<ActivityDay>, today: LocalDate): Boolean {
        fun share(d: ActivityDay): Double? {
            val deep = d.deepRemMinutes ?: return null
            val total = d.sleepMinutes?.takeIf { it > 0 } ?: return null
            return deep.toDouble() / total
        }
        val now = activity.firstOrNull { it.day == today }?.let(::share) ?: return false
        val b = baseline(window(activity, today).mapNotNull(::share)) ?: return false
        return now >= b.mean + HRV_HIGH_Z * max(b.sd, 0.02)
    }

    fun restless(activity: List<ActivityDay>, today: LocalDate): Boolean {
        val a = activity.firstOrNull { it.day == today } ?: return false
        val awake = a.awakeMinutes ?: return false
        if ((a.sleepMinutes ?: 0) < POOR_SLEEP_MINUTES) return false
        val b = baseline(window(activity, today).mapNotNull { it.awakeMinutes?.toDouble() }) ?: return false
        return awake >= b.mean * RESTLESS_RATIO && awake >= b.mean + RESTLESS_MIN_EXTRA_MINUTES
    }

    private fun averageSteps(activity: List<ActivityDay>, before: LocalDate): Double? {
        val steps = activity.filter { it.day < before && it.day >= before.minusDays(BASELINE_DAYS) && it.steps > 0 }.map { it.steps.toDouble() }
        return steps.takeIf { it.size >= MIN_BASELINE_VALUES }?.average()
    }

    fun activeDay(activity: List<ActivityDay>, today: LocalDate): Boolean {
        val steps = activity.firstOrNull { it.day == today }?.steps?.takeIf { it > 0 } ?: return false
        val avg = averageSteps(activity, today) ?: return false
        return steps >= avg * ACTIVE_DAY_RATIO
    }

    /** Zero steps is treated as no data (no phone, no watch), never as a lazy day. */
    fun deskDay(activity: List<ActivityDay>, today: LocalDate): Boolean {
        val yesterday = today.minusDays(1)
        val steps = activity.firstOrNull { it.day == yesterday }?.steps?.takeIf { it > 0 } ?: return false
        val avg = averageSteps(activity, yesterday) ?: return false
        return steps < avg * DESK_DAY_RATIO
    }

    /** Training days this week cover every planned day so far, with at least 2 done. */
    fun onARoll(trained: Set<LocalDate>, today: LocalDate, daysPerWeek: Int): Boolean {
        if (daysPerWeek <= 0) return false
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val done = trained.count { it >= monday && it <= today }
        // Planned sessions due before today, spread evenly through the week.
        val due = kotlin.math.ceil(daysPerWeek * (today.dayOfWeek.value - 1) / 7.0).toInt()
        return done >= 2 && done >= due
    }

    /** The first training day after 7+ days off, and the 2 days after it. */
    fun comeback(trained: Set<LocalDate>, today: LocalDate): Boolean {
        val recent = trained.filter { it <= today && it > today.minusDays(COMEBACK_LASTS_DAYS) }.minOrNull() ?: return false
        val before = trained.filter { it < recent }.maxOrNull() ?: return false
        return java.time.temporal.ChronoUnit.DAYS.between(before, recent) > COMEBACK_GAP_DAYS
    }

    /** The last 7 days' hard sets are 40% above the 4 weeks before, or one body group was hit hard yesterday and today. */
    fun overreached(sets: List<SetRecord>, today: LocalDate): Boolean {
        val hard = sets.filter { it.type != lvl.core.model.SetType.WARMUP && it.day <= today }
        val week = hard.count { it.day > today.minusDays(7) }
        val before = (1..4).map { w -> hard.count { it.day <= today.minusDays(7L * w) && it.day > today.minusDays(7L * (w + 1)) } }
        if (before.all { it > 0 } && week >= before.average() * OVERREACH_RATIO) return true
        fun groups(day: LocalDate) = hard.filter { it.day == day }.flatMap { s -> s.primary.map { it.group }.distinct() }
            .groupingBy { it }.eachCount().filterValues { it >= HARD_GROUP_SETS }.keys
        return (groups(today) intersect groups(today.minusDays(1))).isNotEmpty()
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
