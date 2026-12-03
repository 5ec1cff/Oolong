package oolong.client.ui.subposts

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import oolong.client.model.PostContent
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
import kotlin.test.assertNotNull

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "+w393dp-h851dp-xxhdpi")
class SubPostGalleryTest {
    @get:Rule
    val legacyApp = LegacyAppRule()

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `each picture opens all pictures of its own reply at the tapped position`() {
        val sample = SubPostsPreviewData.loaded
        val images = (1..3).map { index ->
            val url = "https://example.com/reply-$index.jpg"
            PostContent.Image("reply-$index", persistentListOf(url), url, 120, 80, true, index * 100)
        }
        val reply = sample.subPosts.items.first().subPost.copy(content = images.toImmutableList())
        val floorImage = images.first().copy(id = "floor-picture")
        val otherReply = reply.copy(id = reply.id + 1, content = persistentListOf(floorImage.copy(id = "other-reply-picture")))
        val post = sample.post!!.copy(content = persistentListOf(floorImage), subPosts = persistentListOf(reply, otherReply))
        val viewer = PhotoViewer()
        var rootOrigin = Offset.Zero
        val events = mutableListOf<SubPostsEvent>()
        composeRule.setContent {
            ScreenshotFrame {
                CompositionLocalProvider(LocalPhotoViewer provides viewer) {
                    Box(Modifier.fillMaxSize().onGloballyPositioned { rootOrigin = it.positionInWindow() }) {
                        SubPostReply(
                            post = post,
                            item = SubPostItem(reply),
                            threadAuthorId = sample.threadAuthorId,
                            canDelete = false,
                            hideReply = false,
                            last = true,
                            onEvent = { events += it },
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        images.forEachIndexed { index, image ->
            val bounds = assertNotNull(viewer.thumbnails[image.id]).bounds
            composeRule.onRoot().performTouchInput { click(bounds.center - rootOrigin) }
            val data = assertNotNull(viewer.opening).data
            assertEquals(index, data.index)
            assertEquals(images.map { it.id }, data.picItems.map { it.picId })
            assertEquals(listOf(1, 2, 3), data.picItems.map { it.picIndex })
            assertEquals(images.map { it.originUrl }, data.picItems.map { it.originUrl })
            assertEquals(images.map { it.originSize }, data.picItems.map { it.originSize })
            assertEquals(listOf(post.id, post.id, post.id), data.picItems.map { it.postId })
        }
        assertEquals(emptyList(), events)
    }
}
