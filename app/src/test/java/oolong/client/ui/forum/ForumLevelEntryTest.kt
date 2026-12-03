package oolong.client.ui.forum

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material.MaterialTheme
import androidx.compose.material.ProvideTextStyle
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import oolong.client.navigation.ForumLevelsKey
import oolong.client.navigation.ForumMemberSheetKey
import oolong.client.navigation.Navigator
import oolong.client.testing.LegacyAppRule
import oolong.client.testing.ScreenshotFrame
import oolong.client.ui.thread.UserNameText
import oolong.client.ui.user.member.ForumMemberSheet
import oolong.client.ui.user.member.ForumMemberState
import oolong.client.ui.user.member.ForumMemberViewModel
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
class ForumLevelEntryTest {
    @get:Rule
    val legacyApp = LegacyAppRule()

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `an unfollowed forum offers its titles`() = openUnfollowedTitles(loggedIn = true)

    @Test
    fun `a guest can open the forum titles`() = openUnfollowedTitles(loggedIn = false)

    private fun openUnfollowedTitles(loggedIn: Boolean) {
        val events = mutableListOf<ForumEvent>()
        composeRule.setContent {
            ScreenshotFrame {
                ForumScreen(ForumPreviewData.notFollowed.copy(loggedIn = loggedIn), onEvent = { events += it })
            }
        }
        composeRule.runOnIdle { events.clear() }
        composeRule.onNodeWithText("查看本吧头衔").performClick()
        assertEquals(listOf<ForumEvent>(ForumEvent.OpenLevels), events)
    }

    @Test
    fun `the followed forum's level still opens its titles`() {
        val events = mutableListOf<ForumEvent>()
        composeRule.setContent {
            ScreenshotFrame { ForumScreen(ForumPreviewData.loaded, onEvent = { events += it }) }
        }
        composeRule.runOnIdle { events.clear() }
        composeRule.onNodeWithText("七级").performClick()
        assertEquals(listOf<ForumEvent>(ForumEvent.OpenLevels), events)
    }

    @Test
    fun `a wrapped badge opens the member while the name still opens the user`() {
        var membersOpened = 0
        var usersOpened = 0
        val name = "这是一个长用户名"
        val text = "$name 12 荣耀元老"
        composeRule.setContent {
            ScreenshotFrame {
                Box(Modifier.width(130.dp)) {
                    ProvideTextStyle(MaterialTheme.typography.subtitle1) {
                        UserNameText(
                            userName = AnnotatedString(name),
                            userLevel = 12,
                            userLevelName = "荣耀元老",
                            onOpenLevel = { membersOpened++ },
                            modifier = Modifier.clickable { usersOpened++ },
                        )
                    }
                }
            }
        }
        val layouts = mutableListOf<TextLayoutResult>()
        val node = composeRule.onNodeWithText(text, useUnmergedTree = true)
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        val badge = layout.placeholderRects.single()!!
        node.performTouchInput { click(badge.center) }
        assertEquals(1, membersOpened)
        assertEquals(0, usersOpened)
        node.performTouchInput { click(layout.getBoundingBox(0).center) }
        assertEquals(1, membersOpened)
        assertEquals(1, usersOpened)
    }

    @Test
    fun `the member sheet opens this forum's titles while details are loading`() {
        val key = ForumMemberSheetKey(uid = 7, name = "用户", portrait = "", level = 12, forumId = 52, forumName = "测试")
        val navigator = mockk<Navigator>(relaxed = true)
        val model = mockk<ForumMemberViewModel>(relaxed = true)
        every { model.state } returns MutableStateFlow(ForumMemberState(key.name, key.portrait, key.forumName, key.level))
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            ScreenshotFrame { ForumMemberSheet(key, navigator, model) }
        }
        composeRule.mainClock.advanceTimeBy(32)
        composeRule.onNodeWithText("本吧头衔说明").performClick()
        verify(exactly = 1) { navigator.navigate(ForumLevelsKey(52)) }
    }
}
