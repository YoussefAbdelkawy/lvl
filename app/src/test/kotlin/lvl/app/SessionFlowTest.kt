package lvl.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import com.google.common.truth.Truth.assertThat
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import lvl.core.data.ExerciseRepository
import lvl.core.data.RoutineRepository
import lvl.core.data.SessionRepository
import lvl.core.data.StarterRoutines
import lvl.core.model.WorkoutSource
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The critical flows from the spec: 2-tap logging, resume after the app is killed, "Did it as planned". */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SessionFlowTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createEmptyComposeRule()

    @Inject lateinit var exercises: ExerciseRepository
    @Inject lateinit var settings: lvl.core.data.SettingsRepository
    @Inject lateinit var routines: RoutineRepository
    @Inject lateinit var sessions: SessionRepository

    private var scenario: ActivityScenario<MainActivity>? = null

    @Before fun setUp() {
        hilt.inject()
        runBlocking {
            settings.setUnit(lvl.core.model.WeightUnit.KG) // the settings store outlives a single test
            settings.setOnboarded(true) // skip onboarding: these tests start from Today
            exercises.seedCatalogue()
            // Unpinned days, so "today" is always the first day whatever the test machine's date.
            val t = StarterRoutines.all.first { it.key == "full-body" }.routine
            // Weights in the plan stand in for last time's numbers, which a returning user always has.
            val days = t.days.map { d ->
                d.copy(weekdays = emptySet(), exercises = d.exercises.map { pe -> pe.copy(sets = pe.sets.map { it.copy(weightKg = 60.0) }) })
            }
            routines.save(t.copy(active = true, days = days))
        }
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @After fun tearDown() { scenario?.close() }

    /** Room tells the UI about a change from its own thread, which Compose's idle check does not see: wait for it. */
    private fun waitUntilOn(description: String) = compose.waitUntil(5_000) {
        runCatching { compose.onNodeWithContentDescription(description).assertIsOn() }.isSuccess
    }

    private fun waitFor(text: String) = compose.waitUntil(5_000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun coldStartToFirstLoggedSetInTwoTaps() {
        waitFor("Full Body A")
        compose.screenshot("today")
        compose.onNodeWithText("Start").performScrollTo().performClick() // tap 1
        val firstSet = "Log set 1 of Barbell Full Squat"
        compose.waitUntil(5_000) { compose.onAllNodesWithContentDescription(firstSet).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription(firstSet).performClick() // tap 2
        waitUntilOn(firstSet)
        compose.onNodeWithText("Rest", substring = true).assertIsDisplayed()
        compose.screenshot("session")
        assertThat(runBlocking { sessions.active()!!.sets.count { it.done } }).isEqualTo(1)
    }

    @Test
    fun aFirstEverSetWithNoWeightOpensTheSteppersInsteadOfLogging() {
        runBlocking {
            val r = routines.all().single()
            routines.save(r.copy(days = r.days.map { d -> d.copy(exercises = d.exercises.map { pe -> pe.copy(sets = pe.sets.map { it.copy(weightKg = null) }) }) }))
        }
        waitFor("Full Body A")
        compose.onNodeWithText("Start").performScrollTo().performClick()
        val firstSet = "Log set 1 of Barbell Full Squat"
        compose.waitUntil(5_000) { compose.onAllNodesWithContentDescription(firstSet).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription(firstSet).performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Each side", substring = true).fetchSemanticsNodes().isNotEmpty() || compose.onAllNodesWithText("Empty bar", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.screenshot("session-steppers")
        assertThat(runBlocking { sessions.active()!!.sets.count { it.done } }).isEqualTo(0)
        assertThat(runBlocking { sessions.active()!!.sets.first().weightKg }).isEqualTo(20.0)
    }

    @Test
    fun interruptedSessionResumesWhereItWas() {
        waitFor("Full Body A")
        compose.onNodeWithText("Start").performScrollTo().performClick()
        val second = "Log set 2 of Barbell Full Squat"
        compose.waitUntil(5_000) { compose.onAllNodesWithContentDescription(second).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Log set 1 of Barbell Full Squat").performClick()
        compose.onNodeWithContentDescription(second).performClick()
        compose.waitUntil(5_000) { runBlocking { sessions.active()!!.sets.count { it.done } } == 2 }

        // Kill the activity (and everything in memory with it), then launch the app again.
        scenario!!.close()
        scenario = ActivityScenario.launch(MainActivity::class.java)

        compose.waitUntil(5_000) { compose.onAllNodesWithContentDescription(second).fetchSemanticsNodes().isNotEmpty() }
        waitUntilOn("Log set 1 of Barbell Full Squat")
        waitUntilOn(second)
        compose.onAllNodesWithText("2 of", substring = true).onFirst().assertIsDisplayed()
    }

    @Test
    fun didItAsPlannedLogsTheWholeDayInOneTap() {
        waitFor("Full Body A")
        compose.onNodeWithText("Already did it as planned").performScrollTo().performClick()
        // The first workout ever is the Awakening; the Results screen shows what it gave.
        waitFor("You have awakened")
        waitFor("STATS GAINED")
        compose.onNodeWithText("Logged as planned", substring = true).assertExists()
        compose.screenshot("results-planned")
        val logged = runBlocking { sessions.observeHistory().first() }
        assertThat(logged).hasSize(1)
        assertThat(logged.single().source).isEqualTo(WorkoutSource.PLANNED)
        assertThat(runBlocking { sessions.workout(logged.single().id)!!.sets.none { it.isPr } }).isTrue()
    }

    @Test
    fun theHomeShowsTheHunterAndChooseAnotherWorkoutStartsAnyDay() {
        waitFor("Full Body A")
        compose.onAllNodesWithText("Level", substring = true).onFirst().assertExists()
        compose.onNodeWithText("Choose another workout").performScrollTo().performClick()
        waitFor("Start a workout")
        compose.screenshot("workout-picker")
        compose.onNodeWithText("Empty workout").assertExists()
        compose.onNodeWithText("Create a routine").assertExists()
        compose.onAllNodesWithText("Full Body A").onFirst().assertExists()
        compose.onNodeWithText("Empty workout").performClick()
        compose.waitUntil(5_000) { runBlocking { sessions.active() } != null }
        assertThat(runBlocking { sessions.active()!!.sets }).isEmpty()
    }
}
