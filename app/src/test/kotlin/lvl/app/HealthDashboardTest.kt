package lvl.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import lvl.core.data.HunterRepository
import lvl.core.data.SettingsRepository
import lvl.core.model.WeightUnit
import lvl.core.stats.ActivityDay
import lvl.core.stats.Sex
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A hunter with a month of watch data and no training: the dashboard and a stat's breakdown. */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HealthDashboardTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var hunter: HunterRepository

    @Before fun setUp() {
        hilt.inject()
        runBlocking {
            settings.setUnit(WeightUnit.KG)
            settings.setOnboarded(true)
            settings.setBirthYear(LocalDate.now().year - 29)
            settings.setSex(Sex.MALE)
            val today = LocalDate.now()
            hunter.sync(
                (0 until 30).map { i ->
                    ActivityDay(
                        today.minusDays(i.toLong()), steps = 7_500L + (i % 5) * 600, cardioMinutes = if (i % 3 == 0) 35 else 0,
                        avgHeartRate = if (i % 3 == 0) 152 else null, sleepMinutes = 425 + (i % 4) * 12, hrvMs = 52.0 + i % 7, restingHr = 56 + i % 3,
                    )
                },
            )
        }
    }

    @Test
    fun theHunterTabShowsBodyReadingsAndABreakdown() {
        compose.awaitApp()
        compose.onNodeWithText("Hunter").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("BODY READINGS · LAST 30 DAYS").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("BODY READINGS · LAST 30 DAYS").performScrollTo()
        compose.waitForIdle()
        compose.screenshot("health-dashboard")
        compose.onNodeWithText("VO2 MAX (ESTIMATED)").assertExists()

        compose.onNodeWithText("Cardio, steps and resting heart rate").performScrollTo().performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("WHERE YOUR XP COMES FROM").fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        compose.screenshot("stat-breakdown-sta")
        compose.onNodeWithText("Close").performClick()
    }
}
