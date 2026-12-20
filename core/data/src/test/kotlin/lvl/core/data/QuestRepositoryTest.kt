package lvl.core.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import java.time.Clock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import lvl.core.data.db.LvlDatabase
import lvl.core.model.PlannedExercise
import lvl.core.model.PlannedSet
import lvl.core.model.Routine
import lvl.core.model.RoutineDay
import lvl.core.model.SetType
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QuestRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, LvlDatabase::class.java).allowMainThreadQueries().build()
    private val clock = Clock.systemDefaultZone()
    private val log = EventLog(db, db.sessions(), db.body(), db.activity(), clock)
    private val settings = SettingsRepository(context)
    private val exercises = ExerciseRepository(context, db.exercises(), settings)
    private val routines = RoutineRepository(db.routines())
    private val sessions = SessionRepository(db, db.sessions(), routines, exercises, clock, log)
    private val history = HistoryRepository(db.sessions())
    private val hunter = HunterRepository(db, history, exercises, db.activity(), log, clock, settings)
    private val quests = QuestRepository(db.sessions(), hunter, history, sessions, exercises, settings, log, clock)

    @Before fun setUp() = runTest {
        settings.clear()
        exercises.seedCatalogue()
        routines.save(Routine(name = "R", active = true, days = listOf(RoutineDay(name = "A", exercises = listOf(
            PlannedExercise("og:0043", List(3) { PlannedSet(reps = 5, weightKg = 100.0) }),
        )))))
    }

    @After fun close() = db.close()

    private suspend fun board() = quests.observeBoard().first()

    @Test fun aNewHunterGetsADailyQuestAndFourWeeklyOffers() = runTest {
        val b = board()
        assertThat(b.offers).hasSize(4)
        assertThat(b.picked).isEmpty()
        assertThat(b.essence).isEqualTo(0)
        assertThat(b.daysAway).isNull()
        assertThat(b.canReroll).isTrue()
    }

    @Test fun pickTwoAndTheOffersGoAway() = runTest {
        val offers = board().offers
        quests.pick(offers[0].quest.id)
        quests.pick(offers[0].quest.id) // a double tap picks once
        assertThat(board().picked.map { it.quest.id }).containsExactly(offers[0].quest.id)
        quests.pick(offers[1].quest.id)
        val b = board()
        assertThat(b.picked).hasSize(2)
        assertThat(b.offers).isEmpty()
        quests.pick(offers[2].quest.id) // a third pick is ignored
        assertThat(board().picked).hasSize(2)
    }

    @Test fun rerollOnceAndAPickSurvivesIt() = runTest {
        val first = board().offers.first().quest.id
        quests.pick(first)
        quests.reroll()
        quests.reroll() // only one reroll a week
        val b = board()
        assertThat(b.canReroll).isFalse()
        assertThat(b.picked.single().quest.id).isEqualTo(first)
        assertThat(db.sessions().events().count { it.type == "quests_rerolled" }).isEqualTo(1)
    }

    @Test fun notThisWeekHidesTheOffers() = runTest {
        quests.skipWeek()
        val b = board()
        assertThat(b.skipped).isTrue()
        assertThat(b.offers).isEmpty()
    }

    @Test fun aWorkoutCompletesShowUpAndEarnsEssenceOnce() = runTest {
        // No history yet for the planned lift, so the daily quest is "show up".
        val w = sessions.start(sessions.nextDay())
        sessions.active()!!.sets.forEach { sessions.logSet(it.id) }
        sessions.finish(w)
        val b = board()
        assertThat(b.daily.done).isTrue()
        assertThat(b.essence).isEqualTo(QuestRepository.WORKOUT_ESSENCE)
        val claimed = quests.claimAll()
        assertThat(claimed.map { it.id }).containsExactly(b.daily.quest.id)
        assertThat(quests.claimAll()).isEmpty()
        val after = board()
        assertThat(after.dailyClaimed).isTrue()
        assertThat(after.essence).isEqualTo(QuestRepository.WORKOUT_ESSENCE + b.daily.quest.essence)
    }

    @Test fun questChoicesSurviveARebuildFromTheLog() = runTest {
        val id = board().offers.first().quest.id
        quests.pick(id)
        log.rebuild()
        assertThat(board().picked.single().quest.id).isEqualTo(id)
    }

    @Test fun aLighterStartScalesWorkingWeightsAndRoundsThem() = runTest {
        sessions.start(sessions.nextDay(), loadFactor = 0.9, stepKg = 2.5)
        val sets = sessions.active()!!.sets.filter { it.type != SetType.WARMUP }
        assertThat(sets.map { it.weightKg }.toSet()).containsExactly(90.0)
    }
}
