package lvl.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import lvl.core.data.ExerciseRepository
import lvl.core.data.RoutineRepository
import lvl.core.data.SessionRepository
import lvl.core.data.StarterRoutines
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
class HistoryFlowTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Inject lateinit var exercises: ExerciseRepository
    @Inject lateinit var settings: lvl.core.data.SettingsRepository
    @Inject lateinit var routines: RoutineRepository
    @Inject lateinit var sessions: SessionRepository

    @Before fun setUp() {
        hilt.inject()
        runBlocking {
            settings.setUnit(lvl.core.model.WeightUnit.KG) // the settings store outlives a single test
            settings.setOnboarded(true) // skip onboarding: these tests start from Today
            exercises.seedCatalogue()
            val t = StarterRoutines.all.first { it.key == "full-body" }.routine
            routines.save(t.copy(active = true, days = t.days.map { it.copy(weekdays = emptySet()) }))
            // Two sessions, the second heavier, so records and the chart have something to show.
            listOf(60.0, 65.0).forEach { kg ->
                val id = sessions.start(sessions.nextDay()!!.let { lvl.core.data.NextDay(it.routine, 0) })
                sessions.active()!!.sets.filter { it.slot == 0 }.forEach { sessions.updateSet(it.id, weightKg = kg); sessions.logSet(it.id) }
                sessions.finish(id)
            }
        }
    }

    private fun waitFor(text: String) = compose.waitUntil(5_000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun historyRecordsAndChartShowLoggedWorkouts() {
        compose.awaitApp()
        compose.onNodeWithText("Train").performClick()
        compose.onNodeWithText("History").performClick()
        waitFor("2 WORKOUTS")
        compose.screenshot("history")
        compose.onAllNodesWithText("Full Body A").onFirst().performClick()
        waitFor("Delete this workout")
        compose.screenshot("workout-detail")
        compose.activity.onBackPressedDispatcher.onBackPressed()
        compose.activity.onBackPressedDispatcher.onBackPressed()
        compose.onNodeWithText("Records").performClick()
        waitFor("Est. 1RM")
        compose.screenshot("records")
        compose.onNodeWithText("Barbell Full Squat").performClick()
        waitFor("Best 82.3 kg") // 65 × (1 + 8/30)
        compose.screenshot("exercise-progress")
    }
}
