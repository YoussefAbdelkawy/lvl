package lvl.core.stats

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.random.Random
import lvl.core.model.BodyGroup
import lvl.core.model.SetType
import lvl.core.model.StatFeed
import lvl.core.model.WorkoutSource

/** What a quest measures. Every kind is checked against logged sets and Health Connect days only. */
enum class QuestKind {
    /** Beat last time's top set of one exercise by one rep at the same weight or more. */
    BEAT_TOP_SET,
    /** Log any workout today. */
    SHOW_UP,
    /** Steps today. */
    STEPS,
    /** Minutes of mobility or core work today. */
    MOBILITY,
    /** Days this week with a hard set for one body group. */
    TRAIN_GROUP,
    /** Training days this week. */
    TRAINING_DAYS,
    /** Cardio minutes this week (the larger of logged and Health Connect, per day). */
    CARDIO_MINUTES,
    /** Days this week with at least [Quest.amount] steps. */
    STEP_DAYS,
    /** Days this week with mobility or core work. */
    SENSE_DAYS,
    /** Body groups trained with a hard set this week. Always offered, so a new hunter still gets a full board. */
    ALL_GROUPS,
}

/**
 * One quest. [id] is stable for the same day or week and the same choices, so a claim recorded against it still
 * matches after the app restarts. [target] is what [QuestEngine.progress] counts towards.
 */
data class Quest(
    val id: String,
    val kind: QuestKind,
    val title: String,
    val detail: String,
    val target: Int,
    val essence: Int,
    val group: BodyGroup? = null,
    val exerciseId: String? = null,
    val weightKg: Double? = null,
    val reps: Int? = null,
    /** A per-day threshold, for [QuestKind.STEP_DAYS]. */
    val amount: Int? = null,
)

data class QuestProgress(val quest: Quest, val current: Int) {
    val done get() = current >= quest.target
    val fraction get() = if (quest.target <= 0) 1.0 else (current.toDouble() / quest.target).coerceIn(0.0, 1.0)
}

/** What the daily quest needs to know about today's plan. Exercise names are only for the wording. */
data class DayPlan(
    val trainingDay: Boolean,
    val exerciseIds: List<String>,
    val names: Map<String, String>,
)

/**
 * Quests come from your own training (spec section 10). Pure functions: the same history, day and choices always
 * give the same quests, so nothing about them is stored except what the user picked, skipped and claimed.
 */
object QuestEngine {
    const val DAILY_ESSENCE = 1
    const val WEEKLY_ESSENCE = 3
    const val WEEKLY_PICKS = 2
    const val WEEKLY_OFFERS = 4
    const val REST_DAY_STEPS = 6_000
    const val REST_DAY_MOBILITY_MINUTES = 10
    /** A group is "behind" below this share of your most-trained group over the last 30 days. */
    const val BEHIND_SHARE = 0.6
    /** Too little history says nothing about balance (the same rule as bati's muscle balance). */
    const val MIN_SESSIONS_FOR_GAPS = 4
    /** A logged set of mobility or core work without a time counts as this many minutes. */
    private const val MINUTES_PER_UNTIMED_SET = 2

    fun weekStart(day: LocalDate): LocalDate = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    // ---------- daily ----------

    /**
     * Today's quest. On a training day it asks for one more rep on the top set of the first planned exercise you have
     * history for; without history it asks you to show up. On a rest day it alternates steps and mobility (mobility
     * only, when Health Connect has never sent a day).
     */
    fun daily(today: LocalDate, plan: DayPlan, sets: List<SetRecord>, activity: List<ActivityDay>): Quest {
        val trainedToday = sets.any { it.day == today && it.type != SetType.WARMUP }
        if (plan.trainingDay || trainedToday) {
            for (ex in plan.exerciseIds) {
                val top = lastTopSet(ex, sets.filter { it.day < today }) ?: continue
                val name = plan.names[ex] ?: "your lift"
                val reps = top.reps!! + 1
                return Quest(
                    id = "d:$today:beat:$ex", kind = QuestKind.BEAT_TOP_SET,
                    title = "One more rep on $name",
                    detail = "Last time your top set was ${top.reps} reps. Hit $reps at the same weight or more.",
                    target = reps, essence = DAILY_ESSENCE, exerciseId = ex, weightKg = top.weightKg, reps = reps,
                )
            }
            return Quest("d:$today:show", QuestKind.SHOW_UP, "Show up", "Log today's workout, any length.", 1, DAILY_ESSENCE)
        }
        val hasActivity = activity.isNotEmpty()
        return if (hasActivity && today.dayOfYear % 2 == 0) {
            Quest("d:$today:steps", QuestKind.STEPS, "Rest-day walk", "Reach ${"%,d".format(REST_DAY_STEPS)} steps today.", REST_DAY_STEPS, DAILY_ESSENCE)
        } else {
            Quest("d:$today:mobility", QuestKind.MOBILITY, "Loosen up", "$REST_DAY_MOBILITY_MINUTES minutes of mobility or core work.", REST_DAY_MOBILITY_MINUTES, DAILY_ESSENCE)
        }
    }

