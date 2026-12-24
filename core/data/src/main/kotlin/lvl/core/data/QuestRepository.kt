package lvl.core.data

import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import lvl.core.data.db.SessionDao
import lvl.core.model.WorkoutSource
import lvl.core.stats.ActivityDay
import lvl.core.stats.DayPlan
import lvl.core.stats.Quest
import lvl.core.stats.QuestEngine
import lvl.core.stats.QuestProgress
import lvl.core.stats.Recovery
import lvl.core.stats.SetRecord
import lvl.core.stats.StatEngine
import lvl.core.stats.Streak
import lvl.core.stats.StreakEngine

/** Everything the Today tab shows about quests and Essence, for one day. */
data class QuestBoard(
    val today: LocalDate,
    val daily: QuestProgress,
    val dailyClaimed: Boolean,
    val weekStart: LocalDate,
    /** Offers still to choose from; empty once two are picked or the week is skipped. */
    val offers: List<QuestProgress>,
    val picked: List<QuestProgress>,
    val claimed: Set<String>,
    val skipped: Boolean,
    val canReroll: Boolean,
    val essence: Int,
    /** Days since the last training day, null when there is none or the user trained today. */
    val daysAway: Long?,
    /** The weekly streak against the training-days goal. */
    val streak: Streak = Streak.NONE,
) {
    val comeback get() = (daysAway ?: 0) >= lvl.core.stats.StatEngine.COMEBACK_GAP_DAYS
    /** Finished quests whose reward has not been collected yet. */
    val claimable get() = (listOf(daily).filter { !dailyClaimed } + picked.filter { it.quest.id !in claimed }).filter { it.done }
}

/** Quest choices the user made, read back from the log. */
internal data class QuestChoices(
    val picks: Map<String, List<String>> = emptyMap(),
    val rerolls: Map<String, Int> = emptyMap(),
    val skipped: Set<String> = emptySet(),
    val claimed: Map<String, Int> = emptyMap(),
    /** Essence spent at the Forge. */
    val spent: Int = 0,
)

/**
 * Quests are recomputed from training by [QuestEngine]; only the user's picks, rerolls, skips and claims are facts,
 * and those live in the event log (so backup and restore carry them).
 */
