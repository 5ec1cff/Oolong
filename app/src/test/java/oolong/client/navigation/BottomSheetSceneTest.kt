package oolong.client.navigation

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope
import androidx.navigationevent.NavigationEvent
import kotlinx.coroutines.runBlocking
import oolong.client.navigation.transition.PageDisplay
import oolong.client.navigation.transition.PagePeek
import oolong.client.navigation.transition.PageTransition
import oolong.client.navigation.transition.PageTransitions
import oolong.client.navigation.transition.rememberPageScenes
import oolong.client.testing.LegacyAppRule
import oolong.client.testing.ScreenshotFrame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "+w393dp-h851dp-xxhdpi")
class BottomSheetSceneTest {
    @get:Rule
    val legacyApp = LegacyAppRule()

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val home = Page(MainKey)
    private val thread = Page(ThreadKey(1))
    private val first = SubPostsSheetKey(threadId = 1, postId = 11)
    private val second = SubPostsSheetKey(threadId = 1, postId = 22)
    private val stack = NavBackStack<NavKey>(home, thread)
    private val navigator = BackStackNavigator(stack)
    private val peek = PagePeek()
    private val keys get() = stack.map { it.key }
    private lateinit var listState: LazyListState

    private fun back() {
        navigator.navigateUp()
    }

    private fun open(key: Key) {
        navigator.forPage(thread).navigate(key)
    }

