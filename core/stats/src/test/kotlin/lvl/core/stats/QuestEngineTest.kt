package lvl.core.stats

import com.google.common.truth.Truth.assertThat
import java.time.LocalDate
import lvl.core.model.BodyGroup
import lvl.core.model.Muscle
import lvl.core.model.SetType
import lvl.core.model.StatFeed
import lvl.core.model.WorkoutSource
import org.junit.Test

class QuestEngineTest {
    private val monday = LocalDate.of(2026, 12, 14)
    private fun set(
        day: LocalDate, ex: String = "bench", kg: Double? = 100.0, reps: Int? = 5,
        primary: List<Muscle> = listOf(Muscle.CHEST), feeds: StatFeed = StatFeed.STRENGTH,
        type: SetType = SetType.WORKING, source: WorkoutSource = WorkoutSource.LIVE, seconds: Int? = null,
    ) = SetRecord(day, ex, feeds, primary, emptyList(), type, source, kg, reps, seconds)

    private val plan = DayPlan(true, listOf("bench", "squat"), mapOf("bench" to "Bench Press"))

    @Test fun trainingDayAsksForOneMoreRepOnLastTimesTopSet() {
        val history = listOf(
            set(monday.minusDays(7), kg = 100.0, reps = 5),
            set(monday.minusDays(7), kg = 100.0, reps = 6),
            set(monday.minusDays(7), kg = 90.0, reps = 10),
            set(monday.minusDays(7), kg = 120.0, reps = 1, type = SetType.WARMUP),
        )
        val q = QuestEngine.daily(monday, plan, history, emptyList())
        assertThat(q.kind).isEqualTo(QuestKind.BEAT_TOP_SET)
        assertThat(q.weightKg).isEqualTo(100.0)
        assertThat(q.target).isEqualTo(7)
        assertThat(q.title).contains("Bench Press")
        assertThat(q.id).isEqualTo("d:2026-12-14:beat:bench")
    }

    @Test fun beatingTheTopSetNeedsTheWeightAndTheReps() {
        val history = listOf(set(monday.minusDays(7), kg = 100.0, reps = 5))
        val q = QuestEngine.daily(monday, plan, history, emptyList())
        val lighter = QuestEngine.progress(q, monday, history + set(monday, kg = 95.0, reps = 8), emptyList())
        assertThat(lighter.done).isFalse()
        val done = QuestEngine.progress(q, monday, history + set(monday, kg = 100.0, reps = 6), emptyList())
        assertThat(done.done).isTrue()
    }

    @Test fun didItAsPlannedEarnsFullQuestCredit() {
        val history = listOf(set(monday.minusDays(7)))
        val q = QuestEngine.daily(monday, plan, history, emptyList())
        val p = QuestEngine.progress(q, monday, history + set(monday, source = WorkoutSource.PLANNED), emptyList())
        assertThat(p.done).isTrue()
    }

    @Test fun noHistoryForThePlanMeansShowUp() {
        val q = QuestEngine.daily(monday, plan, emptyList(), emptyList())
        assertThat(q.kind).isEqualTo(QuestKind.SHOW_UP)
        assertThat(QuestEngine.progress(q, monday, listOf(set(monday, ex = "row")), emptyList()).done).isTrue()
    }

    @Test fun restDayIsStepsOrMobilityAndMobilityWithoutHealthConnect() {
        val rest = plan.copy(trainingDay = false)
        val noHc = QuestEngine.daily(monday, rest, emptyList(), emptyList())
        assertThat(noHc.kind).isEqualTo(QuestKind.MOBILITY)
        val hc = listOf(ActivityDay(monday.minusDays(1), 5_000, 0))
        val kinds = (0L..1L).map { QuestEngine.daily(monday.plusDays(it), rest, emptyList(), hc).kind }.toSet()
        assertThat(kinds).containsExactly(QuestKind.STEPS, QuestKind.MOBILITY)
    }

    @Test fun trainingOnARestDayStillGivesATrainingQuest() {
        val q = QuestEngine.daily(monday, plan.copy(trainingDay = false), listOf(set(monday, ex = "row")), emptyList())
        assertThat(q.kind).isEqualTo(QuestKind.SHOW_UP)
    }

    @Test fun mobilityMinutesCountTimeOrTwoMinutesPerSet() {
        val q = QuestEngine.daily(monday, plan.copy(trainingDay = false), emptyList(), emptyList())
        val sets = listOf(
            set(monday, ex = "stretch", kg = null, reps = null, seconds = 300, feeds = StatFeed.SENSE),
            set(monday, ex = "plank", kg = null, reps = 10, feeds = StatFeed.SENSE),
        )
        assertThat(QuestEngine.progress(q, monday, sets, emptyList()).current).isEqualTo(7)
    }

    /** Six weeks of chest four times a week and back once: back should be the gap. */
    private fun chestHeavy(): List<SetRecord> = (1L..30L).flatMap { ago ->
        val d = monday.minusDays(ago)
        when ((ago % 7).toInt()) {
            1, 2, 4, 5 -> List(4) { set(d) }
            3 -> listOf(set(d, ex = "row", primary = listOf(Muscle.UPPER_BACK)))
            else -> emptyList()
        }
    }

