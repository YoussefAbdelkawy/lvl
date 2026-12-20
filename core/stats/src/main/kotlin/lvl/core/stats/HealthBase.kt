package lvl.core.stats

import java.time.LocalDate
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

/** One reading inside a base: e.g. "Resting heart rate", "58 bpm", scored 0..1, with its weight and where the formula comes from. */
data class BaseInput(val name: String, val reading: String, val score: Double, val weight: Double, val source: String)

/**
 * A stat's health base: [level] (0..[HealthBase.MAX_LEVEL], fractional) and the inputs that built it, for the
 * long-press breakdown. [notes] say what was assumed.
 */
data class BaseStat(val level: Double, val inputs: List<BaseInput>, val notes: List<String> = emptyList()) {
    val reasons: List<String> get() = inputs.map { "${it.name} ${it.reading}" }
    /** Levels each input adds: its share of the weights times its score times the cap. */
    fun levelsFrom(input: BaseInput): Double = HealthBase.MAX_LEVEL * input.score * input.weight / inputs.sumOf { it.weight }
}

/**
 * Health base stats: a small supplement from where your body already is. Training is the main source of every stat
 * and decides the build; health data makes the numbers fit you better, so a base is at most [MAX_LEVEL] levels.
 * Each stat is a weighted blend of 0..1 scores from published formulas (docs/decisions/0015-health-base-stats.md):
 *
 * - STA (aerobic fitness): estimated VO2 max from resting heart rate (Uth 2004: 15.3 × HRmax / HRrest, HRmax from
 *   Tanaka 2001: 208 − 0.7 × age), placed in the age and sex categories Fitbit uses; daily steps against where
 *   mortality benefit levels off (Paluch 2022); weekly zone minutes against the AHA's 150 a week.
 * - AGI (high intensity): weekly vigorous minutes (cardio days with average heart rate at 60%+ of heart-rate reserve,
 *   the ACSM vigorous band) against the AHA's 75 a week.
 * - VIT (recovery capacity): HRV (RMSSD) within the short-term normal range of healthy adults (Nunan 2010).
 * - SENSE (rhythm): sleep regularity, which predicts health better than duration (Windred 2024), and sleep duration
 *   against the 7 h minimum the AASM recommends.
 * - STR: none. No health reading measures strength.
 *
 * Each input needs [MIN_DAYS] days of readings in a [WINDOW_DAYS]-day window. The base is the best window in your
 * history, so it never goes down.
 */
object HealthBase {
    const val WINDOW_DAYS = 30L
    const val MIN_DAYS = 7
    const val MAX_LEVEL = 4.0

    private fun lerp(x: Double, x0: Double, x1: Double, y0: Double = 0.0, y1: Double = 1.0): Double {
        val t = ((x - x0) / (x1 - x0)).coerceIn(0.0, 1.0)
        return y0 + t * (y1 - y0)
    }

    private fun median(values: List<Double>): Double {
        val s = values.sorted()
        return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2
    }

    /** Tanaka, Monahan and Seals 2001. */
    fun hrMax(age: Int) = 208 - 0.7 * age

    /** Uth et al. 2004, Eur J Appl Physiol 91:111. About ±8% with an age-predicted HRmax. */
    fun vo2Max(restingHr: Double, age: Int) = 15.3 * hrMax(age) / restingHr

    /**
     * Upper bounds of Poor, Fair, Average, Good and Very good VO2 max (ml/kg/min) by age (below the first number) and
     * sex: the table Fitbit uses for its Cardio Fitness Score (support.google.com/fitbit/answer/14237924).
     */
    private val MEN = listOf(
        20 to listOf(39.6, 45.8, 52.4, 58.9, 65.1), 30 to listOf(36.8, 42.7, 48.6, 54.6, 60.4),
        40 to listOf(33.5, 38.9, 44.2, 49.6, 55.0), 50 to listOf(30.2, 35.0, 39.8, 44.6, 49.4),
        60 to listOf(26.7, 31.1, 35.4, 39.6, 44.0), 200 to listOf(23.4, 27.2, 31.0, 34.7, 38.7),
    )
    private val WOMEN = listOf(
        20 to listOf(33.5, 38.7, 43.9, 49.0, 54.2), 30 to listOf(31.2, 35.9, 40.8, 45.6, 50.2),
        40 to listOf(27.9, 32.1, 36.5, 40.7, 44.9), 50 to listOf(24.6, 28.2, 32.0, 35.8, 39.5),
        60 to listOf(21.0, 24.2, 27.4, 30.7, 33.9), 200 to listOf(17.6, 20.3, 23.0, 25.7, 28.4),
    )
    private val CATEGORIES = listOf("Poor", "Fair", "Average", "Good", "Very good", "Excellent")

    private fun cutoffs(age: Int, sex: Sex?): List<Double> {
        fun of(t: List<Pair<Int, List<Double>>>) = t.first { age < it.first }.second
        return when (sex) {
            Sex.MALE -> of(MEN)
            Sex.FEMALE -> of(WOMEN)
            null -> of(MEN).zip(of(WOMEN)) { m, w -> (m + w) / 2 }
        }
    }

