package lvl.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import lvl.core.designsystem.LvlTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NavigationTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun gatesTabShowsPhaseTwoMessage() {
        compose.setContent { LvlTheme { LvlApp() } }
        compose.onNodeWithText("Gates").performClick()
        compose.onNodeWithText("Dungeon runs arrive in Phase 2", substring = true).assertIsDisplayed()
    }
}
