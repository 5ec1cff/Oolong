package oolong.client.ui.thread

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import kotlinx.collections.immutable.persistentListOf
import oolong.client.model.PostContent
import oolong.client.testing.LegacyAppRule
import oolong.client.testing.ScreenshotFrame
import oolong.client.ui.designsystem.ContextMenus
import oolong.client.ui.designsystem.LocalContextMenus
import oolong.client.ui.photoview.LocalPhotoViewer
import oolong.client.ui.photoview.PhotoViewer
import oolong.client.ui.subposts.SubPostItem
import oolong.client.ui.subposts.SubPostsPreviewData
import oolong.client.ui.subposts.SubPostsScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "+w393dp-h851dp-xxhdpi")
class PostPictureMenuTest {
    @get:Rule
    val legacyApp = LegacyAppRule()

    @get:Rule
    val composeRule = createComposeRule()

    private val menus = ContextMenus()
    private val viewer = PhotoViewer()

    private fun show(sticker: Boolean) {
        SubPostImagePreviewData.installImages()
        val sample = ThreadPreviewData.loaded
        val first = sample.firstPost!!
        val image = SubPostImagePreviewData.reply(1).content.filterIsInstance<PostContent.Image>().single()
        val post = first.copy(content = persistentListOf(first.content.first(), image.copy(sticker = sticker)))
        composeRule.setContent {
            ScreenshotFrame {
                CompositionLocalProvider(LocalContextMenus provides menus, LocalPhotoViewer provides viewer) {
                    ThreadScreen(state = sample.copy(firstPost = post), onEvent = {})
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun `even one picture offers save all between copy link and store only on the post`() {
        show(sticker = false)
        val center = assertNotNull(viewer.thumbnail("1")).bounds.center
        composeRule.onRoot().performTouchInput { longClick(center) }
        val request = assertNotNull(menus.request)
        val labels = request.items.map { it.label }
        val split = assertNotNull(request.postStart)
        assertEquals(listOf("下载图片", "分享图片", "复制链接"), labels.take(split))
        val post = labels.drop(split)
        val index = post.indexOf("复制链接")
        assertEquals(listOf("复制链接", "保存所有图片", "收藏到此楼"), post.drop(index).take(3))
    }

    @Test
    fun `text and a sticker do not offer save all`() {
        show(sticker = true)
        composeRule.onNodeWithText("这是一楼的正文。").performTouchInput { longClick() }
        assertFalse(assertNotNull(menus.request).items.any { it.label == "保存所有图片" })
    }

    @Test
    fun `pictures in a reply offer save all only on that reply`() {
        SubPostImagePreviewData.installImages()
        val sample = SubPostsPreviewData.loaded
        val reply = SubPostItem(SubPostImagePreviewData.reply(2))
        val state = sample.copy(subPosts = sample.subPosts.copy(items = persistentListOf(reply), hasMore = false))
        composeRule.setContent {
            ScreenshotFrame {
                CompositionLocalProvider(LocalContextMenus provides menus) {
                    SubPostsScreen(state = state, onEvent = {})
                }
            }
        }
        composeRule.onNodeWithText("这一楼的内容").performTouchInput { longClick() }
        assertFalse(assertNotNull(menus.request).items.any { it.label == "保存所有图片" })
        composeRule.onNodeWithText(SubPostImagePreviewData.Before, substring = true, useUnmergedTree = true).performTouchInput { longClick() }
        val request = assertNotNull(menus.request)
        val labels = request.items.drop(assertNotNull(request.postStart)).map { it.label }
        assertEquals("保存所有图片", labels[labels.indexOf("复制链接") + 1])
    }
}
