package oolong.client.ui.designsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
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
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "+w393dp-h851dp-xxhdpi")
class PostContextMenuTest {
    @get:Rule
    val legacyApp = LegacyAppRule()

    @get:Rule
    val composeRule = createComposeRule()

    private val actions = mutableListOf<String>()
    private lateinit var menus: ContextMenus

    private fun show(y: Float, withLink: Boolean = true, extraRows: Int = 0) {
        composeRule.setContent {
            ScreenshotFrame { ContextMenuHost { menus = checkNotNull(LocalContextMenus.current) } }
        }
        val root = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
        val link = listOf(
            ContextMenuItem(Symbols.ContentCopy, "复制链接") { actions += "link" },
            ContextMenuItem(Symbols.Link, "打开链接") { actions += "open" },
        )
        val post = buildList {
            add(ContextMenuItem(Symbols.Reply, "回复") { actions += "reply" })
            add(ContextMenuItem(
                Symbols.ContentCopy, "选择复制",
                children = listOf(ContextMenuItem(null, "复制全文") { actions += "full" }),
                childrenOnArrow = true,
            ) { actions += "copy" })
            repeat(extraRows) { add(ContextMenuItem(null, "操作 $it")) }
            add(ContextMenuItem(Symbols.Flag, "举报", startsGroup = true) { actions += "report" })
        }
        composeRule.runOnIdle {
            menus.show(
                items = if (withLink) link else emptyList(),
                anchor = Rect(Offset(root.center.x, root.height * y), Size.Zero),
                postItems = post,
            )
        }
        composeRule.waitForIdle()
    }

    private fun bounds(text: String) = composeRule.onNodeWithText(text).assertIsDisplayed().fetchSemanticsNode().boundsInRoot

    @Test
    fun `opposite menus open the copy submenu from the reversed post row`() {
        show(0.5f)
        assertTrue(bounds("举报").bottom < bounds("选择复制").top)
        assertTrue(bounds("选择复制").bottom <= bounds("回复").top)
        assertTrue(bounds("回复").bottom < bounds("复制链接").top)
        assertTrue(bounds("复制链接").bottom <= bounds("打开链接").top)
        composeRule.onNodeWithContentDescription("更多操作：选择复制").performTouchInput { click() }
        composeRule.onNodeWithText("复制全文").performTouchInput { click() }
        assertEquals(listOf("full"), actions)
    }

    @Test
    fun `both menus reverse near the bottom and a slide selects the right row`() {
        show(0.95f)
        assertTrue(bounds("举报").bottom < bounds("回复").top)
        assertTrue(bounds("回复").bottom < bounds("打开链接").top)
        assertTrue(bounds("打开链接").bottom <= bounds("复制链接").top)
        val start = bounds("复制链接").center
        val end = bounds("回复").center
        composeRule.runOnIdle { menus.moveFinger(start) }
        composeRule.runOnIdle { menus.liftFinger(end) }
        composeRule.runOnIdle { assertEquals(listOf("reply"), actions) }
    }

    @Test
    fun `a post by itself also puts the first action closest to the finger`() {
        show(0.95f, withLink = false)
        assertTrue(bounds("举报").bottom < bounds("选择复制").top)
        assertTrue(bounds("选择复制").bottom <= bounds("回复").top)
        composeRule.onNodeWithText("选择复制").performTouchInput { click() }
        assertEquals(listOf("copy"), actions)
    }

    @Test
    fun `a reversed post scrolls from its first action without moving the link menu`() {
        show(0.95f, extraRows = 24)
        val link = bounds("复制链接")
        bounds("回复")
        composeRule.onNodeWithText("举报").performScrollTo().assertIsDisplayed()
        assertEquals(link, bounds("复制链接"))
        composeRule.onNodeWithText("举报").performTouchInput { click() }
        assertEquals(listOf("report"), actions)
    }
}
