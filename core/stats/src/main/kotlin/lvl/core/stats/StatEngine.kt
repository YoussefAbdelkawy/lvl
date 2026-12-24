package lvl.core.stats

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt
import lvl.core.model.BodyGroup
import lvl.core.model.Muscle
import lvl.core.model.SetType
import lvl.core.model.StatFeed
import lvl.core.model.WorkoutSource

enum class Stat(val label: String) { STR("Strength"), VIT("Vitality"), AGI("Agility"), STA("Stamina"), SENSE("Sense") }

/** One done set, with what the engine needs to know about its exercise. Oldest first. */
data class SetRecord(
    val day: LocalDate,
    val exerciseId: String,
    val feeds: StatFeed,
    val primary: List<Muscle>,
    val secondary: List<Muscle>,
    val type: SetType,
    val source: WorkoutSource,
    val weightKg: Double? = null,
    val reps: Int? = null,
    val seconds: Int? = null,
    val meters: Int? = null,
)

/** A day of movement outside logged lifting: steps and cardio minutes (Health Connect), average heart rate if known. */
data class ActivityDay(
    val day: LocalDate,
    val steps: Long,
    val cardioMinutes: Int,
    val avgHeartRate: Int? = null,
    /** Sleep that ended on this day (the night before), minutes asleep. */
    val sleepMinutes: Int? = null,
    /** Heart rate variability (RMSSD, ms) measured on this day, usually overnight. */
    val hrvMs: Double? = null,
    /** Resting heart rate on this day, bpm. */
    val restingHr: Int? = null,
    /** When last night's sleep started, in minutes after noon the day before (23:00 = 660, 01:00 = 780). */
    val bedtimeMinute: Int? = null,
    /** Minutes marked awake during last night's sleep. */
    val awakeMinutes: Int? = null,
    /** Minutes of deep plus REM sleep last night, when the watch records stages. */
    val deepRemMinutes: Int? = null,
)

data class StatValue(val xp: Double, val level: Int, val progress: Double)

data class HunterState(
    val stats: Map<Stat, StatValue>,
    val groups: Map<BodyGroup, StatValue>,
    val level: Int,
    val build: String,
    /** 0..1 per stat: recent 4 weeks against your best 4 weeks. Information only; it never takes XP away. */
    val form: Map<Stat, Double>,
    val activeWeeks: Int,
    /** Today's buffs and debuffs from sleep, HRV and resting heart rate. */
    val recovery: RecoveryStatus = RecoveryStatus.NONE,
    /** Base stats from health data, already included in [stats]. Empty without Health Connect data. */
    val base: Map<Stat, BaseStat> = emptyMap(),
    /** Each stat from training alone (no health base), for the breakdown. */
    val training: Map<Stat, StatValue> = emptyMap(),
    /** Latest 30 days of health readings, scored, for the dashboard. Empty without Health Connect data. */
    val health: List<BaseInput> = emptyList(),
)

/**
 * Section 7 of the design spec, as pure functions. Every number here can be recomputed from the event log,
 * so changing a constant re-scores all history.
 */
object StatEngine {
    const val CALIBRATION_DAYS = 14L
    const val CALIBRATION_INTENSITY = 0.8
    const val PLANNED_FACTOR = 0.9
    const val STA_DAILY_CAP = 100.0
    const val ACTIVE_WEEK_DAYS = 3
    const val ACTIVE_WEEK_SENSE = 40.0
    private const val SECONDARY_SHARE = 0.4
    /** "Return of the Hunter": after this many days away, the next [COMEBACK_DAYS] training days earn [COMEBACK_BONUS]. */
    const val COMEBACK_GAP_DAYS = 10L
    const val COMEBACK_DAYS = 2
    const val COMEBACK_BONUS = 1.25

    /** StatLevel = floor(5 × (XP/100)^0.6): fast early, slower later. */
    fun level(xp: Double): Int = if (xp <= 0) 0 else floor(5 * (xp / 100).pow(0.6)).toInt()

    /** Inverse of [level]: the XP where a level starts. */
    fun xpFor(level: Int): Double = if (level <= 0) 0.0 else 100 * (level / 5.0).pow(1 / 0.6)

    fun value(xp: Double): StatValue {
        val l = level(xp)
        val from = xpFor(l)
        val to = xpFor(l + 1)
        return StatValue(xp, l, ((xp - from) / (to - from)).coerceIn(0.0, 1.0))
    }

