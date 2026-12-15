package oolong.client.ui.forum.detail

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import kotlinx.collections.immutable.persistentListOf
import oolong.client.R
import oolong.client.arch.LoadStatus
import oolong.client.model.ForumTeamGroup
import oolong.client.model.ForumTeamMember
import oolong.client.testing.LegacyAppRule
import oolong.client.testing.ScreenshotFrame
import oolong.client.ui.photoview.LocalPhotoViewer
import oolong.client.ui.photoview.PhotoViewer
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "+w393dp-h851dp-xxhdpi")
class ForumDetailScreenTest {
    @get:Rule
    val legacyApp = LegacyAppRule()

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `the forum avatar opens in the picture viewer with its image available to save`() {
        val url = "https://example.com/forum-avatar.jpg"
        val viewer = PhotoViewer()
        composeRule.setContent {
            ScreenshotFrame {
                CompositionLocalProvider(LocalPhotoViewer provides viewer) {
                    ForumDetailScreen(
                        state = ForumDetailState(ForumDetailPreviewData.intro.copy(avatar = url), LoadStatus.Idle),
                        onBack = {}, onReload = {},
                    )
                }
            }
        }
        composeRule.onNodeWithContentDescription(composeRule.activity.getString(R.string.desc_user_avatar)).performClick()
        val opening = assertNotNull(viewer.opening)
        val image = opening.data.picItems.single()
        assertEquals(0, opening.data.index)
        assertEquals(url, image.url)
        // The viewer's save action downloads originUrl.
        assertEquals(url, image.originUrl)
        assertTrue(assertNotNull(opening.from).width > 0f)
        assertFalse(opening.fadeAtThumbnail)
        assertFalse(assertNotNull(viewer.thumbnail(image.picId)).fadeAtThumbnail)
    }

    @Test
    fun `a missing forum avatar has no picture to open`() {
        composeRule.setContent {
            ScreenshotFrame {
                ForumDetailScreen(
                    state = ForumDetailState(ForumDetailPreviewData.intro, LoadStatus.Idle),
                    onBack = {}, onReload = {},
                )
            }
        }
        composeRule.onNodeWithContentDescription(composeRule.activity.getString(R.string.desc_user_avatar)).assert(!hasClickAction())
    }

    @Test
    fun `team members have two columns and friend forums have one and both can be opened`() {
        val owner = ForumTeamMember(1, "吧主一", "owner1")
        val otherOwner = ForumTeamMember(2, "吧主二", "owner2")
        val thirdOwner = ForumTeamMember(3, "吧主三", "owner3")
        val intro = ForumDetailPreviewData.intro.copy(
            team = persistentListOf(ForumTeamGroup("manager", "吧主", persistentListOf(owner, otherOwner, thirdOwner))),
        )
        val openedMembers = mutableListOf<ForumTeamMember>()
        val openedForums = mutableListOf<String>()
        composeRule.setContent {
            ScreenshotFrame {
                ForumDetailScreen(
                    state = ForumDetailState(intro, LoadStatus.Idle),
                    onBack = {},
                    onReload = {},
                    onOpenMember = { openedMembers += it },
                    onOpenForum = { openedForums += it.name },
                )
            }
        }

        val left = composeRule.onNodeWithText(owner.name).performScrollTo().fetchSemanticsNode().boundsInRoot
        val right = composeRule.onNodeWithText(otherOwner.name).fetchSemanticsNode().boundsInRoot
        val next = composeRule.onNodeWithText(thirdOwner.name).fetchSemanticsNode().boundsInRoot
        assertEquals(left.top, right.top)
        assertTrue(left.right <= right.left)
        assertTrue(next.top > left.top)
        assertEquals(left.left, next.left)
        composeRule.onNodeWithText(thirdOwner.name).performScrollTo().performClick()
        assertEquals(listOf(thirdOwner), openedMembers)

        val firstFriend = composeRule.onNodeWithText("泰拉瑞亚吧").performScrollTo().fetchSemanticsNode().boundsInRoot
        val secondFriend = composeRule.onNodeWithText("我的世界吧").performScrollTo().fetchSemanticsNode().boundsInRoot
        assertEquals(firstFriend.left, secondFriend.left)
        composeRule.onNodeWithText("我的世界吧").performClick()
        assertEquals(listOf("我的世界"), openedForums)
    }

    @Test
    fun `broadcast editors and helpers can be opened and other roles use the App title`() {
        val broadcaster = ForumTeamMember(777, "浦重痕", "b")
        val helper = ForumTeamMember(888, "测试吧", "")
        val intro = ForumDetailPreviewData.intro.copy(
            team = persistentListOf(
                ForumTeamGroup("broadcast_admin", "广播小编", persistentListOf(broadcaster)),
                ForumTeamGroup("forum_helper", "吧主助手", persistentListOf(helper)),
                ForumTeamGroup("custom_role", "其他职位", persistentListOf(ForumTeamMember(999, "其他吧务", "p"))),
            ),
        )
        val opened = mutableListOf<Long>()
        composeRule.setContent {
            ScreenshotFrame {
                ForumDetailScreen(
                    state = ForumDetailState(intro, LoadStatus.Idle),
                    onBack = {},
                    onReload = {},
                    onOpenMember = { opened += it.id },
                )
            }
        }

        composeRule.onNodeWithText("广播小编").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(broadcaster.name).performScrollTo().performClick()
        composeRule.onNodeWithText("吧主助手").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(helper.name).performScrollTo().performClick()
        composeRule.onNodeWithText("其他职位").performScrollTo().assertIsDisplayed()
        assertEquals(listOf(777L, 888L), opened)
    }
}
