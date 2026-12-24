package lvl.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import lvl.core.data.ExerciseRepository
import lvl.core.data.NextDay
import lvl.core.data.RoutineRepository
import lvl.core.data.SessionRepository
import lvl.core.data.SettingsRepository
import lvl.core.data.StarterRoutines
import lvl.core.model.WeightUnit
import org.junit.Before
import org.junit.Rule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performTouchInput
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HunterFlowTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Inject lateinit var exercises: ExerciseRepository
    @Inject lateinit var routines: RoutineRepository
    @Inject lateinit var sessions: SessionRepository
    @Inject lateinit var settings: SettingsRepository

    @Before fun setUp() {
        hilt.inject()
        runBlocking {
            settings.setUnit(WeightUnit.KG)
            settings.setOnboarded(true) // skip onboarding: these tests start from Today
            exercises.seedCatalogue()
            val t = StarterRoutines.all.first { it.key == "upper-lower" }.routine
            val id = routines.save(t.copy(active = true, days = t.days.map { it.copy(weekdays = emptySet()) }))
            val r = routines.get(id)!!
            listOf(0, 1).forEach { day ->
                val w = sessions.start(NextDay(r, day))
                sessions.active()!!.sets.forEach { sessions.updateSet(it.id, weightKg = it.weightKg ?: 40.0); sessions.logSet(it.id) }
                sessions.finish(w)
            }
        }
    }

    @Test
    fun hunterTabShowsLevelBuildBodyAndStats() {
        compose.awaitApp()
        compose.onNodeWithText("Hunter").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("BUILD").fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Lv", substring = true).fetchSemanticsNodes().size >= 6 }
        compose.waitForIdle()
        compose.screenshot("hunter")
        compose.onNodeWithText("Heavy sets of 1–6 reps. Only logged lifts raise it").assertExists()
    }

    @Test
    fun holdingAStatExplainsHowItIsCalculated() {
        compose.awaitApp()
        compose.onNodeWithText("Hunter").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Heavy sets of 1–6 reps. Only logged lifts raise it").fetchSemanticsNodes().isNotEmpty() }
        // Today's condition panel (the workouts just logged give a Post-Workout Surge) can push the stats below the fold.
        compose.onNodeWithText("Heavy sets of 1–6 reps. Only logged lifts raise it").performScrollTo().performTouchInput { longClick() }
        compose.waitUntil(5_000) { compose.onAllNodesWithText("No health reading measures strength", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("TRAINING").assertExists()
        compose.onNodeWithText("Close").performClick()
    }
}
