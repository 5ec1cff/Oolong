package oolong.client.navigation

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import oolong.client.arch.LoadState
import oolong.client.model.ForumTab
import oolong.client.navigation.transition.FramedSinglePaneSceneStrategy
import oolong.client.navigation.transition.FullScreenBackAction
import oolong.client.navigation.transition.FullScreenBackDefaults
import oolong.client.navigation.transition.FullScreenBackState
import oolong.client.navigation.transition.LocalFullScreenBack
import oolong.client.navigation.transition.LocalPageOrigins
import oolong.client.navigation.transition.PageDisplay
import oolong.client.navigation.transition.PageHero
import oolong.client.navigation.transition.PageHeroKey
import oolong.client.navigation.transition.PageOriginKey
import oolong.client.navigation.transition.PageOrigins
import oolong.client.navigation.transition.PageTransition
import oolong.client.navigation.transition.PageTransitions
import oolong.client.navigation.transition.rememberPageScenes
import oolong.client.navigation.transition.swipeBackAtPagerStart
import oolong.client.testing.LegacyAppRule
import oolong.client.testing.ScreenshotFrame
import oolong.client.ui.designsystem.NativeTextField
import oolong.client.ui.forum.ForumEvent
import oolong.client.ui.forum.ForumPreviewData
import oolong.client.ui.forum.ForumScreen
import oolong.client.ui.forum.levels.ForumLevelsScreen
import oolong.client.ui.forum.levels.ForumLevelsTestData
import oolong.client.ui.history.HistoryPreviewData
import oolong.client.ui.history.HistoryScreen
import oolong.client.ui.likes.LikesPreviewData
import oolong.client.ui.likes.LikesScreen
import oolong.client.ui.search.SearchPreviewData
import oolong.client.ui.search.SearchScreen
import oolong.client.ui.search.SearchState
import oolong.client.ui.thread.ThreadPreviewData
import oolong.client.ui.thread.ThreadScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "+w393dp-h851dp-xxhdpi")
class FullScreenBackTest {
    @get:Rule
    val legacyApp = LegacyAppRule()

    @get:Rule
    val composeRule = createComposeRule()

    private val root = Page(MainKey)
    private val top = Page(ForumKey("测试"))
    private val stack = NavBackStack<NavKey>(root, top)
    private val swipe = FullScreenBackState()
    private val origins = PageOrigins()
    private var clicks = 0
    private var restored = 0
    private var prepared = 0
    private var exited = 0
    private lateinit var pager: PagerState

