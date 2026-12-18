package lvl.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.onNodeWithText as node
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import lvl.core.data.BodyRepository
import lvl.core.data.SettingsRepository
import lvl.core.model.BodyMetric
import lvl.core.model.WeightUnit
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
class BodyFlowTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Inject lateinit var body: BodyRepository
    @Inject lateinit var settings: SettingsRepository

    @Before fun setUp() {
        hilt.inject()
        runBlocking {
            settings.setUnit(WeightUnit.LB)
            settings.setOnboarded(true) // skip onboarding: these tests start from Today
            listOf(82.0, 81.2, 80.5).forEachIndexed { i, kg -> body.log(BodyMetric.BODYWEIGHT, kg, at = 1_700_000_000_000L + i * 86_400_000L * 7) }
        }
    }

    @org.junit.After fun resetUnit() = runBlocking { settings.setUnit(WeightUnit.KG) }

    private fun waitFor(text: String) = compose.waitUntil(5_000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun bodyweightShowsInPoundsAndANewEntryIsSaved() {
        compose.awaitApp()
        compose.onNodeWithText("Train").performClick()
        compose.onNodeWithText("Body").performClick()
        waitFor("177.5 lb") // 80.5 kg
        compose.screenshot("body")
        compose.onNodeWithText("Log bodyweight").performClick()
        compose.node("177.5").performTextReplacement("176")
        compose.onNodeWithText("Save").performClick()
        waitFor("176 lb")
    }
}
