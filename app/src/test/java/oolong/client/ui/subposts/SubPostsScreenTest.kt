package oolong.client.ui.subposts

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import oolong.client.data.settings.SettingKeys
import oolong.client.data.settings.Settings
import oolong.client.model.PostContent
import oolong.client.model.TextSpan
import oolong.client.testing.LegacyAppRule
import oolong.client.testing.ScreenshotFrame
import oolong.client.ui.components.PostCopyAction
import oolong.client.ui.designsystem.ContextMenuHost
import oolong.client.ui.thread.scrollOnceShown
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "+w393dp-h851dp-xxhdpi")
class SubPostsScreenTest {
    @get:Rule
    val legacyApp = LegacyAppRule()

    @get:Rule
    val composeRule = createComposeRule()

    private val loaded = SubPostsPreviewData.loaded.let { it.copy(subPosts = it.subPosts.copy(hasMore = false)) }

    @Before
    fun resetCopyAction() = runBlocking {
        Settings.of(RuntimeEnvironment.getApplication()).save(SettingKeys.DefaultPostCopyAction, PostCopyAction.Select.name)
    }

    private fun longPressLink() {
        val node = composeRule.onNodeWithText("链接文字", substring = true, useUnmergedTree = true)
        val layouts = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        val index = layout.layoutInput.text.indexOf("链接文字")
        node.performTouchInput { longClick(layout.getBoundingBox(index).center) }
    }

    @Test
    fun `a link menu separates the web link from the floor link`() {
        val events = mutableListOf<SubPostsEvent>()
        val text = PostContent.Text(persistentListOf(TextSpan.Link("链接文字", "https://example.com")))
        val state = loaded.copy(post = loaded.post!!.copy(content = persistentListOf(text)))
        composeRule.setContent { ScreenshotFrame { ContextMenuHost { SubPostsScreen(state = state, onEvent = { events += it }) } } }

        longPressLink()
        val links = composeRule.onAllNodesWithText("复制链接").assertCountEquals(2)
        val open = composeRule.onNodeWithText("打开链接").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val copy = composeRule.onNodeWithText("选择复制").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(links[0].fetchSemanticsNode().boundsInRoot.bottom <= open.top)
        assertTrue(open.bottom < copy.top)
        assertTrue(copy.bottom <= links[1].fetchSemanticsNode().boundsInRoot.top)
        links[1].performTouchInput { click() }
        assertEquals(listOf<SubPostsEvent>(SubPostsEvent.CopyLink(77)), events)
    }

    @Test
    fun `a link in a reply keeps the copy submenu for that reply`() {
        val events = mutableListOf<SubPostsEvent>()
        val text = PostContent.Text(persistentListOf(TextSpan.Link("链接文字", "https://example.com")))
        val reply = loaded.subPosts.items.first().subPost.copy(content = persistentListOf(text))
        val state = loaded.copy(subPosts = loaded.subPosts.copy(items = persistentListOf(SubPostItem(reply))))
        composeRule.setContent { ScreenshotFrame { ContextMenuHost { SubPostsScreen(state = state, onEvent = { events += it }) } } }

        longPressLink()
        composeRule.onNodeWithText("打开链接").assertIsDisplayed()
        composeRule.onNodeWithText("选择复制").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("更多操作：选择复制").performTouchInput { click() }
        composeRule.onNodeWithText("全文+链接复制").performClick()
        assertEquals(listOf<SubPostsEvent>(SubPostsEvent.Copy(loaded.post!!, reply, PostCopyAction.FullWithLink)), events)
    }

    @Test
    fun `a voice menu keeps save above the floor actions`() {
        val events = mutableListOf<SubPostsEvent>()
        val state = loaded.copy(post = loaded.post!!.copy(content = persistentListOf(PostContent.Voice("test", 23_000))))
        composeRule.setContent { ScreenshotFrame { ContextMenuHost { SubPostsScreen(state = state, onEvent = { events += it }) } } }

        composeRule.onNodeWithText("0:23").performTouchInput { longClick() }
        val save = composeRule.onNodeWithText("保存语音").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(save.bottom < composeRule.onNodeWithText("选择复制").fetchSemanticsNode().boundsInRoot.top)
        composeRule.onNodeWithText("复制链接").performClick()
        assertEquals(listOf<SubPostsEvent>(SubPostsEvent.CopyLink(77)), events)
    }

