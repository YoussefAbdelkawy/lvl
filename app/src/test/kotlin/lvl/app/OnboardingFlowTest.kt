package lvl.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.google.common.truth.Truth.assertThat
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.time.DayOfWeek
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import lvl.core.data.ExerciseRepository
import lvl.core.data.RoutineRepository
import lvl.core.data.SettingsRepository
import lvl.core.model.AthleteMode
import lvl.core.model.WeightUnit
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A fresh install: onboarding in a few taps, ending on Today with a routine pinned to the chosen days. */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OnboardingFlowTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var routines: RoutineRepository
    @Inject lateinit var exercises: ExerciseRepository

    @Before fun setUp() {
        hilt.inject()
        runBlocking { settings.clear(); exercises.seedCatalogue() }
    }

    /** The settings store outlives one test: leave it as the other tests expect. */
    @After fun tearDown() = runBlocking { settings.clear(); settings.setOnboarded(true) }

    private fun waitFor(text: String) = compose.waitUntil(5_000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    private fun next() = compose.onNodeWithText("Next").performScrollTo().performClick()

    @Test
    fun aNewHunterIsSetUpInAFewTaps() {
        waitFor("What do you train for?")
        compose.screenshot("onboarding-mode")
        compose.onNodeWithText("Powerlifter").performClick()
        next()
        waitFor("How long have you been training?")
        compose.onNodeWithText("Some experience").performClick()
        next()
        waitFor("Which days do you plan to train?")
        compose.onNodeWithContentDescription("Friday").performClick() // Mon, Wed (Fri off)
        compose.onNodeWithContentDescription("Thursday").performClick() // Mon, Wed, Thu
        compose.screenshot("onboarding-days")
        next()
        waitFor("Kilograms or pounds?")
        compose.onNodeWithText("Pounds (lb)").performClick()
        next()
        waitFor("Pick a starting split")
        compose.screenshot("onboarding-split")
        compose.onNodeWithText("Import my history", substring = true).assertExists()
        // The first suggestion for a powerlifter.
        compose.onAllNodesWithText("days a week", substring = true).onFirst().performClick()

        compose.waitUntil(5_000) { compose.onAllNodesWithText("DAILY QUEST").fetchSemanticsNodes().isNotEmpty() }
        val s = runBlocking { settings.current() }
        assertThat(s.onboarded).isTrue()
        assertThat(s.mode).isEqualTo(AthleteMode.POWERLIFTER)
        assertThat(s.unit).isEqualTo(WeightUnit.LB)
        assertThat(s.trainingDays).containsExactly(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY)
        val active = runBlocking { routines.all() }.single { it.active }
        if (active.days.size == 3) {
            assertThat(active.days.map { it.weekdays.single() }).containsExactly(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY).inOrder()
        } else {
            assertThat(active.days.all { it.weekdays.isEmpty() }).isTrue()
        }
    }

    @Test
    fun skippingLeavesNoRoutineAndLandsOnToday() {
        waitFor("What do you train for?")
        repeat(4) { next() }
        waitFor("Pick a starting split")
        compose.onNodeWithText("Skip", substring = true).performScrollTo().performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("No routine yet").fetchSemanticsNodes().isNotEmpty() }
        assertThat(runBlocking { routines.all() }).isEmpty()
    }
}
