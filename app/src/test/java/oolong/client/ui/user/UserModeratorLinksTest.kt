package oolong.client.ui.user

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import oolong.client.model.UserProfile
import oolong.client.navigation.ForumKey
import oolong.client.navigation.Key
import oolong.client.navigation.LocalNavigator
import oolong.client.navigation.Navigator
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
class UserModeratorLinksTest {
    @get:Rule
    val legacyApp = LegacyAppRule()

    @get:Rule
    val composeRule = createComposeRule()

    private val opened = mutableListOf<Key>()
    private val navigator = object : Navigator {
        override fun navigate(key: Key) {
            opened += key
        }
        override fun navigateUp() = Unit
    }

    private fun show(profile: UserProfile, width: Dp = 320.dp) {
        composeRule.setContent {
            ScreenshotFrame {
                CompositionLocalProvider(LocalNavigator provides navigator) {
                    Box(Modifier.width(width)) {
                        UserProfileHeader(profile, isSelf = false, onButton = null, onCopyId = {}, docking = false)
                    }
                }
            }
        }
    }

    private fun layout(text: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single()
    }

    @Test
    fun `a moderator's full forum name replaces the short title and opens the forum`() {
        show(ModeratorProfileTestData.single)
        val title = "明日方舟重岳大哥吧 吧主"
        composeRule.onNodeWithText(title, useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("明日方舟重岳大...吧吧主").assertDoesNotExist()
        val layout = layout(title)
        val link = layout.layoutInput.text.getLinkAnnotations(0, title.length).single()
        composeRule.onNodeWithText(title, useUnmergedTree = true).performTouchInput {
            click(layout.getBoundingBox(link.end - 1).center)
        }
        assertEquals(listOf<Key>(ForumKey("明日方舟重岳大哥")), opened)
    }

    @Test
    fun `each wrapped forum link opens its own forum while separators and the role stay plain`() {
        show(ModeratorProfileTestData.multiple, width = 150.dp)
        val title = "千早爱音抗压吧 / mygo千早爱音抗压吧 吧主"
        val layout = layout(title)
        val links = layout.layoutInput.text.getLinkAnnotations(0, title.length)
        assertEquals(2, links.size)
        assertTrue(layout.getLineForOffset(links[1].end - 1) > layout.getLineForOffset(links[1].start))
        for (link in links) {
            for (index in listOf(link.start, link.end - 1)) {
                composeRule.onNodeWithText(title, useUnmergedTree = true).performTouchInput {
                    click(layout.getBoundingBox(index).center)
                }
            }
        }
        val expected = listOf<Key>(ForumKey("千早爱音抗压"), ForumKey("千早爱音抗压"), ForumKey("mygo千早爱音抗压"), ForumKey("mygo千早爱音抗压"))
        assertEquals(expected, opened)
        for (index in listOf(title.indexOf('/'), title.lastIndex)) {
            composeRule.onNodeWithText(title, useUnmergedTree = true).performTouchInput {
                click(layout.getBoundingBox(index).center)
            }
        }
        assertEquals(expected, opened)
    }

    @Test
    fun `a profile without the forum list keeps its original moderator description`() {
        val title = "旧版吧主说明"
        show(UserProfile(7, "name", "", "", bazhuTitle = title))
        composeRule.onNodeWithText(title, useUnmergedTree = true).assertIsDisplayed()
        assertTrue(layout(title).layoutInput.text.getLinkAnnotations(0, title.length).isEmpty())
    }
}