    @Test
    fun `the floor menu copies a link to the floor`() {
        val events = mutableListOf<SubPostsEvent>()
        composeRule.setContent { ScreenshotFrame { ContextMenuHost { SubPostsScreen(state = loaded, onEvent = { events += it }) } } }

        composeRule.onNodeWithText("这一楼的内容").performTouchInput { longClick() }
        composeRule.onNodeWithText("复制链接").performClick()

        assertEquals(listOf<SubPostsEvent>(SubPostsEvent.CopyLink(77)), events)
    }

    @Test
    fun `the comment menu copies a link with both floor and comment ids`() {
        val events = mutableListOf<SubPostsEvent>()
        composeRule.setContent { ScreenshotFrame { ContextMenuHost { SubPostsScreen(state = loaded, onEvent = { events += it }) } } }

        composeRule.onNodeWithText("楼主的楼中楼回复", substring = true).performTouchInput { longClick() }
        composeRule.onNodeWithText("复制链接").performClick()

        assertEquals(listOf<SubPostsEvent>(SubPostsEvent.CopyLink(77, 201)), events)
    }

    @Test
    fun `the copy submenu offers full text actions while copy link stays outside`() {
        val events = mutableListOf<SubPostsEvent>()
        composeRule.setContent { ScreenshotFrame { ContextMenuHost { SubPostsScreen(state = loaded, onEvent = { events += it }) } } }

        composeRule.onNodeWithText("这一楼的内容").performTouchInput { longClick() }
        composeRule.onNodeWithText("复制链接").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("更多操作：选择复制").performTouchInput { click() }
        composeRule.onAllNodesWithText("复制链接").assertCountEquals(1)
        composeRule.onNodeWithText("全文+链接复制").performClick()

        assertEquals(listOf<SubPostsEvent>(SubPostsEvent.Copy(loaded.post!!, action = PostCopyAction.FullWithLink)), events)
    }

    @Test
    fun `tapping the default copy label runs it without expanding the submenu`() {
        val events = mutableListOf<SubPostsEvent>()
        composeRule.setContent { ScreenshotFrame { ContextMenuHost { SubPostsScreen(state = loaded, onEvent = { events += it }) } } }

        composeRule.onNodeWithText("这一楼的内容").performTouchInput { longClick() }
        composeRule.onNodeWithText("选择复制").performTouchInput { click() }

        assertEquals(listOf<SubPostsEvent>(SubPostsEvent.Copy(loaded.post!!, action = PostCopyAction.Select)), events)
    }

    @Test
    fun `the copy label and its action follow the stored default`() {
        runBlocking { Settings.of(RuntimeEnvironment.getApplication()).save(SettingKeys.DefaultPostCopyAction, PostCopyAction.Full.name) }
        val events = mutableListOf<SubPostsEvent>()
        composeRule.setContent { ScreenshotFrame { ContextMenuHost { SubPostsScreen(state = loaded, onEvent = { events += it }) } } }

        composeRule.onNodeWithText("楼主的楼中楼回复", substring = true).performTouchInput { longClick() }
        composeRule.onNodeWithText("复制全文").performTouchInput { click() }

        assertEquals(listOf<SubPostsEvent>(SubPostsEvent.Copy(loaded.post!!, loaded.subPosts.items.first().subPost, PostCopyAction.Full)), events)
    }

    @Test
    fun `a comment jump waits for the page and list to show the target`() {
        val states = MutableStateFlow(SubPostsPreviewData.loading)
        val scrolled = AtomicBoolean(false)
        val started = AtomicBoolean(false)
        val sample = SubPostsPreviewData.loaded
        val replies = (1L..40L).map { id ->
            SubPostItem(
                sample.subPosts.items.first().subPost.copy(
                    id = id,
                    content = persistentListOf(PostContent.Text(persistentListOf(TextSpan.Plain("回复 $id")))),
                )
            )
        }.toImmutableList()

        composeRule.setContent {
            ScreenshotFrame {
                val state by states.collectAsState()
                val listState = rememberLazyListState()
                LaunchedEffect(Unit) {
                    started.set(true)
                    scrolled.set(listState.scrollOnceShown(states) { it.indexOfSubPost(30) })
                }
                if (state.post != null) SubPostsScreen(state = state, onEvent = {}, listState = listState)
            }
        }
        composeRule.runOnIdle {
            assertTrue(started.get())
            states.value = sample.copy(subPosts = sample.subPosts.copy(items = replies, hasPrevious = true, hasMore = false))
        }
        composeRule.waitUntil(timeoutMillis = 5_000) { scrolled.get() }
        composeRule.onNodeWithText("回复 30", substring = true).assertIsDisplayed()
    }
}
