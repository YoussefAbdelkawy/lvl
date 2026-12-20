package lvl.core.stats

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class Sex { MALE, FEMALE }

/** What the user chose to tell us about themselves. Both optional; formulas fall back and say so. */
data class Profile(val age: Int? = null, val sex: Sex? = null) {
    companion object {
        /** Used for heart-rate formulas when no age is set. */
        const val ASSUMED_AGE = 30
    }
}

/**
 * One health reading inside a base, for the dashboard and breakdown: [value] [unit] (e.g. "47" "ml/kg/min"), a
 * [context] line ("Better than 64% of men your age"), a 0..1 [score], its [weight] in the stat, and its [source].
 */
data class BaseInput(
    val name: String,
    val value: String,
    val unit: String,
    val context: String,
    val score: Double,
    val weight: Double,
    val source: String,
) {
    val reading: String get() = "$value $unit".trim()
}

/** A stat's health base: [level] (0..[HealthBase.MAX_LEVEL]) and the readings that built it. [notes] say what was assumed. */
data class BaseStat(val level: Double, val inputs: List<BaseInput>, val notes: List<String> = emptyList()) {
    val reasons: List<String> get() = inputs.map { "${it.name} ${it.reading}" }
    /** Levels each input adds: its share of the weights times its score times the cap. */
    fun levelsFrom(input: BaseInput): Double = HealthBase.MAX_LEVEL * input.score * input.weight / inputs.sumOf { it.weight }
}

/**
 * Health base stats: a small supplement from where your body already is. Training is the main source of every stat
 * and decides the build; health data makes the numbers fit you better, so a base is at most [MAX_LEVEL] levels.
 * Each reading is scored 0..1, as a percentile against people of your age and sex where large reference data exists,
 * otherwise against current dose-response research. Sources and limits: docs/decisions/0015-health-base-stats.md.
 *
 * - STA: VO2 max estimated from resting heart rate (Uth 2004; max HR from Tanaka 2001) as a percentile of FRIEND 2022
 *   (Kaminsky et al., Mayo Clin Proc, lab-measured treadmill tests); daily steps (Ding et al. 2025, Lancet Public
 *   Health, 57 studies); weekly zone minutes (WHO 2020 guidelines).
 * - AGI: weekly vigorous minutes (WHO 2020: 75–150), vigorous = 60%+ of heart-rate reserve (ACSM).
 * - VIT: HRV (RMSSD) as a percentile for your age and sex (Tegegne et al. 2020, 84,772 adults, Lifelines).
 * - SENSE: sleep regularity (Windred et al. 2024, Sleep) and sleep duration (GeroScience 2025 meta-analysis of 79
 *   cohorts: lowest mortality at 7–8 h).
 * - STR: none. No health reading measures strength.
 */
object HealthBase {
    const val WINDOW_DAYS = 30L
    const val MIN_DAYS = 7
    const val MAX_LEVEL = 4.0

    private fun lerp(x: Double, x0: Double, x1: Double, y0: Double = 0.0, y1: Double = 1.0): Double {
        val t = ((x - x0) / (x1 - x0)).coerceIn(0.0, 1.0)
        return y0 + t * (y1 - y0)
    }

    /** Piecewise linear through (x, y) points sorted by x, flat outside. */
    private fun curve(x: Double, vararg points: Pair<Double, Double>): Double {
        if (x <= points.first().first) return points.first().second
        for (i in 1 until points.size) if (x <= points[i].first) return lerp(x, points[i - 1].first, points[i].first, points[i - 1].second, points[i].second)
        return points.last().second
    }

    private fun median(values: List<Double>): Double {
        val s = values.sorted()
        return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2
    }