    /** intensity = clamp(e1RM / best e1RM in the last 90 days, 0.5, 1.05). A first-ever set counts as 1.0. */
    fun intensity(e1rm: Double, best90: Double?): Double =
        if (best90 == null || best90 <= 0) 1.0 else (e1rm / best90).coerceIn(0.5, 1.05)

    /**
     * effort = intensity² × √(min(reps, 15) / 10) × 0.85^(hard sets beyond 6 for that muscle that day).
     * Tuned from the spec's linear reps term: with it a heavy triple was worth under a third of a set of ten, and the
     * year simulation pushed every lifter toward VIT. The square root keeps more reps worth more, but not 3:1.
     */
    fun effort(intensity: Double, reps: Int, setOfMuscleToday: Int): Double =
        intensity * intensity * sqrt(min(reps, 15) / 10.0) * 0.85.pow(max(0, setOfMuscleToday - 6))

    /** PR bonus = 200 × ln(new/old) / ln(1.025): ratio-based, so +5 kg on 100 kg beats +5 kg on 300 kg. */
    fun prBonus(new: Double, old: Double): Double = if (old <= 0 || new <= old) 0.0 else 200 * ln(new / old) / ln(1.025)

    /** Where a strength set's XP goes by reps: 1–5 STR, 6 half and half, 7+ VIT. */
    fun routeStrength(reps: Int): Map<Stat, Double> = when {
        reps <= 5 -> mapOf(Stat.STR to 1.0)
        reps == 6 -> mapOf(Stat.STR to 0.5, Stat.VIT to 0.5)
        else -> mapOf(Stat.VIT to 1.0)
    }

    /** The stats a group of sets trained, for Post-Workout Surge. */
    fun statsTrained(sets: List<SetRecord>): Set<Stat> = sets.filter { it.type != SetType.WARMUP }.flatMap { s ->
        when (s.feeds) {
            StatFeed.STRENGTH -> routeStrength(s.reps ?: 10).keys
            StatFeed.AGILITY -> setOf(Stat.AGI)
            StatFeed.SENSE -> setOf(Stat.SENSE)
            StatFeed.STAMINA -> setOf(Stat.STA)
        }
    }.toSet()

    /** STA for a day: cardio minutes weighted by heart rate, plus steps, capped. */
    fun stamina(cardioMinutes: Int, steps: Long, avgHeartRate: Int?): Double {
        val hr = avgHeartRate?.let { (it / 130.0).coerceIn(0.7, 1.3) } ?: 1.0
        return min(STA_DAILY_CAP, cardioMinutes * 2.0 * hr + steps / 1000.0)
    }

