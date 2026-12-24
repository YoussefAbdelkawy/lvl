package lvl.app

import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.google.common.truth.Truth.assertThat
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import lvl.core.data.ExerciseRepository
import lvl.core.data.RoutineRepository
import lvl.core.data.SettingsRepository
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
class DescribeFlowTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Inject lateinit var exercises: ExerciseRepository
    @Inject lateinit var routines: RoutineRepository
    @Inject lateinit var settings: SettingsRepository

    @Before fun setUp() {
        hilt.inject()
        runBlocking { settings.setOnboarded(true); exercises.seedCatalogue() }
    }

    private fun waitForText(text: String) =
        compose.waitUntil(10_000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    private fun waitForButton(name: String) =
        compose.waitUntil(10_000) { compose.onAllNodesWithContentDescription(name, substring = true).fetchSemanticsNodes().isNotEmpty() }

    private fun openCards(description: String) {
        compose.onNodeWithText("Exercises and sets").performTextInput(description)
        compose.screenshot("describe-input")
        compose.onNodeWithText("Make my cards").performScrollTo().performClick()
        waitForButton("Card pack")
        compose.screenshot("describe-pack")
        compose.onNodeWithContentDescription("Card pack", substring = true).performClick()
    }

    @Test
    fun describedWorkoutBecomesARoutine() {
        compose.awaitApp()
        compose.onNodeWithText("Train").performClick()
        compose.onNodeWithText("Describe a workout").performClick()
        openCards("bench press 4 sets of 8, then squats and leg press 3 sets each")
        waitForButton("Edit Barbell Bench Press")
        compose.onNodeWithText("4 × 8 reps").assertIsDisplayed()
        compose.screenshot("describe-card")

        // The pencil: another exercise and one more set.
        compose.onNodeWithContentDescription("Edit Barbell Bench Press").performClick()
        compose.onNodeWithContentDescription("More Sets").performClick()
        compose.onNodeWithText("Dumbbell Bench Press").performClick()
        compose.screenshot("describe-edit")
        compose.onNodeWithText("Done").performClick()
        waitForButton("Edit Dumbbell Bench Press")
        compose.onNodeWithText("5 × 8 reps").assertIsDisplayed()

        compose.onNodeWithText("Add 3 exercises to my plan").performClick()
        waitForText("Active routine")
        val day = runBlocking { routines.all() }.single().days.single()
        assertThat(day.exercises.map { it.exerciseId }).containsExactly("og:0289", "og:0043", "og:2224").inOrder()
        assertThat(day.exercises.map { it.sets.size }).containsExactly(5, 3, 3).inOrder()
    }

    @Test
    fun describedExercisesJoinTheDayThatAsked() {
        compose.awaitApp()
        compose.onNodeWithText("Train").performClick()
        compose.onNodeWithText("New routine").performClick()
        waitForText("Describe it")
        compose.onNodeWithText("Describe it").performClick()
        openCards("curls 3x12")
        waitForText("Add 1 exercise to my plan")
        compose.onNodeWithText("Add 1 exercise to my plan").performClick()
        waitForText("Dumbbell Biceps Curl")
        compose.onNodeWithText("3 × 12 reps", substring = true).assertIsDisplayed()
    }

    @Test
    fun chatterGetsAnExplanationInsteadOfAnEmptyPack() {
        compose.awaitApp()
        compose.onNodeWithText("Train").performClick()
        compose.onNodeWithText("Describe a workout").performClick()
        compose.onNodeWithText("Exercises and sets").performTextInput("hello there")
        compose.onNodeWithText("Make my cards").performScrollTo().performClick()
        waitForText("No exercises found")
        compose.onAllNodesWithText("hello there").onFirst().assertIsDisplayed()
    }

    /** The privacy policy promises this. The speech library asks for it, so the manifest has to keep taking it out. */
    @Test
    fun appHasNoInternetPermission() {
        val app = compose.activity
        val asked = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()
        assertThat(asked.toList()).doesNotContain(android.Manifest.permission.INTERNET)
    }
}