    /** 0..1 through the categories: the top of Poor is 0.2, the start of Excellent is 1.0. */
    fun vo2Score(vo2: Double, age: Int, sex: Sex?): Double {
        val c = cutoffs(age, sex)
        if (vo2 < c[0]) return lerp(vo2, c[0] * 0.75, c[0], 0.0, 0.2)
        for (i in 1 until c.size) if (vo2 < c[i]) return lerp(vo2, c[i - 1], c[i], 0.2 * i, 0.2 * (i + 1))
        return 1.0
    }

    fun vo2Category(vo2: Double, age: Int, sex: Sex?): String = CATEGORIES[cutoffs(age, sex).count { vo2 >= it }]

    /** Paluch 2022 (Lancet Public Health): benefit levels off at 8–10k steps under 60, 6–8k at 60 and over. */
    fun stepsScore(steps: Double, age: Int?) = lerp(steps, 2000.0, if ((age ?: 0) >= 60) 7000.0 else 9000.0)

    /** AHA: 150 zone minutes a week (vigorous minutes count double, as in Fitbit's Active Zone Minutes). */
    fun zoneScore(weeklyZoneMinutes: Double) = lerp(weeklyZoneMinutes, 0.0, 150.0)

    /** AHA: 75 vigorous minutes a week. */
    fun vigorousScore(weeklyVigorous: Double) = lerp(weeklyVigorous, 0.0, 75.0)

    /** Nunan 2010: short-term RMSSD in healthy adults is about 19–75 ms. Log scale, as HRV is log-normal. */
    fun hrvScore(ms: Double) = if (ms <= 19) 0.0 else lerp(ln(ms), ln(19.0), ln(75.0))

    /** AASM/SRS: adults need 7 h or more. Under 5 h scores 0. */
    fun sleepScore(minutes: Double) = lerp(minutes, 300.0, 420.0)

    /**
     * Regularity from night-to-night variation in sleep length: ±30 min or less scores 1, ±2 h scores 0. A proxy for
     * the Sleep Regularity Index, which needs minute-by-minute sleep data.
     */
    fun regularityScore(sdMinutes: Double) = lerp(sdMinutes, 120.0, 30.0)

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
        val sexNote = if (profile.sex == null) listOf("Sex not set, so the fitness category averages the men's and women's tables.") else emptyList()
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
        val staInputs = mutableListOf<BaseInput>()
        if (resting != null) {
            val vo2 = vo2Max(resting, age)
            staInputs += BaseInput(
                "Estimated VO2 max",
                "%.0f ml/kg/min from resting HR %d bpm (%s)".format(vo2, resting.roundToInt(), vo2Category(vo2, age, profile.sex)),
                vo2Score(vo2, age, profile.sex), 0.6,
                "Uth 2004 (15.3 × max HR ÷ resting HR), Tanaka 2001 max HR, Fitbit's fitness categories",
            )
        }
        val steps = days.filter { it.steps > 0 }.map { it.steps.toDouble() }
        if (steps.size >= MIN_DAYS) {
            staInputs += BaseInput("Daily steps", "%,d on average".format(steps.average().toLong()), stepsScore(steps.average(), profile.age), 0.2, "Paluch 2022, Lancet Public Health")
        }
        if (enoughDays && cardioDays.isNotEmpty()) {
            staInputs += BaseInput("Zone minutes", "${weeklyZone.roundToInt()} a week", zoneScore(weeklyZone), 0.2, "AHA: 150 a week; vigorous minutes count double, like Fitbit's Active Zone Minutes")
        }
        blend(staInputs, if (resting != null) ageNote + sexNote else emptyList())?.let { out[Stat.STA] = it }

        // AGI
        if (enoughDays && weeklyVigorous > 0) {
            blend(
                listOf(BaseInput("Vigorous minutes", "${weeklyVigorous.roundToInt()} a week", vigorousScore(weeklyVigorous), 1.0, "AHA: 75 vigorous minutes a week; vigorous is 60%+ of heart-rate reserve (ACSM)")),
                ageNote,
            )?.let { out[Stat.AGI] = it }
        }

        // VIT
        val hrv = days.mapNotNull { it.hrvMs?.takeIf { v -> v > 0 } }
        if (hrv.size >= MIN_DAYS) {
            val m = median(hrv)
            blend(listOf(BaseInput("HRV (RMSSD)", "${m.roundToInt()} ms", hrvScore(m), 1.0, "Nunan 2010: normal range in healthy adults, 19–75 ms")), emptyList())
                ?.let { out[Stat.VIT] = it }
        }

        // SENSE
        val sleep = days.mapNotNull { it.sleepMinutes?.takeIf { v -> v > 0 }?.toDouble() }
        if (sleep.size >= MIN_DAYS) {
            val mean = sleep.average()
            val sd = sqrt(sleep.sumOf { (it - mean) * (it - mean) } / (sleep.size - 1))
            blend(
                listOf(
                    BaseInput("Sleep regularity", "nights vary by ±${sd.roundToInt()} min", regularityScore(sd), 0.6, "Windred 2024, Sleep: regularity predicts health better than duration"),
                    BaseInput("Sleep duration", "${mean.toInt() / 60} h ${mean.toInt() % 60} min a night", sleepScore(mean), 0.4, "AASM and SRS: 7 h or more for adults"),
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

    /** Inverse of the level curve for fractional levels. */
    fun xp(level: Double): Double = if (level <= 0) 0.0 else 100 * (level / 5.0).pow(1 / 0.6)
}
