package oolong.client.ui.designsystem

import androidx.compose.material.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import oolong.client.testing.LegacyAppRule
import oolong.client.testing.ScreenshotFrame
import oolong.client.ui.designsystem.theme.Symbols
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "+w393dp-h851dp-xxhdpi")
class ContextMenuSplitActionTest {
    @get:Rule
    val legacyApp = LegacyAppRule()

    @get:Rule
    val composeRule = createComposeRule()

    private val actions = mutableListOf<String>()

    private fun open(split: Boolean = true) {
        composeRule.setContent {
            ScreenshotFrame {
                ContextMenuHost {
                    Text(
                        "打开菜单",
                        Modifier.clickMenu(items = {
                            listOf(ContextMenuItem(
                                Symbols.ContentCopy,
                                "默认操作",
                                children = listOf(ContextMenuItem(null, "另一操作") { actions += "child" }),
                                childrenOnArrow = split,
                            ) { actions += "default" })
                        }),
                    )
                }
            }
        }
        composeRule.onNodeWithText("打开菜单").performClick()
    }

    @Test
    fun `the row runs its action without expanding its children`() {
        open()
        composeRule.onNodeWithText("默认操作").performTouchInput { click() }
        assertEquals(listOf("default"), actions)
        composeRule.onNodeWithText("另一操作").assertDoesNotExist()
    }

    @Test
    fun `the arrow opens children without running the row action`() {
        open()
        composeRule.onNodeWithContentDescription("更多操作：默认操作").performTouchInput { click() }
        composeRule.onNodeWithText("另一操作").assertIsDisplayed().performTouchInput { click() }
        assertEquals(listOf("child"), actions)
    }

    @Test
    fun `the expanded head also runs its default action`() {
        open()
        composeRule.onNodeWithContentDescription("更多操作：默认操作").performClick()
        composeRule.onAllNodesWithText("默认操作").onLast().performTouchInput { click() }
        assertEquals(listOf("default"), actions)
    }

    @Test
    fun `a normal submenu still opens from any part of its row`() {
        open(split = false)
        composeRule.onNodeWithText("默认操作").performTouchInput { click() }
        composeRule.onNodeWithText("另一操作").assertIsDisplayed().performClick()
        assertEquals(listOf("child"), actions)
    }
}