@Singleton
class QuestRepository @Inject constructor(
    private val dao: SessionDao,
    private val hunter: HunterRepository,
    private val history: HistoryRepository,
    private val sessions: SessionRepository,
    private val exercises: ExerciseRepository,
    private val settings: SettingsRepository,
    private val log: EventLog,
    private val clock: Clock,
) {
    private fun today(): LocalDate = LocalDate.now(clock.withZone(ZoneId.systemDefault()))

    private fun observeChoices(): Flow<QuestChoices> = dao.observeEventsOfType(QUEST_EVENT_TYPES + FORGE_EVENT_TYPES).map { rows ->
        val picks = mutableMapOf<String, MutableList<String>>()
        val rerolls = mutableMapOf<String, Int>()
        val skipped = mutableSetOf<String>()
        val claimed = mutableMapOf<String, Int>()
        var spent = 0
        rows.forEach { row ->
            when (val e = runCatching { eventJson.decodeFromString(Event.serializer(), row.payload) }.getOrNull()) {
                is Event.QuestPicked -> picks.getOrPut(e.week) { mutableListOf() }.let { if (e.questId !in it) it += e.questId }
                is Event.QuestsRerolled -> rerolls.merge(e.week, 1, Int::plus)
                is Event.QuestsSkipped -> skipped += e.week
                is Event.QuestClaimed -> claimed.putIfAbsent(e.questId, e.essence)
                is Event.GearReattuned -> spent += e.essence
                is Event.GearRefined -> spent += e.essence
                is Event.GearRerolled -> spent += e.essence
                else -> Unit
            }
        }
        QuestChoices(picks, rerolls, skipped, claimed, spent)
    }

    fun observeBoard(): Flow<QuestBoard> = combine(
        hunter.observeRecords(),
        hunter.observeActivity(),
        observeChoices(),
        settings.settings,
        history.observeWorkouts(),
    ) { sets, activity, choices, s, workouts ->
        val today = today()
        board(today, sets, activity, choices, plan(today, sets, s), s.trainingDays.size, workouts.count { it.workout.source != WorkoutSource.IMPORT })
    }.flowOn(Dispatchers.Default)

    /** Today's plan: what was trained today if anything, else the next routine day. */
    private suspend fun plan(today: LocalDate, sets: List<SetRecord>, s: Settings): DayPlan {
        val names = exercises.all().associate { it.id to it.name }
        val doneToday = sets.filter { it.day == today }.map { it.exerciseId }.distinct()
        if (doneToday.isNotEmpty()) return DayPlan(true, doneToday, names)
        val next = sessions.nextDay(today)
        val pinnedToday = next?.day?.weekdays?.contains(today.dayOfWeek) == true
        return DayPlan(pinnedToday || today.dayOfWeek in s.trainingDays, next?.day?.exercises.orEmpty().map { it.exerciseId }, names)
    }

    companion object {
        /** Essence per finished workout (spec section 9: about 3 per session). Imports from other apps earn none. */
        const val WORKOUT_ESSENCE = 3
        /** A personal record gives 1 Essence, at most 2 a day. */
        const val PR_ESSENCE_DAILY_CAP = 2

        internal fun board(
            today: LocalDate,
            sets: List<SetRecord>,
            activity: List<ActivityDay>,
            choices: QuestChoices,
            plan: DayPlan,
            trainingDaysPerWeek: Int,
            workoutsForEssence: Int,
        ): QuestBoard {
            val week = QuestEngine.weekStart(today)
            val key = week.toString()
            val rerolls = choices.rerolls[key] ?: 0
            val offers = QuestEngine.weeklyOffers(week, rerolls, sets, activity, trainingDaysPerWeek)
            // A pick survives a later reroll: it is rebuilt from whichever offer set it came from.
            val allOffers = (0..rerolls).flatMap { QuestEngine.weeklyOffers(week, it, sets, activity, trainingDaysPerWeek) }.associateBy { it.id }
            val picked = choices.picks[key].orEmpty().mapNotNull { allOffers[it] }.take(QuestEngine.WEEKLY_PICKS)
            val skipped = key in choices.skipped
            fun prog(q: Quest) = QuestEngine.progress(q, today, sets, activity)
            val daily = prog(QuestEngine.daily(today, plan, sets, activity))
            val trainedToday = sets.any { it.day == today }
            return QuestBoard(
                today = today,
                daily = daily,
                dailyClaimed = daily.quest.id in choices.claimed,
                weekStart = week,
                offers = if (skipped || picked.size >= QuestEngine.WEEKLY_PICKS) emptyList()
                else offers.filter { o -> picked.none { it.id == o.id } }.map(::prog),
                picked = picked.map(::prog),
                claimed = choices.claimed.keys,
                skipped = skipped,
                canReroll = rerolls < 1 && picked.size < QuestEngine.WEEKLY_PICKS && !skipped,
                essence = (
                    workoutsForEssence * WORKOUT_ESSENCE + choices.claimed.values.sum() +
                        StatEngine.prsByDay(sets).values.sumOf { minOf(it, PR_ESSENCE_DAILY_CAP) } - choices.spent
                    ).coerceAtLeast(0),
                daysAway = if (trainedToday) null else QuestEngine.daysAway(today, sets),
                streak = StreakEngine.compute(sets, trainingDaysPerWeek, today, Recovery.weatherDays(activity)),
            )
        }
    }

    suspend fun pick(questId: String) {
        val b = observeBoard().first()
        if (b.picked.size >= QuestEngine.WEEKLY_PICKS || b.offers.none { it.quest.id == questId }) return
        log.record(Event.QuestPicked(b.weekStart.toString(), questId))
    }

    suspend fun reroll() {
        val b = observeBoard().first()
        if (b.canReroll) log.record(Event.QuestsRerolled(b.weekStart.toString()))
    }

    suspend fun skipWeek() = log.record(Event.QuestsSkipped(QuestEngine.weekStart(today()).toString()))

    /** Collects every finished, unclaimed quest. Returns what was claimed (the Results screen shows it). */
    suspend fun claimAll(): List<Quest> {
        val ready = observeBoard().first().claimable.map { it.quest }
        val at = clock.millis()
        ready.forEach { log.record(Event.QuestClaimed(it.id, it.essence, at)) }
        return ready
    }

    suspend fun claim(questId: String) {
        val q = observeBoard().first().claimable.firstOrNull { it.quest.id == questId }?.quest ?: return
        log.record(Event.QuestClaimed(q.id, q.essence, clock.millis()))
    }
}
