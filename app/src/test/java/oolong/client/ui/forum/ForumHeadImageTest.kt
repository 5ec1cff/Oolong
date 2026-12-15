package oolong.client.ui.forum

import android.graphics.Bitmap
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.SuccessResult
import coil3.request.crossfade
import kotlinx.coroutines.CompletableDeferred
import oolong.client.R
import oolong.client.testing.LegacyAppRule
import oolong.client.testing.ScreenshotFrame
import oolong.client.ui.photoview.LocalPhotoViewer
import oolong.client.ui.photoview.PhotoViewer
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "+w393dp-h851dp-xxhdpi")
class ForumHeadImageTest {
    @get:Rule
    val legacyApp = LegacyAppRule()

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `the header image fills the width behind forum details and opens from its exposed area`() {
        val url = "https://example.com/forum-head.jpg"
        val viewer = PhotoViewer()
        val events = mutableListOf<ForumEvent>()
        lateinit var host: View
        val state = mutableStateOf(ForumPreviewData.loaded.copy(forum = ForumPreviewData.loaded.forum!!.copy(headImage = url)))
        composeRule.setContent {
            val view = LocalView.current
            SideEffect { host = view }
            ScreenshotFrame {
                CompositionLocalProvider(LocalPhotoViewer provides viewer) {
                    ForumScreen(state.value, onEvent = { events += it })
                }
            }
        }
        composeRule.runOnIdle { insetStatusBar(host) }

        val image = composeRule.onNodeWithContentDescription(composeRule.activity.getString(R.string.desc_forum_head))
        val bounds = image.fetchSemanticsNode().boundsInRoot
        val page = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
        assertEquals(page.left, bounds.left)
        assertEquals(page.right, bounds.right)
        assertEquals(page.top, bounds.top)
        val tabsTop = composeRule.onNodeWithText("最新").fetchSemanticsNode().boundsInRoot.top
        assertTrue(bounds.bottom < tabsTop)
        val level = composeRule.onNodeWithText("七级")
        val infoBounds = level.fetchSemanticsNode().boundsInRoot
        assertTrue(infoBounds.top > bounds.top && infoBounds.bottom < bounds.bottom)
        composeRule.runOnIdle { events.clear() }
        level.performClick()
        assertEquals(listOf<ForumEvent>(ForumEvent.OpenLevels), events)
        image.performTouchInput { click(Offset(4.dp.toPx(), height - 8.dp.toPx())) }
        val opening = assertNotNull(viewer.opening)
        val photo = opening.data.picItems.single()
        assertEquals(url, photo.url)
        // The picture viewer saves originUrl.
        assertEquals(url, photo.originUrl)
        assertNotNull(opening.from)
        assertTrue(opening.fadeAtThumbnail)
        assertTrue(assertNotNull(viewer.thumbnail(photo.picId)).fadeAtThumbnail)
        composeRule.runOnIdle { state.value = ForumPreviewData.loaded }
        assertEquals(tabsTop, composeRule.onNodeWithText("最新").fetchSemanticsNode().boundsInRoot.top)
        assertEquals(infoBounds.top, composeRule.onNodeWithText("七级").fetchSemanticsNode().boundsInRoot.top)
    }

    @Test
    fun `a delayed first load fills the status bar and header below the mask and avatar tint`() {
        val url = "https://example.com/cold-head.jpg"
        val avatar = "https://example.com/green-avatar.jpg"
        val ready = CompletableDeferred<Unit>()
        val picture = Bitmap.createBitmap(640, 160, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF3699CE.toInt()) }
        val green = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF19AA55.toInt()) }
        SingletonImageLoader.setUnsafe(
            ImageLoader.Builder(RuntimeEnvironment.getApplication())
                .crossfade(120)
                .components {
                    add(Interceptor { chain ->
                        when (chain.request.data) {
                            url -> {
                                ready.await()
                                SuccessResult(picture.asImage(), chain.request, DataSource.NETWORK)
                            }
                            avatar -> SuccessResult(green.asImage(), chain.request, DataSource.MEMORY_CACHE)
                            else -> ErrorResult(null, chain.request, IllegalArgumentException("No test picture"))
                        }
                    })
                }.build(),
        )
        lateinit var host: View
        val state = ForumPreviewData.loaded.copy(forum = ForumPreviewData.loaded.forum!!.copy(headImage = url, avatar = avatar))
        composeRule.setContent {
            val view = LocalView.current
            SideEffect { host = view }
            ScreenshotFrame { ForumScreen(state, onEvent = {}) }
        }
        composeRule.runOnIdle { insetStatusBar(host) }
        // Wait for the avatar tint while the header picture is still loading.
        composeRule.waitUntil(5_000) {
            val pixel = composeRule.onRoot().captureToImage().toPixelMap()[5, 5]
            pixel.green > pixel.red + 0.02f
        }
        val before = composeRule.onRoot().captureToImage().toPixelMap()[5, 5]
        ready.complete(Unit)
        composeRule.waitUntil(5_000) {
            val pixel = composeRule.onRoot().captureToImage().toPixelMap()[5, 5]
            pixel.blue - pixel.red > before.blue - before.red + 0.03f
        }
        val pixels = composeRule.onRoot().captureToImage().toPixelMap()
        val status = pixels[5, 5]
        assertTrue(status.red > 0.5f, "The theme mask also covers the status bar")
        assertTrue(status.green > status.blue, "The green avatar tint is above the blue picture")
        val image = composeRule.onNodeWithContentDescription(composeRule.activity.getString(R.string.desc_forum_head)).fetchSemanticsNode().boundsInRoot
        val bottom = pixels[5, image.bottom.toInt() - 8]
        assertTrue(bottom.blue > bottom.red, "The picture reaches the bottom of the forum details")
    }

    @Test
    fun `a forum without a header image keeps its existing layout`() {
        composeRule.setContent {
            ScreenshotFrame { ForumScreen(ForumPreviewData.loaded, onEvent = {}) }
        }
        composeRule.onNodeWithContentDescription(composeRule.activity.getString(R.string.desc_forum_head)).assertDoesNotExist()
    }

    private fun insetStatusBar(host: View) {
        ViewCompat.dispatchApplyWindowInsets(
            host,
            WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 72, 0, 0))
                .setVisible(WindowInsetsCompat.Type.statusBars(), true)
                .build(),
        )
    }
}