    /** Standard normal CDF (Abramowitz and Stegun 7.1.26, error under 1.5e-7). */
    private fun phi(z: Double): Double {
        val t = 1 / (1 + 0.3275911 * abs(z) / sqrt(2.0))
        val y = 1 - (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * exp(-z * z / 2)
        return if (z >= 0) 0.5 * (1 + y) else 0.5 * (1 - y)
    }

    private fun ordinalPct(score: Double) = (score * 100).roundToInt().coerceIn(1, 99)

    private fun who(sex: Sex?, age: Int) = when (sex) {
        Sex.MALE -> "men"
        Sex.FEMALE -> "women"
        null -> "adults"
    } + " in their ${age / 10 * 10}s"

    // ---- VO2 max -------------------------------------------------------------------------------------------------

    /** Tanaka, Monahan and Seals 2001 (meta-analysis of 351 studies). */
    fun hrMax(age: Int) = 208 - 0.7 * age

    /** Uth et al. 2004: VO2 max ≈ 15.3 × HRmax / HRrest. About ±8% with an age-predicted HRmax. */
    fun vo2Max(restingHr: Double, age: Int) = 15.3 * hrMax(age) / restingHr

    /** FRIEND 2022 treadmill VO2 max (ml/kg/min): 10th, 50th, 90th percentile per decade from 20–29 to 80–89. */
    private val FRIEND_MEN = listOf(
        listOf(28.6, 46.5, 58.6), listOf(24.9, 39.7, 55.5), listOf(22.1, 35.3, 50.8), listOf(18.6, 29.2, 43.4),
        listOf(15.8, 24.6, 37.1), listOf(13.6, 20.6, 29.4), listOf(12.9, 17.6, 22.8),
    )
    private val FRIEND_WOMEN = listOf(
        listOf(22.5, 36.6, 49.0), listOf(18.6, 28.3, 42.1), listOf(17.2, 25.7, 37.8), listOf(16.5, 22.9, 32.4),
        listOf(13.4, 19.6, 27.3), listOf(12.3, 17.2, 22.8), listOf(11.4, 15.4, 20.8),
    )

    private fun friend(age: Int, sex: Sex?): List<Double> {
        val i = ((age - 20) / 10).coerceIn(0, 6)
        return when (sex) {
            Sex.MALE -> FRIEND_MEN[i]
            Sex.FEMALE -> FRIEND_WOMEN[i]
            null -> FRIEND_MEN[i].zip(FRIEND_WOMEN[i]) { m, w -> (m + w) / 2 }
        }
    }

    /** VO2 max as a 0..1 percentile of FRIEND 2022 for the age and sex, through the 10th, 50th and 90th points. */
    fun vo2Score(vo2: Double, age: Int, sex: Sex?): Double {
        val (p10, p50, p90) = friend(age, sex)
        return curve(vo2, p10 - (p50 - p10) * 0.25 to 0.0, p10 to 0.1, p50 to 0.5, p90 to 0.9, p90 + (p90 - p50) * 0.25 to 1.0)
    }

    // ---- Steps, minutes --------------------------------------------------------------------------------------------

    /**
     * Ding et al. 2025: against 2,000 steps, 7,000 a day had 47% lower mortality, nearly the same as 10,000; most
     * gains level off after 7,000. Scored 2,000 → 0, 7,000 → 0.85, 10,000 → 1.
     */
    fun stepsScore(steps: Double) = curve(steps, 2000.0 to 0.0, 7000.0 to 0.85, 10000.0 to 1.0)

    /** WHO 2020: 150–300 moderate minutes a week (a vigorous minute counts as two). 150 → 0.8, 300 → 1. */
    fun zoneScore(weeklyZoneMinutes: Double) = curve(weeklyZoneMinutes, 0.0 to 0.0, 150.0 to 0.8, 300.0 to 1.0)

    /** WHO 2020: 75–150 vigorous minutes a week. 75 → 0.8, 150 → 1. */
    fun vigorousScore(weeklyVigorous: Double) = curve(weeklyVigorous, 0.0 to 0.0, 75.0 to 0.8, 150.0 to 1.0)

    // ---- HRV ----------------------------------------------------------------------------------------------------

    /** Tegegne et al. 2020 (Eur J Prev Cardiol, Lifelines, 84,772 adults): median RMSSD (ms) by 5-year age band. */
    private val HRV_WOMEN = listOf(52, 48, 42, 38, 34, 29, 27, 23, 21, 18, 18, 16)
    private val HRV_MEN = listOf(48, 42, 37, 33, 29, 26, 24, 21, 19, 18, 16, 15)

    fun hrvMedian(age: Int, sex: Sex?): Double {
        val i = ((age - 20) / 5).coerceIn(0, 11)
        return when (sex) {
            Sex.MALE -> HRV_MEN[i].toDouble()
            Sex.FEMALE -> HRV_WOMEN[i].toDouble()
            null -> (HRV_MEN[i] + HRV_WOMEN[i]) / 2.0
        }
    }

    /** RMSSD is close to log-normal with a spread of about 0.5 in ln units, so this is an estimated percentile. */
    fun hrvScore(ms: Double, age: Int, sex: Sex?) = phi((ln(ms) - ln(hrvMedian(age, sex))) / 0.5)

    // ---- Sleep --------------------------------------------------------------------------------------------------

    /**
     * GeroScience 2025 (79 cohorts): against 7–8 h, under 7 h had 14% higher mortality and 9 h or more had 34% higher.
     * Scored 5 h → 0, 7–8 h → 1, 9 h → 0.6, 10 h → 0.3.
     */
    fun sleepScore(minutes: Double) = curve(minutes, 300.0 to 0.0, 420.0 to 1.0, 480.0 to 1.0, 540.0 to 0.6, 600.0 to 0.3)

    /**
     * Windred et al. 2024: sleep regularity predicted mortality better than duration (top fifth: 20–48% lower risk).
     * Scored from night-to-night variation in sleep length (±30 min → 1, ±2 h → 0), a proxy for the Sleep Regularity
     * Index, which needs minute-by-minute data.
     */
    fun regularityScore(sdMinutes: Double) = lerp(sdMinutes, 120.0, 30.0)

    // ---- Assembly -----------------------------------------------------------------------------------------------

    private fun blend(inputs: List<BaseInput>, notes: List<String>): BaseStat? {
        if (inputs.isEmpty()) return null
        val level = MAX_LEVEL * inputs.sumOf { it.score * it.weight } / inputs.sumOf { it.weight }
        return BaseStat(level, inputs, notes)
    }

    /** Base stats from the [WINDOW_DAYS] days up to and including [end]. Stats without enough data are left out. */
    fun window(activity: List<ActivityDay>, end: LocalDate, profile: Profile = Profile()): Map<Stat, BaseStat> {
        val days = activity.filter { it.day <= end && it.day > end.minusDays(WINDOW_DAYS) }
        val age = profile.age ?: Profile.ASSUMED_AGE
        val ageNote = if (profile.age == null) listOf("Age not set, so ${Profile.ASSUMED_AGE} is assumed. Add it in Settings for a closer estimate.") else emptyList()
        val sexNote = if (profile.sex == null) listOf("Sex not set, so the comparison averages men and women.") else emptyList()
        val group = who(profile.sex, age)
        val out = mutableMapOf<Stat, BaseStat>()

        val restingValues = days.mapNotNull { it.restingHr?.takeIf { v -> v > 0 }?.toDouble() }
        val resting = if (restingValues.size >= MIN_DAYS) median(restingValues) else null

        // Zone minutes: cardio minutes, doubled on days where the average heart rate was vigorous (60%+ of HR reserve).
        val cardioDays = days.filter { it.cardioMinutes > 0 }
        fun vigorous(d: ActivityDay) = resting != null && d.avgHeartRate != null && d.avgHeartRate >= resting + 0.6 * (hrMax(age) - resting)
        val weeks = maxOf(days.size, 7) / 7.0
        val enoughDays = days.size >= MIN_DAYS
        val weeklyZone = cardioDays.sumOf { if (vigorous(it)) 2 * it.cardioMinutes else it.cardioMinutes } / weeks
        val weeklyVigorous = cardioDays.filter(::vigorous).sumOf { it.cardioMinutes } / weeks

        // STA
        val sta = mutableListOf<BaseInput>()
        if (resting != null) {
            val vo2 = vo2Max(resting, age)
            val score = vo2Score(vo2, age, profile.sex)
            sta += BaseInput(
                "VO2 max (estimated)", "%.0f".format(vo2), "ml/kg/min",
                "From resting HR ${resting.roundToInt()} bpm. Fitter than about ${ordinalPct(score)}% of $group",
                score, 0.6, "Uth 2004 formula, Tanaka 2001 max HR, FRIEND 2022 reference (Mayo Clin Proc)",
            )
        }
        val steps = days.filter { it.steps > 0 }.map { it.steps.toDouble() }
        if (steps.size >= MIN_DAYS) {
            val avg = steps.average()
            sta += BaseInput(
                "Daily steps", "%,d".format(avg.toLong()), "a day",
                if (avg >= 7000) "Past 7,000, where most of the benefit is" else "%,d to go to 7,000".format((7000 - avg).toLong()),
                stepsScore(avg), 0.2, "Ding 2025, Lancet Public Health (57 studies)",
            )
        }
        if (enoughDays && cardioDays.isNotEmpty()) {
            sta += BaseInput(
                "Zone minutes", "${weeklyZone.roundToInt()}", "a week",
                if (weeklyZone >= 150) "Meets the WHO guideline of 150" else "WHO guideline: 150 a week",
                zoneScore(weeklyZone), 0.2, "WHO 2020 guidelines; vigorous minutes count double",
            )
        }
        blend(sta, if (resting != null) ageNote + sexNote else emptyList())?.let { out[Stat.STA] = it }

        // AGI
        if (enoughDays && weeklyVigorous > 0) {
            blend(
                listOf(
                    BaseInput(
                        "Vigorous minutes", "${weeklyVigorous.roundToInt()}", "a week",
                        if (weeklyVigorous >= 75) "Meets the WHO guideline of 75" else "WHO guideline: 75 a week",
                        vigorousScore(weeklyVigorous), 1.0, "WHO 2020; vigorous is 60%+ of heart-rate reserve (ACSM)",
                    ),
                ),
                ageNote,
            )?.let { out[Stat.AGI] = it }
        }

        // VIT
        val hrv = days.mapNotNull { it.hrvMs?.takeIf { v -> v > 0 } }
        if (hrv.size >= MIN_DAYS) {
            val m = median(hrv)
            val score = hrvScore(m, age, profile.sex)
            blend(
                listOf(
                    BaseInput(
                        "HRV (RMSSD)", "${m.roundToInt()}", "ms",
                        "Higher than about ${ordinalPct(score)}% of $group (median ${hrvMedian(age, profile.sex).roundToInt()} ms)",
                        score, 1.0, "Tegegne 2020, Eur J Prev Cardiol (84,772 adults)",
                    ),
                ),
                ageNote + sexNote + "Watches measure HRV during sleep, which tends to read higher than the daytime ECGs behind these norms.",
            )?.let { out[Stat.VIT] = it }
        }

        // SENSE
        val sleep = days.mapNotNull { it.sleepMinutes?.takeIf { v -> v > 0 }?.toDouble() }
        if (sleep.size >= MIN_DAYS) {
            val mean = sleep.average()
            val sd = sqrt(sleep.sumOf { (it - mean) * (it - mean) } / (sleep.size - 1))
            val h = mean.toInt() / 60
            val min = mean.toInt() % 60
            blend(
                listOf(
                    BaseInput(
                        "Sleep regularity", "±${sd.roundToInt()}", "min",
                        if (sd <= 45) "Steady from night to night" else "Nights vary a lot. Steadier sleep scores higher",
                        regularityScore(sd), 0.6, "Windred 2024, Sleep (regularity beats duration)",
                    ),
                    BaseInput(
                        "Sleep", "${h}h ${min}m", "a night",
                        when {
                            mean < 420 -> "Under 7 h. The healthiest range is 7–8 h"
                            mean <= 480 -> "In the healthiest range, 7–8 h"
                            else -> "Over 8 h. The healthiest range is 7–8 h"
                        },
                        sleepScore(mean), 0.4, "GeroScience 2025 meta-analysis (79 cohorts)",
                    ),
                ),
                emptyList(),
            )?.let { out[Stat.SENSE] = it }
        }
        return out.filterValues { it.level > 0 }
    }

    /** The best window for each stat (ending every 7 days from the first data, and today), so a base never drops. */
    fun compute(activity: List<ActivityDay>, today: LocalDate, profile: Profile = Profile()): Map<Stat, BaseStat> {
        if (activity.isEmpty()) return emptyMap()
        val first = activity.minOf { it.day }
        val ends = generateSequence(first.plusDays(MIN_DAYS - 1L)) { it.plusDays(7) }.takeWhile { it < today }.toList() + today
        val best = mutableMapOf<Stat, BaseStat>()
        ends.forEach { end ->
            window(activity, end, profile).forEach { (stat, b) -> if (b.level > (best[stat]?.level ?: 0.0)) best[stat] = b }
        }
        return best
    }

    /**
     * Today's readings for the dashboard: the latest window, not the best one, so the tiles show where you are now.
     */
    fun current(activity: List<ActivityDay>, today: LocalDate, profile: Profile = Profile()): List<BaseInput> =
        window(activity, today, profile).values.flatMap { it.inputs }

    /** Inverse of the level curve for fractional levels. */
    fun xp(level: Double): Double = if (level <= 0) 0.0 else 100 * (level / 5.0).pow(1 / 0.6)
}
