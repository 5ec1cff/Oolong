package oolong.client.ui.forum.levels

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import kotlinx.collections.immutable.toImmutableList
import oolong.client.arch.LoadState
import oolong.client.testing.LegacyAppRule
import oolong.client.testing.ScreenshotFrame
import oolong.client.ui.forum.ForumEvent
import oolong.client.ui.forum.ForumPreviewData
import oolong.client.ui.forum.ForumScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "+w393dp-h851dp-xxhdpi")
class ForumLevelsScreenTest {
    @get:Rule
    val legacyApp = LegacyAppRule()

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `the viewer's level on the forum page opens its titles`() {
        val events = mutableListOf<ForumEvent>()
        composeRule.setContent { ScreenshotFrame { ForumScreen(ForumPreviewData.loaded, onEvent = events::add) } }
        composeRule.onNode(hasText("LV") and hasClickAction()).performClick()
        assertTrue(ForumEvent.OpenLevels in events)
    }

    @Test
    fun `titles read down the left half then the right with full experience values`() {
        composeRule.setContent {
            ScreenshotFrame { ForumLevelsScreen(LoadState.Success(ForumLevelsTestData.levels), onRetry = {}, onBack = {}) }
        }
        fun title(name: String) = composeRule.onNodeWithText(name, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val first = title("新兵")
        val ninth = title("大尉")
        val tenth = title("少校")
        val eighteenth = title("元帅")
        assertEquals(first.top, tenth.top)
        assertEquals(ninth.top, eighteenth.top)
        assertTrue(first.left < tenth.left)
        assertTrue(first.top < ninth.top)
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText("300000").assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertFalse(layouts.single().hasVisualOverflow)
    }

    @Test
    fun `an odd number of titles leaves the last right cells empty`() {
        composeRule.setContent {
            ScreenshotFrame {
                ForumLevelsScreen(LoadState.Success(ForumLevelsTestData.levels.take(3).toImmutableList()), onRetry = {}, onBack = {})
            }
        }
        for (name in listOf("新兵", "列兵", "下士")) composeRule.onNodeWithText(name, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `large text keeps full experience on one line and lets the table scroll`() {
        RuntimeEnvironment.setFontScale(2f)
        composeRule.setContent {
            ScreenshotFrame { ForumLevelsScreen(LoadState.Success(ForumLevelsTestData.levels), onRetry = {}, onBack = {}) }
        }
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText("300000").performScrollTo().assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals(1, layouts.single().lineCount)
        assertFalse(layouts.single().hasVisualOverflow)
    }
}