    fun compute(
        sets: List<SetRecord>,
        activity: List<ActivityDay>,
        today: LocalDate,
        profile: Profile = Profile(),
        context: DayContext = DayContext(),
    ): HunterState {
        val statXp = Stat.entries.associateWith { 0.0 }.toMutableMap()
        val groupXp = BodyGroup.entries.associateWith { 0.0 }.toMutableMap()
        val daily = mutableMapOf<LocalDate, MutableMap<Stat, Double>>() // for Current Form
        fun add(stat: Stat, xp: Double, day: LocalDate) {
            statXp[stat] = statXp.getValue(stat) + xp
            daily.getOrPut(day) { mutableMapOf() }.merge(stat, xp, Double::plus)
        }

        val firstDay = (sets.map { it.day } + activity.map { it.day }).minOrNull()
        val history = mutableMapOf<String, MutableList<Pair<LocalDate, Double>>>() // exercise -> (day, e1RM or reps)
        val allTimeBest = mutableMapOf<String, Double>()
        val muscleSetsToday = mutableMapOf<Pair<LocalDate, Muscle>, Int>()
        val loggedCardio = mutableMapOf<LocalDate, Int>()
        val comeback = comebackDays(sets)
        val prDays = mutableSetOf<LocalDate>()

        for (s in sets.sortedBy { it.day }) {
            if (s.type == SetType.WARMUP) continue
            val factor = (if (s.source == WorkoutSource.PLANNED) PLANNED_FACTOR else 1.0) * (if (s.day in comeback) COMEBACK_BONUS else 1.0)
            if (s.feeds == StatFeed.STAMINA) {
                loggedCardio.merge(s.day, (s.seconds ?: 0) / 60, Int::plus)
                continue
            }
            val reps = s.reps
            val load = s.weightKg?.takeIf { it > 0 }
            // A set's "size" for intensity: e1RM when weighted, reps when not, time for holds.
            val size = when {
                load != null && reps != null && reps > 0 -> e1rm(load, reps)
                reps != null && reps > 0 -> reps.toDouble()
                s.seconds != null && s.seconds > 0 -> s.seconds.toDouble()
                s.meters != null && s.meters > 0 -> s.meters.toDouble()
                else -> continue
            }
            val past = history.getOrPut(s.exerciseId) { mutableListOf() }
            val best90 = past.filter { it.first >= s.day.minusDays(90) }.maxOfOrNull { it.second }
            val calibrating = firstDay != null && s.day < firstDay.plusDays(CALIBRATION_DAYS)
            // Calibration: during the first two weeks everyone gets the same intensity, so lifting light on purpose early gains nothing later.
            val inten = if (calibrating) CALIBRATION_INTENSITY else intensity(size, best90)
            val muscle = s.primary.firstOrNull()
            val n = muscle?.let { muscleSetsToday.merge(s.day to it, 1, Int::plus)!! } ?: 1
            val repsForEffort = reps ?: when {
                s.seconds != null -> min(15, s.seconds / 6) // a 60 s hold counts like 10 reps
                else -> 10
            }
            val xp = effort(inten, repsForEffort, n) * 10 * factor

            val routes = when (s.feeds) {
                StatFeed.STRENGTH -> routeStrength(repsForEffort)
                StatFeed.AGILITY -> mapOf(Stat.AGI to 1.0)
                StatFeed.SENSE -> mapOf(Stat.SENSE to 1.0)
                StatFeed.STAMINA -> emptyMap()
            }
            routes.forEach { (stat, share) -> add(stat, xp * share, s.day) }

            s.primary.forEach { groupXp.merge(it.group, xp / s.primary.size, Double::plus) }
            s.secondary.forEach { groupXp.merge(it.group, xp * SECONDARY_SHARE / max(1, s.secondary.size), Double::plus) }

            // PR bonus, ratio-based, only when beating an earlier best (never from "did it as planned").
            val prev = allTimeBest[s.exerciseId]
            if (prev != null && s.source != WorkoutSource.PLANNED && load != null) {
                val bonus = prBonus(size, prev)
                if (bonus > 0) {
                    routes.forEach { (stat, share) -> add(stat, bonus * share, s.day) }
                    prDays += s.day
                }
            }
            if (s.source != WorkoutSource.PLANNED) allTimeBest[s.exerciseId] = max(prev ?: 0.0, size)
            past += s.day to size
        }

        // STA: the larger of logged cardio and Health Connect cardio each day (they often describe the same run).
        val activityByDay = activity.associateBy { it.day }
        (activityByDay.keys + loggedCardio.keys).forEach { day ->
            val a = activityByDay[day]
            val minutes = max(a?.cardioMinutes ?: 0, loggedCardio[day] ?: 0)
            add(Stat.STA, stamina(minutes, a?.steps ?: 0, a?.avgHeartRate), day)
        }

        // Recovery XP from Health Connect: good nights and HRV at or above your normal feed SENSE; a falling resting
        // heart rate feeds STA. Only ever adds, so a bad night costs nothing.
        Recovery.xp(activity).forEach { (day, gains) -> gains.forEach { (stat, xp) -> add(stat, xp, day) } }

        // SENSE for consistency: a week with 3+ training days.
        val trainingDays = (sets.filter { it.type != SetType.WARMUP }.map { it.day } + loggedCardio.keys + activity.filter { it.cardioMinutes >= 20 }.map { it.day }).toSet()
        val weeks = trainingDays.groupBy { it.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
        val active = weeks.filter { it.value.size >= ACTIVE_WEEK_DAYS }
        active.keys.forEach { add(Stat.SENSE, ACTIVE_WEEK_SENSE, it) }

        // Base stats from health data: a small top-up, added as XP (not as daily gains, so Form ignores it). The build
        // comes from training alone, so health data never decides your training style.
        val training = statXp.mapValues { value(it.value) }
        val base = HealthBase.compute(activity, today, profile)
        base.forEach { (stat, b) -> statXp[stat] = statXp.getValue(stat) + HealthBase.xp(b.level) }

        val stats = statXp.mapValues { value(it.value) }
        val total = statXp.values.sum()
        return HunterState(
            stats = stats,
            groups = groupXp.mapValues { value(it.value) },
            // Your first logged set awakens you at level 1; after that the usual curve over total XP / 5.
            level = if (total > 0) max(1, level(total / 5)) else 0,
            build = buildName(training.mapValues { it.value.level }),
            form = form(daily, today),
            activeWeeks = active.size,
            recovery = Recovery.status(
                activity, today, sets,
                context.copy(prDays = context.prDays + prDays, staLevel = stats[Stat.STA]?.level ?: 0),
            ),
            base = base,
            training = training,
            health = HealthBase.current(activity, today, profile),
        )
    }

    /**
     * Training days that earn the comeback bonus: the first [COMEBACK_DAYS] training days after a gap of
     * [COMEBACK_GAP_DAYS] or more. Coming back is rewarded, never the time away punished.
     */
    /**
     * Personal records per day, counted the same way as the PR bonus: a weighted set that beats the exercise's best
     * earlier set (logged set by set, never "did it as planned").
     */
    fun prsByDay(sets: List<SetRecord>): Map<LocalDate, Int> {
        val best = mutableMapOf<String, Double>()
        val out = mutableMapOf<LocalDate, Int>()
        for (s in sets.sortedBy { it.day }) {
            if (s.type == SetType.WARMUP || s.feeds == StatFeed.STAMINA || s.source == WorkoutSource.PLANNED) continue
            val reps = s.reps
            val load = s.weightKg?.takeIf { it > 0 }
            val size = when {
                load != null && reps != null && reps > 0 -> e1rm(load, reps)
                reps != null && reps > 0 -> reps.toDouble()
                s.seconds != null && s.seconds > 0 -> s.seconds.toDouble()
                s.meters != null && s.meters > 0 -> s.meters.toDouble()
                else -> continue
            }
            val prev = best[s.exerciseId]
            if (prev != null && load != null && prBonus(size, prev) > 0) out.merge(s.day, 1, Int::plus)
            best[s.exerciseId] = max(prev ?: 0.0, size)
        }
        return out
    }

    fun comebackDays(sets: List<SetRecord>): Set<LocalDate> {
        val days = sets.filter { it.type != SetType.WARMUP }.map { it.day }.distinct().sorted()
        val out = mutableSetOf<LocalDate>()
        days.forEachIndexed { i, d ->
            if (i > 0 && java.time.temporal.ChronoUnit.DAYS.between(days[i - 1], d) >= COMEBACK_GAP_DAYS) {
                days.drop(i).take(COMEBACK_DAYS).forEach { out += it }
            }
        }
        return out
    }

    /** Recent 28 days of XP per stat against the best 28-day window so far, as 0..1. */
    fun form(daily: Map<LocalDate, Map<Stat, Double>>, today: LocalDate): Map<Stat, Double> {
        if (daily.isEmpty()) return Stat.entries.associateWith { 0.0 }
        val start = daily.keys.min()
        fun window(end: LocalDate, stat: Stat) = daily.filterKeys { it > end.minusDays(28) && it <= end }.values.sumOf { it[stat] ?: 0.0 }
        return Stat.entries.associateWith { stat ->
            val now = window(today, stat)
            var best = now
            var end = start.plusDays(27)
            while (end < today) { best = max(best, window(end, stat)); end = end.plusDays(7) }
            if (best <= 0) 0.0 else (now / best).coerceIn(0.0, 1.0)
        }
    }

    /**
     * The build your training produces. Original names (no borrowed fiction): the two leading stats decide it,
     * and an even spread is an all-rounder.
     */
    fun buildName(levels: Map<Stat, Int>): String {
        val total = levels.values.sum()
        if (total == 0) return "Unawakened"
        val ranked = levels.entries.sortedByDescending { it.value }
        val top = ranked[0]
        val share = top.value.toDouble() / total
        if (share < 0.27) return "Vanguard" // all-rounder
        val pair = setOf(top.key, ranked[1].key)
        return when {
            share >= 0.45 -> when (top.key) {
                Stat.STR -> "Ironbreaker"
                Stat.VIT -> "Bulwark"
                Stat.AGI -> "Striker"
                Stat.STA -> "Pathfinder"
                Stat.SENSE -> "Seer"
            }
            pair == setOf(Stat.STR, Stat.VIT) -> "Juggernaut"
            pair == setOf(Stat.STA, Stat.AGI) -> "Windrunner"
            pair == setOf(Stat.STR, Stat.AGI) -> "Berserker"
            pair == setOf(Stat.VIT, Stat.STA) -> "Warden"
            Stat.SENSE in pair -> "Mystic"
            else -> "Duelist"
        }
    }
}