    private fun show(enabled: Boolean = true, interceptBack: Boolean = false, rootOnly: Boolean = false, page: String = "sample", tab: Int = 0) {
        if (rootOnly) stack.removeAt(0)
        swipe.prepareRoot = {
            prepared++
            true
        }
        swipe.restoreWindow = { restored++ }
        composeRule.setContent {
            ScreenshotFrame {
                CompositionLocalProvider(LocalFullScreenBack provides swipe, LocalPageOrigins provides origins) {
                    val entries = rememberDecoratedNavEntries(
                        backStack = stack,
                        entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator()),
                        entryProvider = entryProvider {
                            entry<Page> { entry ->
                                if (entry == top) {
                                    if (interceptBack) FullScreenBackAction {
                                        assertTrue(swipe.hidden)
                                        clicks++
                                    }
                                    when (page) {
                                        "forum", "forum-other", "forum-head" -> ForumScreen(
                                            ForumPreviewData.loaded.let {
                                                when (page) {
                                                    "forum-other" -> it.copy(selectedTab = ForumTab.Hot)
                                                    "forum-head" -> it.copy(selectedTab = ForumTab.Hot, forum = it.forum!!.copy(headImage = "https://example.com/forum-head.jpg"))
                                                    else -> it
                                                }
                                            },
                                            onEvent = { if (it == ForumEvent.Back) stack.removeAt(stack.lastIndex) },
                                        )
                                        "history" -> HistoryScreen(
                                            HistoryPreviewData.loaded,
                                            onBack = { stack.removeAt(stack.lastIndex) },
                                            onClear = {}, onLoadMore = {}, onDelete = {}, onOpen = {},
                                        )
                                        "thread" -> ThreadScreen(ThreadPreviewData.loaded, onEvent = {})
                                        "levels" -> ForumLevelsScreen(LoadState.Success(ForumLevelsTestData.levels), onRetry = {}, onBack = {})
                                        "likes" -> LikesScreen(
                                            state = LikesPreviewData.state, onBack = { stack.removeAt(stack.lastIndex) },
                                            onShow = {}, onRefresh = {}, onLoadMore = {}, onAgreeThread = {}, onAgreeReply = {},
                                            onOpenThread = {}, onOpenThreadReplies = {}, onOpenReply = {}, onOpenThreadOf = {}, onOpenUser = {}, onOpenForum = {},
                                        )
                                        "search" -> SearchScreen(
                                            state = SearchState(keyword = "测试", forums = SearchPreviewData.forums, threads = SearchPreviewData.threads),
                                            input = "测试", onInputChange = {}, onSearch = {}, onBack = {},
                                            onSwipeBack = { stack.removeAt(stack.lastIndex) },
                                            onOpenTab = {}, onRefreshTab = {}, onLoadMoreThreads = {}, onSetOrder = {}, onForget = {}, onClearHistory = {},
                                            onOpenForum = {}, onOpenUser = {}, onOpenThread = {},
                                        )
                                        "pager" -> {
                                            pager = rememberPagerState(initialPage = tab) { 3 }
                                            FullScreenBackAction { stack.removeAt(stack.lastIndex) }
                                            Column(Modifier.fillMaxSize()) {
                                                Text("资料头部", Modifier.height(100.dp))
                                                HorizontalPager(pager, Modifier.fillMaxSize()) { index ->
                                                    Column(Modifier.fillMaxSize().swipeBackAtPagerStart(pager)) {
                                                        Text("标签 $index")
                                                        Box(Modifier.width(300.dp).height(80.dp).horizontalScroll(rememberScrollState(300)).testTag("pager-child-$index")) {
                                                            Text("横向内容".repeat(100))
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        else -> Column(Modifier.fillMaxSize().background(Color.White).clickable { clicks++ }.testTag("page")) {
                                            Box(Modifier.width(300.dp).height(80.dp).horizontalScroll(rememberScrollState(300)).testTag("horizontal")) {
                                                Text("横向内容".repeat(100))
                                            }
                                            var text by remember { mutableStateOf("编辑文字") }
                                            NativeTextField(text, { text = it }, modifier = Modifier.width(300.dp).height(60.dp))
                                            Text("可点击内容", Modifier.clickable { clicks++ }.height(60.dp))
                                        }
                                    }
                                } else Box(Modifier.fillMaxSize().background(Color.Red)) { Text("上一页") }
                            }
                        },
                    )
                    Box(Modifier.fillMaxSize().graphicsLayer { if (swipe.root) translationX = swipe.offset }) {
                        PageDisplay(
                            scenes = rememberPageScenes(entries, listOf(FramedSinglePaneSceneStrategy())),
                            peek = null,
                            swipeEnabled = enabled,
                            onSwipeBack = { if (stack.size > 1) stack.removeAt(stack.lastIndex) else exited++ },
                        ) { _, _, _ ->
                            PageTransition({ PageTransitions.none() }, tween(0), 0f)
                        }
                    }
                }
            }
        }
    }

    private fun drag(y: Float = 700f, finish: Boolean = true) {
        composeRule.onRoot().performTouchInput {
            swipe(Offset(width * 0.25f, y), Offset(width * if (finish) 0.95f else 0.35f, y), durationMillis = 600)
        }
        composeRule.waitForIdle()
    }

    @Test
    fun `drag from the middle follows the finger without popping until release`() {
        show()
        composeRule.onRoot().performTouchInput {
            down(Offset(width * 0.3f, 700f))
            moveBy(Offset(width * 0.5f, 0f))
        }
        composeRule.runOnIdle {
            assertTrue(swipe.offset > 0f)
            assertEquals(2, stack.size)
        }
        composeRule.onRoot().performTouchInput { up() }
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            assertEquals(1, stack.size)
            assertFalse(swipe.holding)
        }
    }

    @Test
    fun `a short slow drag returns to the current page`() {
        show()
        drag(finish = false)
        composeRule.runOnIdle {
            assertEquals(2, stack.size)
            assertEquals(0f, swipe.offset)
            assertFalse(swipe.holding)
        }
    }

    @Test
    fun `a horizontal child owns the whole gesture including its boundary`() {
        show()
        composeRule.onNodeWithTag("horizontal", useUnmergedTree = true).performTouchInput {
            swipe(Offset(width * 0.3f, centerY), Offset(width * 0.95f, centerY), durationMillis = 600)
        }
        composeRule.runOnIdle {
            assertEquals(2, stack.size)
            assertFalse(swipe.holding)
        }
    }

    @Test
    fun `native cursor dragging does not move the page`() {
        show()
        drag(y = 300f)
        composeRule.runOnIdle {
            assertEquals(2, stack.size)
            assertFalse(swipe.holding)
        }
    }

    @Test
    fun `the thread editor keeps back for its draft prompt`() {
        val editor = NewThreadKey(1, "测试")
        assertFalse(editor.allowsFullScreenBack)
        assertFalse(editor.copy(draft = "saved").allowsFullScreenBack)
        assertTrue(DraftsKey.allowsFullScreenBack)
        assertTrue(ThreadKey(1).allowsFullScreenBack)
    }

    @Test
    fun `disabled scenes cannot start the gesture`() {
        show(enabled = false)
        drag()
        composeRule.runOnIdle { assertFalse(swipe.holding) }
        assertEquals(2, stack.size)
    }

    @Test
    fun `the page back check runs only after the page is fully hidden`() {
        show(interceptBack = true)
        drag()
        composeRule.runOnIdle {
            assertEquals(1, clicks)
            assertTrue(swipe.hidden)
            assertEquals(2, stack.size)
        }
    }

    @Test
    fun `cancelling a root drag restores window opacity`() {
        show(rootOnly = true)
        drag(finish = false)
        composeRule.runOnIdle {
            assertEquals(1, prepared)
            assertEquals(1, restored)
            assertEquals(0, exited)
            assertFalse(swipe.holding)
        }
    }

    @Test
    fun `a root drag exits only after it has moved fully out`() {
        show(rootOnly = true)
        drag()
        composeRule.runOnIdle {
            assertEquals(1, prepared)
            assertEquals(1, exited)
            assertTrue(swipe.hidden)
            assertTrue(swipe.root)
        }
    }

    @Test
    fun `system edge gestures are left to predictive back`() {
        show()
        composeRule.onRoot().performTouchInput {
            swipe(Offset(1f, 700f), Offset(width * 0.8f, 700f), durationMillis = 600)
        }
        composeRule.runOnIdle {
            assertFalse(swipe.holding)
            assertEquals(2, stack.size)
        }
    }

    @Test
    fun `a leftward or vertical gesture does not return`() {
        show()
        composeRule.onRoot().performTouchInput {
            swipe(Offset(width * 0.8f, 700f), Offset(width * 0.3f, 700f), durationMillis = 600)
            swipe(Offset(centerX, 700f), Offset(centerX, 300f), durationMillis = 600)
        }
        composeRule.runOnIdle {
            assertFalse(swipe.holding)
            assertEquals(2, stack.size)
        }
    }

    @Test
    fun `a root that cannot become translucent keeps the page in place`() {
        show(rootOnly = true)
        composeRule.runOnIdle { swipe.prepareRoot = { false } }
        drag()
        composeRule.runOnIdle {
            assertFalse(swipe.holding)
            assertEquals(0, exited)
        }
    }

    @Test
    fun `the default latest tab returns directly when dragging a forum card`() {
        show(page = "forum")
        composeRule.onNodeWithText("第一个帖子", useUnmergedTree = true).performTouchInput {
            swipe(center, center + Offset(600f, 0f), durationMillis = 600)
        }
        composeRule.runOnIdle { assertEquals(1, stack.size) }
    }

    @Test
    fun `forum tabs switch before allowing full screen back from the first tab`() {
        show(page = "forum-other")
        drag(y = 1_500f)
        composeRule.runOnIdle {
            assertEquals(2, stack.size)
            assertFalse(swipe.holding)
        }
        drag(y = 1_500f)
        composeRule.runOnIdle { assertEquals(1, stack.size) }
    }

    @Test
    fun `the forum banner returns even when another tab is selected`() {
        show(page = "forum-other")
        drag(y = 400f)
        composeRule.runOnIdle { assertEquals(1, stack.size) }
    }

    @Test
    fun `the forum header image allows full screen back from another tab`() {
        show(page = "forum-head")
        drag(y = 400f)
        composeRule.runOnIdle { assertEquals(1, stack.size) }
    }

    @Test
    fun `a forum banner drag can return after a short drag in tab content`() {
        show(page = "forum-other")
        drag(y = 1_500f, finish = false)
        composeRule.runOnIdle { assertEquals(2, stack.size) }
        drag(y = 400f)
        composeRule.runOnIdle { assertEquals(1, stack.size) }
    }

    @Test
    fun `history tabs switch before allowing full screen back from the first tab`() {
        show(page = "history")
        composeRule.onRoot().performTouchInput {
            swipe(Offset(width * 0.8f, 1_500f), Offset(width * 0.1f, 1_500f), durationMillis = 600)
        }
        drag(y = 1_500f)
        composeRule.runOnIdle {
            assertEquals(2, stack.size)
            assertFalse(swipe.holding)
        }
        drag(y = 1_500f)
        composeRule.runOnIdle { assertEquals(1, stack.size) }
    }

    @Test
    fun `likes tabs switch before allowing full screen back from the first tab`() {
        show(page = "likes")
        composeRule.onRoot().performTouchInput {
            swipe(Offset(width * 0.8f, 1_500f), Offset(width * 0.1f, 1_500f), durationMillis = 600)
        }
        drag(y = 1_500f)
        composeRule.runOnIdle { assertEquals(2, stack.size) }
        drag(y = 1_500f)
        composeRule.runOnIdle { assertEquals(1, stack.size) }
    }

    @Test
    fun `search tabs switch before allowing full screen back from the first tab`() {
        show(page = "search")
        composeRule.onRoot().performTouchInput {
            swipe(Offset(width * 0.8f, 1_500f), Offset(width * 0.1f, 1_500f), durationMillis = 600)
        }
        drag(y = 1_500f)
        composeRule.runOnIdle { assertEquals(2, stack.size) }
        drag(y = 1_500f)
        composeRule.runOnIdle { assertEquals(1, stack.size) }
    }

    @Test
    fun `a swipe over the thread page's scrolling content returns`() {
        show(page = "thread")
        drag(y = 1_500f)
        composeRule.runOnIdle { assertEquals(1, stack.size) }
    }

    @Test
    fun `a level table that fits on screen lets the page return`() {
        show(page = "levels")
        drag(y = 700f)
        composeRule.runOnIdle { assertEquals(1, stack.size) }
    }

    @Test
    fun `the first pager tab yields rightward drags to page back`() {
        show(page = "pager")
        drag(y = 1_500f)
        composeRule.runOnIdle { assertEquals(1, stack.size) }
    }

    @Test
    fun `a rightward drag from another tab only switches tabs even after reaching the first`() {
        show(page = "pager", tab = 1)
        drag(y = 1_500f)
        composeRule.runOnIdle {
            assertEquals(2, stack.size)
            assertEquals(0, pager.currentPage)
            assertFalse(swipe.holding)
        }
        drag(y = 1_500f)
        composeRule.runOnIdle { assertEquals(1, stack.size) }
    }

    @Test
    fun `a leftward drag still switches away from the first tab`() {
        show(page = "pager")
        composeRule.onRoot().performTouchInput {
            swipe(Offset(width * 0.8f, 1_500f), Offset(width * 0.1f, 1_500f), durationMillis = 600)
        }
        composeRule.runOnIdle {
            assertEquals(2, stack.size)
            assertEquals(1, pager.currentPage)
            assertFalse(swipe.holding)
        }
    }

    @Test
    fun `a horizontal child in the first pager tab still owns its drag`() {
        show(page = "pager")
        composeRule.onNodeWithTag("pager-child-0").performTouchInput {
            swipe(Offset(width * 0.2f, centerY), Offset(width * 0.9f, centerY), durationMillis = 600)
        }
        composeRule.runOnIdle {
            assertEquals(2, stack.size)
            assertEquals(0, pager.currentPage)
            assertFalse(swipe.holding)
        }
    }

    @Test
    fun `dragging a fixed header returns even from another tab`() {
        show(page = "pager", tab = 1)
        drag(y = 100f)
        composeRule.runOnIdle { assertEquals(1, stack.size) }
    }

    @Test
    fun `a short drag on the first tab returns home without changing tabs`() {
        show(page = "pager")
        drag(y = 1_500f, finish = false)
        composeRule.runOnIdle {
            assertEquals(2, stack.size)
            assertEquals(0, pager.currentPage)
            assertFalse(swipe.holding)
        }
    }

    @Test
    fun `the page follows forward and backward finger movement across the screen`() {
        show()
        val width = composeRule.onRoot().fetchSemanticsNode().boundsInRoot.width
        val start = Offset(width * 0.1f, 700f)
        composeRule.onRoot().performTouchInput { down(start) }
        for (fraction in listOf(0.15f, 0.6f, 0.25f, 0.75f)) {
            composeRule.onRoot().performTouchInput { moveTo(start + Offset(width * fraction, 0f)) }
            composeRule.runOnIdle {
                assertEquals(width * fraction, swipe.offset, 1f)
                assertEquals(fraction, swipe.progress, 0.001f)
                assertEquals(0.4f * (1f - fraction), swipe.scrimAlpha, 0.001f)
                assertEquals(2, stack.size)
            }
            val pageLeft = composeRule.onNodeWithTag("page").fetchSemanticsNode().boundsInRoot.left
            assertEquals(width * fraction, pageLeft, 1f)
        }
        composeRule.onRoot().performTouchInput { up() }
        composeRule.runOnIdle { assertEquals(1, stack.size) }
    }

    @Test
    fun `dragging keeps shared element origins for a later back`() {
        origins.leave(PageOriginKey(1))
        origins.leaveWith(PageHero(PageHeroKey(2), "avatar"))
        assertTrue(origins.morphs(root.id, top.id, opening = true, peek = false, kept = setOf(root.id, top.id)))
        show()
        composeRule.onRoot().performTouchInput {
            down(Offset(width * 0.1f, 700f))
            moveTo(Offset(width * 0.3f, 700f))
        }
        composeRule.runOnIdle {
            assertTrue(swipe.holding)
            assertEquals(top.id, origins.morph?.page)
            assertEquals(top.id, origins.flight)
        }
        composeRule.onRoot().performTouchInput { up() }
        composeRule.runOnIdle {
            assertEquals(2, stack.size)
            assertTrue(origins.morphs(top.id, root.id, opening = false, peek = true, kept = setOf(root.id)))
        }
    }

    @Test
    fun `a fast rightward swipe below twenty five percent finishes returning`() {
        show()
        composeRule.onRoot().performTouchInput {
            swipe(Offset(width * 0.1f, 700f), Offset(width * 0.34f, 700f), durationMillis = 48)
        }
        composeRule.runOnIdle { assertEquals(1, stack.size) }
    }

    @Test
    fun `a short fast drag held still before release stays on the page`() {
        show()
        composeRule.onRoot().performTouchInput {
            down(Offset(width * 0.1f, 700f))
            repeat(3) { moveBy(Offset(width * 0.08f, 0f), delayMillis = 16) }
            advanceEventTime(200)
            up()
        }
        composeRule.runOnIdle {
            assertEquals(2, stack.size)
            assertFalse(swipe.holding)
        }
    }

    @Test
    fun `only a fast mainly rightward fling can finish a short drag`() {
        assertTrue(swipe.start("page", root = false, width = 1_000f))
        swipe.offset = 200f
        assertFalse(swipe.shouldComplete(Velocity(3_499f, 0f)))
        assertTrue(swipe.shouldComplete(Velocity(3_500f, -3_500f)))
        assertFalse(swipe.shouldComplete(Velocity(3_500f, -4_000f)))
        assertFalse(swipe.shouldComplete(Velocity(-4_000f, 0f)))
        swipe.offset = 300f
        assertTrue(swipe.shouldComplete(Velocity(-4_000f, 0f)))
    }

    @Test
    fun `settling time follows the distance left to the chosen edge`() {
        assertEquals(180, FullScreenBackDefaults.settleDurationMillis(0.1f, complete = true))
        assertEquals(100, FullScreenBackDefaults.settleDurationMillis(0.5f, complete = true))
        assertEquals(50, FullScreenBackDefaults.settleDurationMillis(0.9f, complete = true))
        assertEquals(120, FullScreenBackDefaults.settleDurationMillis(0.2f, complete = false))
        assertEquals(160, FullScreenBackDefaults.settleDurationMillis(0.5f, complete = false))
        assertEquals(320, FullScreenBackDefaults.settleDurationMillis(1f, complete = false))
    }

    @Test
    fun `a slow swipe above twenty five percent finishes returning`() {
        show()
        composeRule.onRoot().performTouchInput {
            swipe(Offset(width * 0.1f, 700f), Offset(width * 0.36f, 700f), durationMillis = 1_000)
        }
        composeRule.runOnIdle { assertEquals(1, stack.size) }
    }

    @Test
    fun `the scrim fades from sixty percent transparent to fully transparent`() {
        assertTrue(swipe.start("page", root = false, width = 1_000f))
        assertEquals(0.4f, swipe.scrimAlpha, 0.001f)
        swipe.offset = 250f
        assertEquals(0.3f, swipe.scrimAlpha, 0.001f)
        assertFalse(swipe.shouldComplete(Velocity.Zero))
        swipe.offset = 1_000f
        assertEquals(0f, swipe.scrimAlpha)
        assertTrue(swipe.shouldComplete(Velocity.Zero))
    }
}
