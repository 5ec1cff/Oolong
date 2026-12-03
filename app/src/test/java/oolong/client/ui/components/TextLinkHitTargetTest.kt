package oolong.client.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import oolong.client.model.TextSpan
import oolong.client.testing.LegacyAppRule
import oolong.client.testing.ScreenshotFrame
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
class TextLinkHitTargetTest {
    @get:Rule
    val legacyApp = LegacyAppRule()

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var layout: TextLayoutResult
    private val opened = mutableListOf<String>()
    private var replyClicks = 0

    private fun show(span: TextSpan) {
        val links = TextLinkActions({ opened += it }, { opened += "user $it" }, {})
        val text = listOf(TextSpan.Plain("回复 "), span, TextSpan.Plain(": 这里是普通回复内容，不应打开链接。"))
            .toAnnotatedString(Color.Blue, "视频：", Color.Red, "（%s）", links)
        composeRule.setContent {
            ScreenshotFrame {
                Box(Modifier.clickable { replyClicks++ }) {
                    PbContentText(
                        text,
                        modifier = Modifier.width(180.dp).testTag("body"),
                        fontSize = 16.sp,
                        fontFamily = FontFamily.Monospace,
                        onTextLayout = { layout = it },
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun checkWrappedLink(target: String) {
        val range = layout.layoutInput.text.getLinkAnnotations(0, layout.layoutInput.text.length).first()
        val lastLine = layout.getLineForOffset(range.end - 1)
        assertTrue(lastLine > layout.getLineForOffset(range.start), "Link must wrap")
        val plainEnd = layout.getLineEnd(lastLine, visibleEnd = true)
        assertTrue(plainEnd > range.end + 1, "Plain text must follow on the link's last line")

        // Every ordinary character on the last link line still belongs to the reply.
        for (index in range.end until plainEnd) {
            composeRule.onNodeWithTag("body", useUnmergedTree = true).performTouchInput {
                click(layout.getBoundingBox(index).center)
            }
        }
        assertEquals(emptyList(), opened)
        assertEquals(plainEnd - range.end, replyClicks)

        // Both ends of the link remain clickable, including its wrapped part.
        for (index in listOf(range.start, range.end - 1)) {
            composeRule.onNodeWithTag("body", useUnmergedTree = true).performTouchInput {
                click(layout.getBoundingBox(index).center)
            }
        }
        assertEquals(listOf(target, target), opened)
        assertEquals(plainEnd - range.end, replyClicks)
    }

    @Test
    fun `ordinary reply text after a wrapped username does not open the user`() {
        show(TextSpan.Mention("这是一个需要换行的很长用户名", userId = 7))
        checkWrappedLink("user 7")
    }

    @Test
    fun `ordinary reply text after a wrapped address does not open the address`() {
        show(TextSpan.Link("这是一个需要换行的很长链接", "https://example.com"))
        checkWrappedLink("https://example.com")
    }

    @Test
    fun `a line break inside the link does not make following text clickable`() {
        show(TextSpan.Mention("用户名第一行\n第二行", userId = 7))
        checkWrappedLink("user 7")
    }
}
