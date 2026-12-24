package lvl.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import lvl.core.data.ExerciseRepository
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TrainFlowTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Inject lateinit var exercises: ExerciseRepository
    @Inject lateinit var settings: lvl.core.data.SettingsRepository

    @Before fun setUp() {
        hilt.inject()
        runBlocking { settings.setOnboarded(true); exercises.seedCatalogue() }
    }

    @Test
    fun templateBecomesAnEditableActiveRoutine() {
        compose.awaitApp()
        compose.onNodeWithText("Train").performClick()
        compose.onNodeWithText("From a template").performClick()
        compose.screenshot("train-templates")
        compose.onNodeWithText("Full Body 3×", substring = true).performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Active routine").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Barbell Full Squat").assertIsDisplayed()
        compose.screenshot("routine-editor")
        compose.onNodeWithText("Barbell Full Squat").performClick()
        compose.screenshot("routine-editor-sets")
    }

    @Test
    fun dataScreenExplainsImportAndBackup() {
        compose.awaitApp()
        compose.onNodeWithText("Train").performClick()
        compose.onNodeWithText("Import, export and backup").performClick()
        compose.onNodeWithText("Import from Strong or Hevy").assertIsDisplayed()
        compose.screenshot("data")
    }

    @Test
    fun libraryFiltersByMuscleGroup() {
        compose.awaitApp()
        compose.onNodeWithText("Train").performClick()
        compose.onNodeWithText("Exercise library").performClick()
        compose.onNodeWithText("Search exercises").performTextInput("full squat")
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Barbell Full Squat").fetchSemanticsNodes().isNotEmpty() }
        compose.screenshot("exercise-library")
        compose.onNodeWithContentDescription("Show how to do Barbell Full Squat").performClick()
        compose.onNodeWithContentDescription("Video of Barbell Full Squat").assertIsDisplayed()
        compose.screenshot("exercise-preview")
        compose.onNodeWithText("Close").performClick()
        compose.onAllNodesWithText("Barbell Full Squat").onFirst().performClick()
        compose.onNodeWithText("Feeds STR / VIT", substring = true).assertIsDisplayed()
    }
}
