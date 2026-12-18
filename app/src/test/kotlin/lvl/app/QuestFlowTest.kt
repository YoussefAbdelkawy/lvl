package lvl.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.google.common.truth.Truth.assertThat
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import lvl.core.data.ExerciseRepository
import lvl.core.data.NextDay
import lvl.core.data.QuestRepository
import lvl.core.data.RoutineRepository
import lvl.core.data.SessionRepository
import lvl.core.data.SettingsRepository
import lvl.core.data.StarterRoutines
import lvl.core.model.WeightUnit
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Today's quests: a daily quest, weekly offers to pick from, and the comeback card after time away. */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class QuestFlowTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Inject lateinit var exercises: ExerciseRepository
    @Inject lateinit var routines: RoutineRepository
    @Inject lateinit var sessions: SessionRepository
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var quests: QuestRepository

    @Before fun setUp() {
        hilt.inject()
        runBlocking {
            settings.clear()
            settings.setOnboarded(true)
            settings.setUnit(WeightUnit.KG)
            exercises.seedCatalogue()
            val t = StarterRoutines.all.first { it.key == "upper-lower" }.routine
            val id = routines.save(t.copy(active = true, days = t.days.map { it.copy(weekdays = emptySet()) }))
            // Two weeks ago: the comeback card shows today.
            sessions.logAsPlanned(NextDay(routines.get(id)!!, 0), at = System.currentTimeMillis() - 14L * 24 * 3600 * 1000)
        }
    }

    /** The settings store outlives one test: leave it as the next test expects. */
    @After fun tearDown() = runBlocking { settings.setFocusMode(false) }

    private fun waitFor(text: String) = compose.waitUntil(5_000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun todayShowsTheDailyQuestTheComebackAndWeeklyOffers() {
        waitFor("DAILY QUEST")
        waitFor("Welcome back")
        compose.onNodeWithText("14 days away", substring = true).assertExists()
        // One session two weeks ago against a 3-day goal: no streak yet, and the goal shows for this week.
        compose.onNodeWithText("0 week streak").assertExists()
        compose.onNodeWithText("This week: 0 of 3 training days", substring = true).assertExists()
        compose.screenshot("today-quests")
        compose.onNodeWithText("Pick 2 of these", substring = true).performScrollTo()
        compose.onAllNodesWithText("Pick").onFirst().performScrollTo().performClick()
        // Wait on the UI first: fetching semantics idles the main looper, which the view model's pick needs to finish.
        // A bare runBlocking poll inside waitUntil never lets it run.
        waitFor("Pick 1 of these")
        assertThat(runBlocking { quests.observeBoard().first().picked }).hasSize(1)
        compose.screenshot("today-weekly")
    }

    @Test
    fun notThisWeekTurnsWeeklyQuestsOff() {
        waitFor("Not this week")
        compose.onNodeWithText("Not this week").performScrollTo().performClick()
        waitFor("Weekly quests are off this week")
        assertThat(runBlocking { quests.observeBoard().first().skipped }).isTrue()
    }

    @Test
    fun focusModeHidesTheGame() {
        runBlocking { settings.setFocusMode(true) }
        waitFor("Today")
        compose.waitUntil(5_000) { compose.onAllNodesWithText("DAILY QUEST").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("Essence", substring = true).assertDoesNotExist()
    }
}