    /** The heaviest set of the last session with this exercise (most reps breaks a tie). Live or imported sets only. */
    fun lastTopSet(exerciseId: String, sets: List<SetRecord>): SetRecord? {
        val mine = sets.filter {
            it.exerciseId == exerciseId && it.type != SetType.WARMUP && it.source != WorkoutSource.PLANNED &&
                (it.weightKg ?: 0.0) > 0 && (it.reps ?: 0) > 0
        }
        val lastDay = mine.maxOfOrNull { it.day } ?: return null
        return mine.filter { it.day == lastDay }.maxWith(compareBy<SetRecord> { it.weightKg }.thenBy { it.reps })
    }

    // ---------- weekly ----------

    /**
     * The four quests on offer this week. The first gap quest leads when there is one; [reroll] reshuffles the rest of
     * the pool, so a reroll always changes something. [trainingDaysPerWeek] is the user's own plan.
     */
    fun weeklyOffers(
        weekStart: LocalDate,
        reroll: Int,
        sets: List<SetRecord>,
        activity: List<ActivityDay>,
        trainingDaysPerWeek: Int,
    ): List<Quest> {
        val w = weekStart
        val gaps = behindGroups(w, sets)
        val pool = mutableListOf<Quest>()
        gaps.take(2).forEach { (low, top) ->
            pool += Quest(
                id = "w:$w:group:${low.name}", kind = QuestKind.TRAIN_GROUP,
                title = "Bring up your ${low.label.lowercase()}",
                detail = "Your ${low.label.lowercase()} is behind your ${top.label.lowercase()} this month. Train it on 2 days this week.",
                target = 2, essence = WEEKLY_ESSENCE, group = low,
            )
        }
        val days = trainingDaysPerWeek.coerceIn(1, 7)
        pool += Quest("w:$w:days:$days", QuestKind.TRAINING_DAYS, "Hold the line", "Train on $days days this week.", days, WEEKLY_ESSENCE)
        pool += Quest("w:$w:cardio", QuestKind.CARDIO_MINUTES, "Build the engine", "60 minutes of cardio this week.", 60, WEEKLY_ESSENCE)
        if (activity.isNotEmpty()) {
            pool += Quest("w:$w:stepdays", QuestKind.STEP_DAYS, "Road work", "8,000 steps on 4 days this week.", 4, WEEKLY_ESSENCE, amount = 8_000)
        }
        pool += Quest("w:$w:sense", QuestKind.SENSE_DAYS, "Sharpen your sense", "Mobility or core work on 2 days this week.", 2, WEEKLY_ESSENCE)
        pool += Quest(
            "w:$w:allgroups", QuestKind.ALL_GROUPS, "Leave nothing out",
            "Train every body group this week: chest, back, shoulders, arms, core and legs.", BodyGroup.entries.size, WEEKLY_ESSENCE,
        )

        val lead = pool.firstOrNull { it.kind == QuestKind.TRAIN_GROUP }
        val rng = Random(w.toEpochDay() * 31 + reroll)
        return if (reroll == 0 && lead != null) {
            listOf(lead) + (pool - lead).shuffled(rng).take(WEEKLY_OFFERS - 1)
        } else {
            pool.shuffled(rng).take(WEEKLY_OFFERS)
        }
    }