    private fun show(withList: Boolean = false, halfway: Boolean = false) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            ScreenshotFrame {
                BackHandler(enabled = stack.size > 1, onBack = ::back)
                val strategies = remember { listOf(BottomSheetSceneStrategy<NavKey>(::back), PageStrategy()) }
                val entries = rememberDecoratedNavEntries(stack.map { navKey ->
                    val page = navKey as Page
                    val sheet = page.key is SubPostsSheetKey
                    NavEntry<NavKey>(page, contentKey = page.id, metadata = if (sheet) BottomSheetSceneStrategy.bottomSheet(opensHalfway = halfway) else emptyMap()) {
                        if (sheet) {
                            if (withList) {
                                val state = rememberLazyListState()
                                SideEffect { listState = state }
                                LazyColumn(state = state, modifier = Modifier.fillMaxWidth().height(560.dp).bottomSheetScroll(state).testTag("sheet")) {
                                    items(50) {
                                        Text("Reply $it", Modifier.fillMaxWidth().height(60.dp).clickable {
                                            navigator.forPage(page).navigate(UserProfileKey(7))
                                        })
                                    }
                                }
                            } else {
                                Column(Modifier.fillMaxWidth().height(560.dp).verticalScroll(rememberScrollState()).testTag("sheet")) {
                                    Text(page.key.toString())
                                    Text("Open user", Modifier.clickable { navigator.forPage(page).navigate(UserProfileKey(7)) }.padding(16.dp))
                                    Text("Close", Modifier.clickable { navigator.forPage(page).navigateUp() }.padding(16.dp))
                                    repeat(40) { Text("Reply $it", Modifier.padding(8.dp)) }
                                }
                            }
                        } else {
                            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                Text(page.key.toString())
                                Text("Open first", Modifier.clickable { open(first) }.padding(16.dp))
                                Text("Open second", Modifier.clickable { open(second) }.padding(16.dp))
                            }
                        }
                    }
                }, listOf(rememberSaveableStateHolderNavEntryDecorator()))
                PageDisplay(scenes = rememberPageScenes(entries, strategies), peek = peek, modifier = Modifier.fillMaxSize().testTag("pages")) { _, _, _ ->
                    PageTransition(transform = { PageTransitions.none() }, drive = tween(0), zIndex = 0f)
                }
            }
        }
        advance(32)
        composeRule.onNodeWithText("Open first").performTouchInput { click() }
    }

    private fun advance(millis: Long) {
        composeRule.mainClock.advanceTimeBy(millis)
        composeRule.waitForIdle()
    }

    private fun swipeClosed() {
        composeRule.onNodeWithTag("sheet").performTouchInput {
            swipe(start = Offset(centerX, 8f), end = Offset(centerX, height - 1f), durationMillis = 200)
        }
        advance(250)
    }

    @Test
    fun `a half-opening sheet can expand and close on back`() {
        show(halfway = true)
        advance(1_200)
        val sheet = composeRule.onNodeWithTag("sheet")
        val halfTop = sheet.fetchSemanticsNode().boundsInRoot.top
        val viewport = composeRule.onNodeWithTag("pages").fetchSemanticsNode().boundsInRoot
        val handleHeight = with(composeRule.density) { 13.dp.toPx() }
        assertTrue(abs(halfTop - (viewport.top + viewport.height * 0.36f + handleHeight)) <= 2f)

        sheet.performTouchInput {
            swipe(start = Offset(centerX, height * 0.6f), end = Offset(centerX, 8f), durationMillis = 400)
        }
        advance(1_200)
        val expanded = sheet.fetchSemanticsNode()
        assertTrue(abs(expanded.boundsInRoot.top - (viewport.bottom - expanded.size.height)) <= 2f)
        assertEquals(first, stack.last().key)

        composeRule.runOnIdle { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        advance(1_200)
        assertEquals(listOf(MainKey, thread.key), keys)
    }

    @Test
    fun `opening a user from replies keeps the sheet and restores its scroll position on back`() {
        show(withList = true)
        advance(1_200)
        composeRule.runOnIdle { runBlocking { listState.scrollToItem(10, 37) } }
        composeRule.onNodeWithText("Reply 11").performTouchInput { click() }
        advance(1_200)

        assertEquals(listOf(MainKey, thread.key, first, UserProfileKey(7)), keys)
        composeRule.onNodeWithText(UserProfileKey(7).toString()).assertIsDisplayed()
        composeRule.onNodeWithTag("sheet").assertDoesNotExist()
        composeRule.runOnIdle { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        advance(32)
        advance(1_200)

        assertEquals(listOf(MainKey, thread.key, first), keys)
        composeRule.onNodeWithTag("sheet").assertIsDisplayed()
        assertEquals(10, listState.firstVisibleItemIndex)
        assertEquals(37, listState.firstVisibleItemScrollOffset)
        composeRule.runOnIdle { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        advance(1_200)
        assertEquals(listOf(MainKey, thread.key), keys)
    }

    @Test
    fun `returning immediately to replies allows another navigation`() {
        show()
        advance(1_200)
        repeat(3) {
            composeRule.onNodeWithText("Open user").performTouchInput { click() }
            advance(32)
            assertEquals(listOf(MainKey, thread.key, first, UserProfileKey(7)), keys)
            composeRule.runOnIdle { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
            advance(32)
            advance(1_200)

            assertEquals(listOf(MainKey, thread.key, first), keys)
            composeRule.onNodeWithTag("sheet").assertIsDisplayed()
        }
    }

    @Test
    fun `returning to replies restores the expanded sheet without replaying its entrance`() {
        show()
        advance(1_200)
        val top = composeRule.onNodeWithTag("sheet").fetchSemanticsNode().boundsInRoot.top
        composeRule.onNodeWithText("Open user").performTouchInput { click() }
        advance(1_200)

        composeRule.runOnIdle { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        advance(32)
        advance(32)
        repeat(10) {
            composeRule.onNodeWithTag("sheet").assertIsDisplayed()
            assertEquals(top, composeRule.onNodeWithTag("sheet").fetchSemanticsNode().boundsInRoot.top)
            advance(16)
        }
        assertEquals(listOf(MainKey, thread.key, first), keys)
    }

    @Test
    fun `a back gesture keeps the sheet expanded when previewed cancelled and committed`() {
        show()
        advance(1_200)
        val top = composeRule.onNodeWithTag("sheet").fetchSemanticsNode().boundsInRoot.top
        composeRule.onNodeWithText("Open user").performTouchInput { click() }
        advance(1_200)

        composeRule.runOnIdle { peek.start((stack.last() as Page).id, (stack[2] as Page).id, NavigationEvent.EDGE_LEFT) }
        advance(32)
        advance(32)
        advance(32)
        assertEquals(top, composeRule.onNodeWithTag("sheet").fetchSemanticsNode().boundsInRoot.top)
        composeRule.runOnIdle { peek.release() }
        advance(32)
        advance(1_200)
        composeRule.onNodeWithText(UserProfileKey(7).toString()).assertIsDisplayed()
        composeRule.onNodeWithTag("sheet").assertDoesNotExist()
        composeRule.runOnIdle {
            peek.reset()
            peek.start((stack.last() as Page).id, (stack[2] as Page).id, NavigationEvent.EDGE_LEFT)
        }
        advance(32)
        advance(32)
        advance(32)
        assertEquals(top, composeRule.onNodeWithTag("sheet").fetchSemanticsNode().boundsInRoot.top)
        composeRule.runOnIdle {
            peek.committed = true
            back()
        }
        advance(32)
        advance(32)
        assertEquals(top, composeRule.onNodeWithTag("sheet").fetchSemanticsNode().boundsInRoot.top)
        advance(1_200)
        assertEquals(listOf(MainKey, thread.key, first), keys)
        composeRule.runOnIdle {
            peek.reset()
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        advance(250)
        assertEquals(listOf(MainKey, thread.key), keys)
        composeRule.onNodeWithText("Open second").performTouchInput { click() }
        advance(1_200)
        assertEquals(second, stack.last().key)
    }

    @Test
    fun `a new sheet still plays its entrance including after the same reply was closed`() {
        show()
        repeat(2) {
            advance(64)
            val entering = composeRule.onAllNodesWithTag("sheet").fetchSemanticsNodes().last().boundsInRoot.top
            advance(1_200)
            val expanded = composeRule.onNodeWithTag("sheet").fetchSemanticsNode().boundsInRoot.top
            assertTrue(entering > expanded, "A new sheet skipped its entrance")
            swipeClosed()
            assertEquals(listOf(MainKey, thread.key), keys)
            if (it == 0) composeRule.onNodeWithText("Open first").performTouchInput { click() }
        }
    }

    @Test
    fun `a swiped sheet leaves the stack before its spring tail and another reply opens immediately`() {
        show()
        advance(1_200)
        swipeClosed()

        assertEquals(listOf(MainKey, thread.key), keys)
        composeRule.onNodeWithText("Open second").performTouchInput { click() }
        advance(32)
        assertEquals(listOf(MainKey, thread.key, second), keys)
        advance(1_200)
        assertEquals(second, stack.last().key)
    }

    @Test
    fun `the first back after a swipe leaves the thread`() {
        show()
        advance(1_200)
        swipeClosed()

        assertEquals(listOf(MainKey, thread.key), keys)
        composeRule.runOnIdle { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        advance(32)
        assertEquals(listOf(MainKey), keys)
    }

    @Test
    fun `dragging down and back up keeps the sheet open`() {
        show()
        advance(1_200)
        composeRule.onNodeWithTag("sheet").performTouchInput {
            val start = Offset(centerX, 8f)
            down(start)
            moveTo(start + Offset(0f, 180f), delayMillis = 150)
            moveTo(start, delayMillis = 150)
            up()
        }
        advance(1_200)
        assertEquals(first, stack.last().key)
    }

    @Test
    fun `the same reply can be reopened repeatedly without the old sheet closing it later`() {
        show()
        advance(1_200)
        repeat(3) {
            swipeClosed()
            assertEquals(listOf(MainKey, thread.key), keys)
            composeRule.onNodeWithText("Open first").performTouchInput { click() }
            advance(1_200)
            assertEquals(listOf(MainKey, thread.key, first), keys)
        }
    }

    @Test
    fun `flinging to either list edge does not move the sheet`() {
        show(withList = true)
        advance(1_200)
        val top = composeRule.onNodeWithTag("sheet").fetchSemanticsNode().boundsInRoot.top
        for (towardTop in listOf(true, false)) {
            composeRule.runOnIdle { runBlocking { listState.scrollToItem(if (towardTop) 12 else 30) } }
            composeRule.onNodeWithTag("sheet").performTouchInput {
                val high = Offset(centerX, 20f)
                val low = Offset(centerX, height - 20f)
                swipe(start = if (towardTop) high else low, end = if (towardTop) low else high, durationMillis = 120)
            }
            assertTrue(if (towardTop) listState.canScrollBackward else listState.canScrollForward)
            repeat(30) {
                advance(16)
                val now = composeRule.onNodeWithTag("sheet").fetchSemanticsNode().boundsInRoot.top
                assertTrue(abs(now - top) <= 1f, "Sheet moved by ${now - top} px, towardTop=$towardTop")
                assertEquals(first, stack.last().key)
            }
            assertTrue(if (towardTop) !listState.canScrollBackward else !listState.canScrollForward)
        }
    }

    @Test
    fun `a content drag reaching the top can become a sheet drag but never switch back`() {
        show(withList = true)
        advance(1_200)
        composeRule.runOnIdle { runBlocking { listState.scrollToItem(1) } }
        val before = composeRule.onNodeWithTag("sheet").fetchSemanticsNode().boundsInRoot
        val start = Offset(before.center.x, before.top + 350f)
        composeRule.onRoot().performTouchInput {
            down(start)
            moveTo(start + Offset(0f, 240f), delayMillis = 150)
        }
        advance(32)
        assertTrue(!listState.canScrollBackward)
        composeRule.onRoot().performTouchInput {
            moveTo(start + Offset(0f, 420f), delayMillis = 150)
        }
        advance(32)
        val pulled = composeRule.onNodeWithTag("sheet").fetchSemanticsNode().boundsInRoot.top
        assertTrue(pulled > before.top + 100f, "The sheet only moved slightly after taking over")
        composeRule.onRoot().performTouchInput {
            moveTo(start + Offset(0f, 600f), delayMillis = 150)
        }
        advance(32)
        assertTrue(composeRule.onNodeWithTag("sheet").fetchSemanticsNode().boundsInRoot.top > pulled + 100f)
        composeRule.onRoot().performTouchInput {
            moveTo(start - Offset(0f, 300f), delayMillis = 150)
        }
        advance(32)
        assertEquals(before.top, composeRule.onNodeWithTag("sheet").fetchSemanticsNode().boundsInRoot.top)
        assertTrue(!listState.canScrollBackward)
        composeRule.onRoot().performTouchInput { up() }
        advance(64)
        assertEquals(first, stack.last().key)
        assertTrue(!listState.canScrollBackward)
    }

    @Test
    fun `a new gesture after flinging to the top scrolls the content`() {
        show(withList = true)
        advance(1_200)
        composeRule.runOnIdle { runBlocking { listState.scrollToItem(12) } }
        composeRule.onNodeWithTag("sheet").performTouchInput {
            swipe(start = Offset(centerX, 20f), end = Offset(centerX, height - 20f), durationMillis = 120)
        }
        advance(160)
        assertTrue(!listState.canScrollBackward)
        composeRule.onNodeWithTag("sheet").performTouchInput {
            swipe(start = Offset(centerX, height - 20f), end = Offset(centerX, 20f), durationMillis = 300)
        }
        advance(64)
        assertEquals(first, stack.last().key)
        assertTrue(listState.canScrollBackward)
    }

    @Test
    fun `dragging the handle does not move the sheet while content is below the top`() {
        show(withList = true)
        advance(1_200)
        composeRule.runOnIdle { runBlocking { listState.scrollToItem(10) } }
        advance(32)
        val before = composeRule.onNodeWithTag("sheet").fetchSemanticsNode().boundsInRoot
        composeRule.onRoot().performTouchInput {
            val handleY = before.top - with(composeRule.density) { 2.dp.toPx() }
            swipe(start = Offset(before.center.x, handleY), end = Offset(before.center.x, before.bottom - 1f), durationMillis = 200)
        }
        advance(250)
        assertEquals(first, stack.last().key)
        assertEquals(before.top, composeRule.onNodeWithTag("sheet").fetchSemanticsNode().boundsInRoot.top)
    }

    @Test
    fun `a sheet drag returning to the top never starts scrolling content before release`() {
        show(withList = true)
        advance(1_200)
        val before = composeRule.onNodeWithTag("sheet").fetchSemanticsNode().boundsInRoot
        val start = Offset(before.center.x, before.top + 350f)
        composeRule.onRoot().performTouchInput {
            down(start)
            moveTo(start + Offset(0f, 240f), delayMillis = 100)
        }
        advance(32)
        val pulled = composeRule.onNodeWithTag("sheet").fetchSemanticsNode().boundsInRoot.top
        assertTrue(pulled > before.top)
        composeRule.onRoot().performTouchInput {
            moveTo(start + Offset(0f, 480f), delayMillis = 100)
        }
        advance(32)
        assertTrue(composeRule.onNodeWithTag("sheet").fetchSemanticsNode().boundsInRoot.top > pulled + 100f)
        composeRule.onRoot().performTouchInput {
            moveTo(start - Offset(0f, 300f), delayMillis = 150)
        }
        advance(32)
        assertEquals(before.top, composeRule.onNodeWithTag("sheet").fetchSemanticsNode().boundsInRoot.top)
        assertTrue(!listState.canScrollBackward, "The same gesture started scrolling content")
        composeRule.onRoot().performTouchInput { up() }
        advance(64)
        assertEquals(first, stack.last().key)
        assertTrue(!listState.canScrollBackward, "The sheet drag flung the content after release")

        composeRule.onNodeWithTag("sheet").performTouchInput {
            swipe(start = Offset(centerX, height - 20f), end = Offset(centerX, 20f), durationMillis = 300)
        }
        advance(64)
        assertTrue(listState.canScrollBackward)
    }

    private class PageStrategy : SceneStrategy<NavKey> {
        override fun SceneStrategyScope<NavKey>.calculateScene(entries: List<NavEntry<NavKey>>): Scene<NavKey> = PageScene(entries)
    }

    private data class PageScene(private val stack: List<NavEntry<NavKey>>) : Scene<NavKey> {
        override val key: Any = stack.last().contentKey
        override val entries = listOf(stack.last())
        override val previousEntries = stack.dropLast(1)
        override val content: @Composable () -> Unit = { entries.single().Content() }
    }
}