    @Test fun weeklyOffersLeadWithTheGapFromYourOwnTraining() {
        val offers = QuestEngine.weeklyOffers(monday, 0, chestHeavy(), emptyList(), 3)
        assertThat(offers).hasSize(4)
        assertThat(offers.first().kind).isEqualTo(QuestKind.TRAIN_GROUP)
        assertThat(offers.first().detail).contains("behind your chest")
        assertThat(offers.map { it.id }.toSet()).hasSize(4)
        assertThat(offers.none { it.kind == QuestKind.STEP_DAYS }).isTrue() // no Health Connect data
    }

    @Test fun offersAreStableAndARerollChangesThem() {
        val a = QuestEngine.weeklyOffers(monday, 0, chestHeavy(), emptyList(), 3)
        assertThat(QuestEngine.weeklyOffers(monday, 0, chestHeavy(), emptyList(), 3)).isEqualTo(a)
        val rerolls = (1..5).map { QuestEngine.weeklyOffers(monday, it, chestHeavy(), emptyList(), 3) }
        assertThat(rerolls.any { it != a }).isTrue()
    }

    @Test fun noGapsForANewHunterOrABalancedOne() {
        assertThat(QuestEngine.behindGroups(monday, listOf(set(monday.minusDays(1))))).isEmpty()
        val balanced = (1L..20L).flatMap { ago ->
            BodyGroup.entries.map { g -> set(monday.minusDays(ago), ex = g.name, primary = listOf(lvl.core.model.Muscle.entries.first { it.group == g })) }
        }
        assertThat(QuestEngine.behindGroups(monday, balanced)).isEmpty()
    }

    @Test fun weeklyProgressCountsOnlyThisWeek() {
        val q = Quest("w:$monday:group:BACK", QuestKind.TRAIN_GROUP, "", "", 2, 2, group = BodyGroup.BACK)
        val sets = listOf(
            set(monday.minusDays(1), ex = "row", primary = listOf(Muscle.UPPER_BACK)), // last week
            set(monday, ex = "row", primary = listOf(Muscle.UPPER_BACK)),
            set(monday, ex = "row", primary = listOf(Muscle.UPPER_BACK)),
            set(monday.plusDays(3), ex = "row", primary = listOf(Muscle.UPPER_BACK)),
        )
        val p = QuestEngine.progress(q, monday.plusDays(4), sets, emptyList())
        assertThat(p.current).isEqualTo(2)
        assertThat(p.done).isTrue()
    }

    @Test fun aNewHunterWithoutHealthConnectStillGetsFourOffers() {
        val offers = QuestEngine.weeklyOffers(monday, 0, emptyList(), emptyList(), 3)
        assertThat(offers).hasSize(QuestEngine.WEEKLY_OFFERS)
        assertThat(offers.map { it.id }.toSet()).hasSize(QuestEngine.WEEKLY_OFFERS)
        (1..5).forEach { assertThat(QuestEngine.weeklyOffers(monday, it, emptyList(), emptyList(), 3)).hasSize(QuestEngine.WEEKLY_OFFERS) }
    }

    @Test fun allGroupsCountsDistinctGroupsThisWeekButNotCardioOrWarmUps() {
        val q = Quest("w:$monday:allgroups", QuestKind.ALL_GROUPS, "", "", BodyGroup.entries.size, 2)
        val sets = listOf(
            set(monday, primary = listOf(Muscle.CHEST)),
            set(monday, primary = listOf(Muscle.CHEST)),
            set(monday.plusDays(2), ex = "row", primary = listOf(Muscle.UPPER_BACK, Muscle.BICEPS)),
            set(monday.plusDays(2), ex = "squat", primary = listOf(Muscle.entries.first { it.group == BodyGroup.LEGS }), type = SetType.WARMUP),
            set(monday.plusDays(3), ex = "run", kg = null, reps = null, seconds = 600, feeds = StatFeed.STAMINA, primary = listOf(Muscle.entries.first { it.group == BodyGroup.LEGS })),
            set(monday.minusDays(1), ex = "press", primary = listOf(Muscle.DELTOIDS)), // last week
        )
        assertThat(QuestEngine.progress(q, monday.plusDays(4), sets, emptyList()).current).isEqualTo(3)
    }

    @Test fun cardioTakesTheLargerOfLoggedAndSyncedEachDay() {
        val q = Quest("w:$monday:cardio", QuestKind.CARDIO_MINUTES, "", "", 60, 2)
        val sets = listOf(set(monday, ex = "run", kg = null, reps = null, seconds = 30 * 60, feeds = StatFeed.STAMINA))
        val acts = listOf(ActivityDay(monday, 0, 25), ActivityDay(monday.plusDays(1), 0, 20))
        assertThat(QuestEngine.progress(q, monday, sets, acts).current).isEqualTo(50)
    }

    @Test fun daysAwayAndComebackBonus() {
        val sets = listOf(set(monday.minusDays(20)), set(monday), set(monday.plusDays(2)), set(monday.plusDays(4)))
        assertThat(QuestEngine.daysAway(monday, sets)).isEqualTo(20)
        assertThat(QuestEngine.daysAway(monday.minusDays(30), sets)).isNull()
        assertThat(StatEngine.comebackDays(sets)).containsExactly(monday, monday.plusDays(2))
        val bonus = StatEngine.compute(sets, emptyList(), monday.plusDays(4)).stats.getValue(Stat.STR).xp
        val noGap = sets.map { if (it.day == monday.minusDays(20)) it.copy(day = monday.minusDays(2)) else it }
        assertThat(bonus).isGreaterThan(StatEngine.compute(noGap, emptyList(), monday.plusDays(4)).stats.getValue(Stat.STR).xp)
    }
}
