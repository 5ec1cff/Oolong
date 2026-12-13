package oolong.client.ui.components

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import oolong.client.model.TextSpan
import oolong.client.testing.LegacyAppRule
import oolong.client.testing.ScreenshotFrame
import oolong.client.ui.designsystem.ContextMenuItem
import oolong.client.ui.designsystem.ContextMenus
import oolong.client.ui.designsystem.LocalContextMenus
import oolong.client.ui.designsystem.longPressMenu
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "+w393dp-h851dp-xxhdpi")
class PostLinkMenuTest {
    @get:Rule
    val legacyApp = LegacyAppRule()

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val menus = ContextMenus()
    private val opened = mutableListOf<String>()
    private lateinit var layout: TextLayoutResult
    private val url = "https://example.com/real?pid=123"

    private fun open(span: TextSpan = TextSpan.Link("链接文字", url)) {
        val links = TextLinkActions({ opened += it }, {}, {})
        val text = listOf(TextSpan.Plain("正文 "), span).toAnnotatedString(Color.Blue, "视频：", Color.Red, "（%s）", links)
        composeRule.setContent {
            ScreenshotFrame {
                CompositionLocalProvider(LocalContextMenus provides menus) {
                    Box(Modifier.longPressMenu(items = { listOf(ContextMenuItem(null, "楼层菜单") {}) })) {
                        PbContentText(text, Modifier.width(180.dp).testTag("body"), onTextLayout = { layout = it })
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun linkPosition(): Offset {
        val range = layout.layoutInput.text.getLinkAnnotations(0, layout.layoutInput.text.length).first()
        return layout.getBoundingBox(range.start).center
    }

    @Test
    fun `tapping a link still opens it without a menu`() {
        open()
        composeRule.onNodeWithTag("body", useUnmergedTree = true).performTouchInput { click(linkPosition()) }
        assertEquals(listOf(url), opened)
        assertNull(menus.request)
    }

    @Test
    fun `a link long press offers its real address without opening it or the floor menu`() {
        open()
        composeRule.onNodeWithTag("body", useUnmergedTree = true).performTouchInput { longClick(linkPosition()) }
        assertEquals(emptyList(), opened)
        val items = menus.request!!.items
        assertEquals(listOf("复制链接", "打开链接"), items.map { it.label })
        composeRule.runOnIdle { items.first().onClick() }
        val clipboard = composeRule.activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        assertEquals(url, clipboard.primaryClip!!.getItemAt(0).text.toString())
        composeRule.runOnIdle { items.last().onClick() }
        assertEquals(listOf(url), opened)
    }

    @Test
    fun `copying a check link writes the original address`() {
        open(TextSpan.Link("网页", "https://tieba.baidu.com/mo/q/checkurl?url=https%3A%2F%2Fexample.com%2Freal%3Fpid%3D123&urlrefer=post"))
        composeRule.onNodeWithTag("body", useUnmergedTree = true).performTouchInput { longClick(linkPosition()) }
        composeRule.runOnIdle { menus.request!!.items.first().onClick() }
        val clipboard = composeRule.activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        assertEquals(url, clipboard.primaryClip!!.getItemAt(0).text.toString())
        assertEquals(emptyList(), opened)
    }

    @Test
    fun `video links have the same long press menu`() {
        open(TextSpan.VideoLink("视频", url))
        composeRule.onNodeWithTag("body", useUnmergedTree = true).performTouchInput { longClick(linkPosition()) }
        assertEquals(listOf("复制链接", "打开链接"), menus.request!!.items.map { it.label })
        assertEquals(emptyList(), opened)
    }

    @Test
    fun `a wrapped link also has a menu on its last line`() {
        open(TextSpan.Link("这段链接文字很长需要换行以后才能显示完整", url))
        val range = layout.layoutInput.text.getLinkAnnotations(0, layout.layoutInput.text.length).first()
        val position = layout.getBoundingBox(range.end - 1).center
        composeRule.onNodeWithTag("body", useUnmergedTree = true).performTouchInput { longClick(position) }
        assertEquals(listOf("复制链接", "打开链接"), menus.request!!.items.map { it.label })
        assertEquals(emptyList(), opened)
    }

    @Test
    fun `the host warning offers the same real address as its link`() {
        open(TextSpan.Link("other.example", url, actualHost = "example.com"))
        val range = layout.layoutInput.text.getLinkAnnotations(0, layout.layoutInput.text.length).last()
        val position = layout.getBoundingBox(range.start).center
        composeRule.onNodeWithTag("body", useUnmergedTree = true).performTouchInput { longClick(position) }
        composeRule.runOnIdle { menus.request!!.items.last().onClick() }
        assertEquals(listOf(url), opened)
    }

    @Test
    fun `plain text keeps the floor long press menu`() {
        open()
        composeRule.onNodeWithTag("body", useUnmergedTree = true).performTouchInput { longClick(layout.getBoundingBox(0).center) }
        assertEquals(listOf("楼层菜单"), menus.request!!.items.map { it.label })
        assertEquals(emptyList(), opened)
    }

    @Test
    fun `dragging off a link does not open it or show its menu`() {
        open()
        composeRule.onNodeWithTag("body", useUnmergedTree = true).performTouchInput { swipeUp(startY = linkPosition().y, endY = -100f) }
        assertNull(menus.request)
        assertEquals(emptyList(), opened)
    }
}
