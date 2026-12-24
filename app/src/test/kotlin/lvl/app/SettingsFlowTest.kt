package lvl.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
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

/** Settings from the gear on Today: units, training days, reminder, Focus mode and deleting everything. */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsFlowTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var routines: RoutineRepository
    @Inject lateinit var exercises: ExerciseRepository

    @Before fun setUp() {
        hilt.inject()
        runBlocking {
            settings.clear()
            settings.setOnboarded(true)
            exercises.seedCatalogue()
            routines.save(StarterRoutines.all.first().routine.copy(active = true))
        }
    }

    /** The settings store outlives one test: leave it as the other tests expect. */
    @After fun tearDown() = runBlocking { settings.clear(); settings.setOnboarded(true) }

    private fun waitFor(text: String) = compose.waitUntil(5_000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    /** Polls the store while idling the UI, which the view model needs to finish its write. */
    private fun waitForSettings(check: (lvl.core.data.Settings) -> Boolean) = compose.waitUntil(5_000) {
        compose.onAllNodesWithText("UNITS").fetchSemanticsNodes()
        check(runBlocking { settings.current() })
    }

    private fun openSettings() {
        compose.awaitApp()
        compose.waitUntil(5_000) { compose.onAllNodesWithContentDescription("Settings").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Settings").performClick()
        waitFor("UNITS")
    }

    @Test
    fun changesSaveRightAway() {
        openSettings()
        compose.screenshot("settings")
        compose.onNodeWithText("Pounds (lb)").performClick()
        compose.onNodeWithContentDescription("Tuesday").performScrollTo().performClick()
        compose.onNodeWithText("+30 min").performScrollTo().performClick()
        waitFor("17:30")
        compose.onNodeWithText("Focus mode").performScrollTo().performClick()
        waitForSettings { it.focusMode && it.unit == WeightUnit.LB }
        val s = runBlocking { settings.current() }
        assertThat(s.unit).isEqualTo(WeightUnit.LB)
        assertThat(s.trainingDays).containsExactly(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
        assertThat(s.reminderMinutes).isEqualTo(17 * 60 + 30)
    }

    @Test
    fun gateSoundSwitchesSave() {
        openSettings()
        compose.onNodeWithText("Sound effects").performScrollTo().performClick()
        compose.onNodeWithText("Music").performScrollTo().performClick()
        waitForSettings { !it.soundOn && !it.musicOn }
        val s = runBlocking { settings.current() }
        assertThat(s.soundOn).isFalse()
        assertThat(s.musicOn).isFalse()
    }

    @Test
    fun theLastTrainingDayCannotBeRemoved() {
        runBlocking { settings.setTrainingDays(setOf(DayOfWeek.MONDAY)) }
        openSettings()
        compose.onNodeWithContentDescription("Monday").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Tuesday").performScrollTo().performClick()
        waitForSettings { DayOfWeek.TUESDAY in it.trainingDays }
        assertThat(runBlocking { settings.current().trainingDays }).containsExactly(DayOfWeek.MONDAY, DayOfWeek.TUESDAY)
    }

    @Test
    fun deleteAllDataAsksFirstThenStartsOver() {
        openSettings()
        compose.onNodeWithText("Delete all data").performScrollTo().performClick()
        waitFor("Delete all data?")
        compose.screenshot("settings-delete")
        compose.onNodeWithText("Keep my data").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Delete all data?").fetchSemanticsNodes().isEmpty() }
        assertThat(runBlocking { routines.all() }).isNotEmpty()

        compose.onNodeWithText("Delete all data").performScrollTo().performClick()
        waitFor("Delete all data?")
        compose.onNodeWithText("Delete everything").performClick()
        waitFor("What do you train for?")
        assertThat(runBlocking { routines.all() }).isEmpty()
        assertThat(runBlocking { settings.current().onboarded }).isFalse()
    }
}
