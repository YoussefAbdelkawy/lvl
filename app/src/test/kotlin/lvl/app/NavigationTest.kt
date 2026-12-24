package lvl.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import lvl.core.data.SettingsRepository
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class)
class NavigationTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Inject lateinit var settings: SettingsRepository

    @Before fun setUp() {
        hilt.inject()
        runBlocking { settings.setOnboarded(true) }
    }

    @Test
    fun gatesTabShowsTheGateBoard() {
        compose.awaitApp()
        compose.onNodeWithText("Gates").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Power Rating", substring = true).fetchSemanticsNodes().isNotEmpty() }
        // A brand-new hunter's board is all E-rank gates. The list is lazy, so scroll the first one into view.
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Enter E-rank Gate"))
        compose.onAllNodesWithText("Enter E-rank Gate").onFirst().assertIsDisplayed()
    }
}
