package oolong.client.navigation

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigationevent.NavigationEvent
import oolong.client.navigation.transition.FramedSinglePaneSceneStrategy
import oolong.client.navigation.transition.FullScreenBackState
import oolong.client.navigation.transition.LocalFullScreenBack
import oolong.client.navigation.transition.LocalPageOrigins
import oolong.client.navigation.transition.LocalPagePeek
import oolong.client.navigation.transition.PageDisplay
import oolong.client.navigation.transition.PageMorphHost
import oolong.client.navigation.transition.PageOrigins
import oolong.client.navigation.transition.PagePeek
import oolong.client.navigation.transition.PageTransitions
import oolong.client.navigation.transition.pageOrigin
import oolong.client.navigation.transition.rememberPageOrigin
import oolong.client.navigation.transition.rememberPageScenes
import oolong.client.testing.LegacyAppRule
import oolong.client.testing.ScreenshotFrame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalSharedTransitionApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "+w393dp-h851dp-xxhdpi")
class FullScreenBackMorphTest {
    @get:Rule
    val legacyApp = LegacyAppRule()

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `cancelling full screen back keeps shared bounds ready for the next edge back`() {
        val root = Page(MainKey)
        val top = Page(ThreadKey(1))
        val stack = NavBackStack<NavKey>(root)
        val swipe = FullScreenBackState()
        val peek = PagePeek()
        lateinit var origins: PageOrigins
        composeRule.setContent {
            ScreenshotFrame {
                CompositionLocalProvider(LocalFullScreenBack provides swipe, LocalPagePeek provides peek) {
                    PageMorphHost {
                        origins = LocalPageOrigins.current!!
                        val overlap = remember { mutableStateOf(true) }
                        val entries = rememberDecoratedNavEntries(
                            backStack = stack,
                            entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator()),
                            entryProvider = entryProvider {
                                entry<Page>(clazzContentKey = { it.id }) { page ->
                                    if (page == root) {
                                        val origin = rememberPageOrigin()
                                        Box(Modifier.fillMaxSize().background(Color.Red)) {
                                            Box(Modifier.size(120.dp).pageOrigin(origin).background(Color.Blue).testTag("card").clickable {
                                                origin.leave()
                                                stack.add(top)
                                            })
                                        }
                                    } else Box(Modifier.fillMaxSize().background(Color.Blue))
                                }
                            },
                        )
                        PageDisplay(
                            scenes = rememberPageScenes(entries, listOf(FramedSinglePaneSceneStrategy())),
                            peek = peek,
                            swipeEnabled = stack.last() == top,
                            onSwipeBack = { stack.removeAt(stack.lastIndex) },
                        ) { from, to, peeking ->
                            PageTransitions.between(from, to, overlap, relayout = false, peek = peeking, origins = origins)
                        }
                    }
                }
            }
        }
        composeRule.onNodeWithTag("card").performClick()
        composeRule.waitForIdle()
        val shared = assertNotNull(origins.morphState)
        repeat(2) {
            composeRule.onRoot().performTouchInput {
                down(Offset(width * 0.25f, 700f))
                moveBy(Offset(width * 0.15f, 0f))
            }
            val revealed = composeRule.onRoot().captureToImage().toPixelMap()[10, 700]
            assertTrue(revealed.red > revealed.blue, "The page must move with the finger instead of staying in the shared overlay")
            composeRule.mainClock.autoAdvance = false
            composeRule.onRoot().performTouchInput { up() }
            repeat(24) { frame ->
                composeRule.mainClock.advanceTimeByFrame()
                val image = composeRule.onRoot().captureToImage()
                val center = image.toPixelMap()[image.width / 2, 700]
                assertTrue(center.blue > center.red, "The previous page flashed during cancellation at frame $frame")
            }
            composeRule.mainClock.autoAdvance = true
            composeRule.waitForIdle()
            assertEquals(2, stack.size)
            assertSame(shared, origins.morphState)
        }
        composeRule.runOnIdle { peek.start(top.id, root.id, NavigationEvent.EDGE_LEFT) }
        composeRule.waitForIdle()
        assertSame(shared, origins.morphState)
        assertEquals(false, origins.morph?.opening)
        assertTrue(shared.isMatchFound)
    }

    @Test
    fun `a full screen drag stays visible after a nested shared edge return`() = checkDragAfterChild(edge = true, complete = false)

    @Test
    fun `a full screen drag can finish after a nested shared edge return`() = checkDragAfterChild(edge = true, complete = true)

    @Test
    fun `a full screen drag stays visible after a nested shared button return`() = checkDragAfterChild(edge = false, complete = false)

    private fun checkDragAfterChild(edge: Boolean, complete: Boolean) {
        val a = Page(MainKey)
        val b = Page(ForumKey("test"))
        val c = Page(ThreadKey(1))
        val stack = NavBackStack<NavKey>(a)
        val swipe = FullScreenBackState()
        val peek = PagePeek()
        lateinit var origins: PageOrigins
        composeRule.setContent {
            ScreenshotFrame {
                CompositionLocalProvider(LocalFullScreenBack provides swipe, LocalPagePeek provides peek) {
                    PageMorphHost {
                        origins = LocalPageOrigins.current!!
                        val overlap = remember { mutableStateOf(true) }
                        val entries = rememberDecoratedNavEntries(
                            backStack = stack,
                            entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator()),
                            entryProvider = entryProvider {
                                entry<Page>(clazzContentKey = { it.id }) { page ->
                                    when (page) {
                                        a -> {
                                            val origin = rememberPageOrigin()
                                            Box(Modifier.fillMaxSize().background(Color.Red)) {
                                                Box(Modifier.size(120.dp).pageOrigin(origin).background(Color.Blue).testTag("open-b").clickable {
                                                    origin.leave()
                                                    stack.add(b)
                                                })
                                            }
                                        }
                                        b -> {
                                            val origin = rememberPageOrigin()
                                            Box(Modifier.fillMaxSize().background(Color.Blue)) {
                                                Box(Modifier.size(80.dp).pageOrigin(origin).background(Color.Green).testTag("open-c").clickable {
                                                    origin.leave()
                                                    stack.add(c)
                                                })
                                            }
                                        }
                                        else -> Box(Modifier.fillMaxSize().background(Color.Green))
                                    }
                                }
                            },
                        )
                        PageDisplay(
                            scenes = rememberPageScenes(entries, listOf(FramedSinglePaneSceneStrategy())),
                            peek = peek,
                            swipeEnabled = stack.last() == b,
                            onSwipeBack = { stack.removeAt(stack.lastIndex) },
                        ) { from, to, peeking ->
                            PageTransitions.between(from, to, overlap, relayout = false, peek = peeking, origins = origins)
                        }
                    }
                }
            }
        }
        composeRule.onNodeWithTag("open-b").performClick()
        composeRule.onNodeWithTag("open-c").performClick()
        composeRule.waitForIdle()
        if (edge) {
            composeRule.runOnIdle { peek.start(c.id, b.id, NavigationEvent.EDGE_LEFT) }
            composeRule.waitForIdle()
            assertTrue(assertNotNull(origins.morphState).isMatchFound)
            composeRule.runOnIdle { peek.amount = 0.5f }
        }
        composeRule.runOnIdle {
            peek.committed = edge
            stack.removeAt(stack.lastIndex)
        }
        composeRule.waitForIdle()
        assertEquals(2, stack.size)
        // C's closing morph remains recorded when B starts its separate full-screen gesture.
        assertEquals(c.id, origins.morph?.page)
        composeRule.onRoot().performTouchInput {
            down(Offset(width * 0.25f, 700f))
            moveBy(Offset(width * 0.15f, 0f))
        }
        val image = composeRule.onRoot().captureToImage()
        val pixels = image.toPixelMap()
        assertTrue(pixels[10, 700].red > pixels[10, 700].blue, "A must be revealed behind the drag")
        val moving = pixels[image.width / 2, 700]
        assertTrue(moving.blue > moving.red, "B disappeared instead of moving with the finger")
        if (complete) {
            composeRule.onRoot().performTouchInput { moveTo(Offset(width * 0.75f, 700f)) }
        }
        composeRule.mainClock.autoAdvance = false
        composeRule.onRoot().performTouchInput { up() }
        repeat(24) { frame ->
            composeRule.mainClock.advanceTimeByFrame()
            if (!complete) {
                val settled = composeRule.onRoot().captureToImage().toPixelMap()[image.width / 2, 700]
                assertTrue(settled.blue > settled.red, "B disappeared during cancellation at frame $frame")
            }
        }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        assertEquals(if (complete) 1 else 2, stack.size)
        if (!complete) {
            // Cancelling the full-screen drag must still leave the original shared return ready.
            composeRule.runOnIdle { peek.start(b.id, a.id, NavigationEvent.EDGE_LEFT) }
            composeRule.waitForIdle()
            assertTrue(assertNotNull(origins.morphState).isMatchFound)
            assertEquals(b.id, origins.morph?.page)
        }
    }
}
