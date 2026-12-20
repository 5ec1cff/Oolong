package oolong.client.ui.thread

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.SuccessResult
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import oolong.client.model.PostContent
import oolong.client.model.SubPost
import oolong.client.model.TextSpan
import oolong.client.testing.LegacyAppRule
import oolong.client.testing.ScreenshotFrame
import oolong.client.ui.designsystem.ContextMenuItem
import oolong.client.ui.designsystem.ContextMenus
import oolong.client.ui.designsystem.LocalContextMenus
import oolong.client.ui.photoview.LocalPhotoViewer
import oolong.client.ui.photoview.PhotoViewer
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "+w393dp-h851dp-xxhdpi")
class SubPostImagePreviewTest {
    @get:Rule
    val legacyApp = LegacyAppRule()

    @get:Rule
    val composeRule = createComposeRule()

    private val viewer = PhotoViewer()
    private val menus = ContextMenus()
    private var openedReplies = 0

    @Before
    fun loadImages() = SubPostImagePreviewData.installImages()

    private fun show(reply: SubPost, previews: Boolean = true, classic: Boolean = false) {
        val replyMenu = { listOf(ContextMenuItem(null, "回复评论") { openedReplies++ }) }
        composeRule.setContent {
            ScreenshotFrame {
                CompositionLocalProvider(LocalPhotoViewer provides viewer, LocalContextMenus provides menus) {
                    Column(Modifier.width(320.dp).verticalScroll(rememberScrollState())) {
                        if (classic) {
                            ClassicSubPostLine(
                                reply, isLz = false,
                                photoViewData = { SubPostImagePreviewData.photos(reply, it) },
                                onClick = { openedReplies++ }, menuItems = replyMenu,
                            )
                        } else {
                            SubPostLine(
                                reply, isLz = false, onClick = { openedReplies++ }, menuItems = replyMenu, onAgree = {},
                                imagePreviews = previews,
                                photoViewData = { image ->
                                    if (previews) SubPostImagePreviewData.photos(reply, image)
                                    else replyPhotoViewData(RuntimeEnvironment.getApplication(), ThreadPreviewData.post(2), reply, image)
                                },
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun `a timeline picture has separate picture and reply menus`() = checkPictureMenu(classic = false)

    @Test
    fun `a classic picture has separate picture and reply menus`() = checkPictureMenu(classic = true)

    private fun checkPictureMenu(classic: Boolean) {
        show(SubPostImagePreviewData.reply(2), classic = classic)
        composeRule.onAllNodesWithContentDescription("图片", useUnmergedTree = true)[1].performTouchInput { longClick() }
        composeRule.runOnIdle {
            val request = assertNotNull(menus.request)
            val items = request.items
            assertEquals(listOf("下载图片", "分享图片", "复制链接", "回复评论"), items.map { it.label })
            assertEquals(3, request.postStart)
            assertEquals(null, viewer.opening)
            assertEquals(0, openedReplies)
            items.last().onClick()
            assertEquals(1, openedReplies)
        }
    }

    @Test
    fun `a single image keeps a quarter slot and four images share one row with gaps`() {
        val reply = mutableStateOf(SubPostImagePreviewData.reply(1))
        composeRule.setContent {
            ScreenshotFrame {
                Column(Modifier.width(320.dp)) {
                    SubPostLine(
                        reply.value, isLz = false, onClick = {}, menuItems = { emptyList() }, onAgree = {}, imagePreviews = true,
                        photoViewData = { null },
                    )
                }
            }
        }
        val single = composeRule.onAllNodesWithContentDescription("图片", useUnmergedTree = true)[0].fetchSemanticsNode().boundsInRoot
        val gap = with(composeRule.density) { 4.dp.toPx() }
        val expected = with(composeRule.density) { (320.dp - 22.dp - 8.dp - 12.dp).toPx() / 4 }
        assertTrue(abs(single.width - expected) <= 1f)
        assertEquals(single.width, single.height)

        composeRule.runOnIdle { reply.value = SubPostImagePreviewData.reply(4) }
        val nodes = composeRule.onAllNodesWithContentDescription("图片", useUnmergedTree = true).assertCountEquals(4)
        val bounds = (0..3).map { nodes[it].fetchSemanticsNode().boundsInRoot }
        bounds.forEach {
            assertTrue(abs(single.width - it.width) <= 1f)
            assertEquals(it.width, it.height)
            assertEquals(bounds.first().top, it.top)
        }
        bounds.zipWithNext().forEach { (left, right) -> assertTrue(abs(right.left - left.right - gap) <= 1f) }
        composeRule.onNodeWithText("+0").assertDoesNotExist()
    }

    @Test
    fun `the overflow badge is on the fourth image and opens all pictures without opening the reply`() {
        val reply = SubPostImagePreviewData.reply(7)
        show(reply)
        val images = composeRule.onAllNodesWithContentDescription("图片", useUnmergedTree = true).assertCountEquals(4)
        val first = images[0].fetchSemanticsNode().boundsInRoot
        val last = images[3].fetchSemanticsNode().boundsInRoot
        val badge = composeRule.onNodeWithText("+3", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val before = composeRule.onNodeWithText(SubPostImagePreviewData.Before, substring = true, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val after = composeRule.onNodeWithText(SubPostImagePreviewData.After, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue(before.bottom <= first.top)
        assertTrue(after.top >= first.bottom)
        assertTrue(badge.left >= last.left && badge.right <= last.right)
        assertTrue(badge.top >= last.top && badge.bottom <= last.bottom)
        assertTrue(badge.center.x > last.center.x && badge.center.y > last.center.y)

        images[3].performTouchInput { click() }
        val opening = assertNotNull(viewer.opening)
        assertEquals(3, opening.data.index)
        assertEquals(7, opening.data.picItems.size)
        assertEquals((1..7).map { it.toString() }, opening.data.picItems.map { it.picId })
        assertEquals(0, openedReplies)
        composeRule.onNodeWithText(SubPostImagePreviewData.After, useUnmergedTree = true).performTouchInput { click() }
        assertEquals(1, openedReplies)
    }

    @Test
    fun `classic previews center crop both wide and tall pictures`() {
        show(SubPostImagePreviewData.reply(2), classic = true)
        composeRule.waitUntil { SubPostImagePreviewData.loaded.containsAll(listOf(1, 2)) }
        composeRule.waitForIdle()
        val images = composeRule.onAllNodesWithContentDescription("图片", useUnmergedTree = true).assertCountEquals(2)
        repeat(2) { index ->
            val pixels = images[index].captureToImage().toPixelMap()
            for ((x, y) in listOf(0.2f to 0.5f, 0.8f to 0.5f, 0.5f to 0.2f, 0.5f to 0.8f)) {
                assertEquals(SubPostImagePreviewData.colors[index], pixels[(pixels.width * x).toInt(), (pixels.height * y).toInt()].toArgb())
            }
        }
    }

    @Test
    fun `the opened reply keeps every image at its original shape and its original viewer behavior`() {
        show(SubPostImagePreviewData.reply(7), previews = false)
        composeRule.waitForIdle()
        assertEquals((1..7).map { it.toString() }.toSet(), (1..7).map { it.toString() }.filter { viewer.thumbnail(it) != null }.toSet())
        val first = assertNotNull(viewer.thumbnail("1")).bounds
        assertTrue(abs(first.width / first.height - 3f) < 0.05f)
        val second = assertNotNull(viewer.thumbnail("2")).bounds
        assertTrue(second.top > first.top)
        composeRule.onNodeWithText("+3").assertDoesNotExist()
    }

    @Test
    fun `interleaved text keeps its paragraphs after the single image row`() {
        val original = SubPostImagePreviewData.reply(2)
        val reply = original.copy(
            content = persistentListOf(
                original.content[0], original.content[1],
                PostContent.Text(persistentListOf(TextSpan.Plain("夹在图片中间的文字"))),
                original.content[2], original.content[3],
            )
        )
        show(reply)
        val images = composeRule.onAllNodesWithContentDescription("图片", useUnmergedTree = true).assertCountEquals(2)
        val first = images[0].fetchSemanticsNode().boundsInRoot
        assertEquals(first.top, images[1].fetchSemanticsNode().boundsInRoot.top)
        val text = composeRule.onNodeWithText("夹在图片中间的文字\n${SubPostImagePreviewData.After}", useUnmergedTree = true)
        assertTrue(text.fetchSemanticsNode().boundsInRoot.top >= first.bottom)
    }

    @Test
    fun `newlines between pictures do not add blank rows below the preview`() {
        fun reply(count: Int): SubPost {
            val original = SubPostImagePreviewData.reply(count)
            return original.copy(
                content = buildList {
                    add(original.content.first())
                    original.content.filterIsInstance<PostContent.Image>().forEach { image ->
                        add(image)
                        add(PostContent.Text(persistentListOf(TextSpan.Plain("\n"))))
                    }
                }.toImmutableList()
            )
        }
        val current = mutableStateOf(reply(1))
        composeRule.setContent {
            ScreenshotFrame {
                Column(Modifier.width(320.dp)) {
                    SubPostLine(
                        current.value, isLz = false, onClick = {}, menuItems = { emptyList() }, onAgree = {}, imagePreviews = true,
                    )
                }
            }
        }
        fun gap(): Float {
            val image = composeRule.onAllNodesWithContentDescription("图片", useUnmergedTree = true)[0].fetchSemanticsNode().boundsInRoot
            val time = composeRule.onNodeWithText("2023年11月15日", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            return time.top - image.bottom
        }
        val single = gap()
        for (count in listOf(2, 3, 4, 7)) {
            composeRule.runOnIdle { current.value = reply(count) }
            assertTrue(abs(single - gap()) <= 1f, "Image count: $count")
        }
    }

    @Test
    fun `picture separators are removed while paragraphs within actual text are kept`() {
        val original = SubPostImagePreviewData.reply(3)
        val reply = original.copy(
            content = buildList {
                add(original.content.first())
                original.content.filterIsInstance<PostContent.Image>().forEach { image ->
                    add(image)
                    add(PostContent.Text(persistentListOf(TextSpan.Plain("\n"))))
                }
                add(PostContent.Text(persistentListOf(TextSpan.Plain("\n第一段\n\n第二段\n"))))
            }.toImmutableList()
        )
        show(reply)
        val tail = composeRule.onNodeWithText("第一段\n\n第二段", useUnmergedTree = true)
        val image = composeRule.onAllNodesWithContentDescription("图片", useUnmergedTree = true)[0].fetchSemanticsNode().boundsInRoot
        assertTrue(tail.fetchSemanticsNode().boundsInRoot.top >= image.bottom)
    }
}

internal object SubPostImagePreviewData {
    const val Before = "图片前面的文字"
    const val After = "图片后面的文字"
    val colors = listOf(0xFF6BB7D6.toInt(), 0xFFF0C36A.toInt(), 0xFF89C9A3.toInt(), 0xFFD9A0BA.toInt())
    val loaded: MutableSet<Int> = ConcurrentHashMap.newKeySet()

    fun reply(count: Int): SubPost = SubPost(
        id = 201,
        author = ThreadPreviewData.lz,
        content = buildList {
            add(PostContent.Text(persistentListOf(TextSpan.Plain(Before))))
            repeat(count) { index ->
                val id = index + 1
                val (width, height) = dimensions(id)
                val url = "https://example.com/reply-$id.png"
                add(PostContent.Image(id.toString(), persistentListOf(url), url, width, height, false, 0))
            }
            if (count > 0) add(PostContent.Text(persistentListOf(TextSpan.Plain(After))))
        }.toImmutableList(),
        time = 1_700_000_000,
    )

    fun photos(reply: SubPost, image: PostContent.Image) = replyPhotoViewData(
        RuntimeEnvironment.getApplication(), ThreadPreviewData.post(2), reply, image,
    )

    private fun dimensions(id: Int): Pair<Int, Int> = when (id % 3) {
        1 -> 120 to 40
        2 -> 40 to 120
        else -> 40 to 40
    }

    fun installImages() {
        loaded.clear()
        SingletonImageLoader.setUnsafe(
            ImageLoader.Builder(RuntimeEnvironment.getApplication())
                .components {
                    add(Interceptor { chain ->
                        val id = chain.request.data.toString().substringAfter("reply-", "").substringBefore('.').toIntOrNull()
                        if (id == null) {
                            ErrorResult(null, chain.request, IllegalArgumentException("No test picture"))
                        } else {
                            val (width, height) = dimensions(id)
                            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                            val canvas = Canvas(bitmap)
                            canvas.drawColor(0xFFBE4B4B.toInt())
                            val paint = Paint().apply { color = colors[(id - 1) % colors.size] }
                            val side = minOf(width, height).toFloat()
                            val left = (width - side) / 2
                            val top = (height - side) / 2
                            canvas.drawRect(left, top, left + side, top + side, paint)
                            loaded += id
                            SuccessResult(bitmap.asImage(), chain.request, DataSource.MEMORY_CACHE)
                        }
                    })
                }
                .build()
        )
    }
}