    /**
     * Body groups behind your most-trained group over the 30 days before [weekStart], most neglected first, each with
     * the group it trails. Empty until there are [MIN_SESSIONS_FOR_GAPS] training days in that window.
     */
    fun behindGroups(weekStart: LocalDate, sets: List<SetRecord>): List<Pair<BodyGroup, BodyGroup>> {
        val window = sets.filter { it.day < weekStart && it.day >= weekStart.minusDays(30) && it.type != SetType.WARMUP && it.feeds != StatFeed.STAMINA }
        if (window.map { it.day }.distinct().size < MIN_SESSIONS_FOR_GAPS) return emptyList()
        val perGroup = BodyGroup.entries.associateWith { g -> window.count { s -> s.primary.any { it.group == g } }.toDouble() }
        val top = perGroup.maxBy { it.value }
        if (top.value <= 0) return emptyList()
        return perGroup.filter { it.key != top.key && it.value < top.value * BEHIND_SHARE }
            .entries.sortedBy { it.value }.map { it.key to top.key }
    }

    // ---------- progress ----------

    /** How far a quest is, from the sets and activity of its own day or week ([day] is any day inside it). */
    fun progress(quest: Quest, day: LocalDate, sets: List<SetRecord>, activity: List<ActivityDay>): QuestProgress {
        val weekly = quest.id.startsWith("w:")
        val from = if (weekly) weekStart(day) else day
        val to = if (weekly) from.plusDays(6) else day
        val mine = sets.filter { it.day in from..to && it.type != SetType.WARMUP }
        val acts = activity.filter { it.day in from..to }
        val current = when (quest.kind) {
            QuestKind.BEAT_TOP_SET -> {
                val ofExercise = mine.filter { it.exerciseId == quest.exerciseId }
                // "Did it as planned" earns full quest credit: logging the planned day counts as doing it.
                if (ofExercise.any { it.source == WorkoutSource.PLANNED }) quest.target
                else ofExercise.filter { (it.weightKg ?: 0.0) >= (quest.weightKg ?: 0.0) - 1e-9 }.maxOfOrNull { it.reps ?: 0 } ?: 0
            }
            QuestKind.SHOW_UP -> if (mine.isNotEmpty()) 1 else 0
            QuestKind.STEPS -> acts.maxOfOrNull { it.steps }?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt() ?: 0
            QuestKind.MOBILITY -> senseMinutes(mine)
            QuestKind.TRAIN_GROUP -> mine.filter { s -> s.primary.any { it.group == quest.group } }.map { it.day }.distinct().size
            QuestKind.TRAINING_DAYS -> mine.map { it.day }.distinct().size
            QuestKind.CARDIO_MINUTES -> {
                val logged = mine.filter { it.feeds == StatFeed.STAMINA }.groupBy { it.day }.mapValues { (_, l) -> l.sumOf { (it.seconds ?: 0) / 60 } }
                val synced = acts.associate { it.day to it.cardioMinutes }
                (logged.keys + synced.keys).sumOf { maxOf(logged[it] ?: 0, synced[it] ?: 0) }
            }
            QuestKind.STEP_DAYS -> acts.count { it.steps >= (quest.amount ?: 0) }
            QuestKind.SENSE_DAYS -> mine.filter { it.feeds == StatFeed.SENSE }.map { it.day }.distinct().size
            QuestKind.ALL_GROUPS -> mine.filter { it.feeds != StatFeed.STAMINA }.flatMap { s -> s.primary.map { it.group } }.distinct().size
        }
        return QuestProgress(quest, current)
    }

    private fun senseMinutes(sets: List<SetRecord>): Int =
        sets.filter { it.feeds == StatFeed.SENSE }.sumOf { s -> s.seconds?.let { maxOf(1, it / 60) } ?: MINUTES_PER_UNTIMED_SET }

    // ---------- comeback ----------

    /** Days since the last training day before [today], or null when there is none. */
    fun daysAway(today: LocalDate, sets: List<SetRecord>): Long? =
        sets.filter { it.day < today && it.type != SetType.WARMUP }.maxOfOrNull { it.day }?.let { java.time.temporal.ChronoUnit.DAYS.between(it, today) }
}
