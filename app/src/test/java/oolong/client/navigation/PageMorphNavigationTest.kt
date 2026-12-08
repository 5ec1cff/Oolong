package oolong.client.navigation

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigationevent.NavigationEvent
import oolong.client.navigation.transition.FramedSinglePaneSceneStrategy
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
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalSharedTransitionApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "+w393dp-h851dp-xxhdpi")
class PageMorphNavigationTest {
    @get:Rule
    val legacyApp = LegacyAppRule()

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `a page shrinks into its card on return`() = checkReturn(openThird = false)

    @Test
    fun `a page still shrinks into its card after visiting an ordinary page`() = checkReturn(openThird = true)

    @Test
    fun `a page still shrinks into its card after visiting another shared page`() = checkReturn(openThird = true, sharedThird = true)

    @Test
    fun `back without an edge preview shrinks the page into its card`() = checkReturn(openThird = false, edge = false)

    @Test
    fun `back without an edge preview still morphs after visiting an ordinary page`() = checkReturn(openThird = true, edge = false)

    @Test
    fun `back without an edge preview still morphs after visiting another shared page`() = checkReturn(openThird = true, sharedThird = true, edge = false)

    private fun checkReturn(openThird: Boolean, sharedThird: Boolean = false, edge: Boolean = true) {
        val a = Page(MainKey)
        val b = Page(ThreadKey(1))
        val c = Page(UserProfileKey(2))
        val stack = NavBackStack<NavKey>(a)
        val peek = PagePeek()
        lateinit var origins: PageOrigins
        composeRule.setContent {
            ScreenshotFrame {
                CompositionLocalProvider(LocalPagePeek provides peek) {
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
                                            Box(Modifier.fillMaxSize().background(Color.Red)) {
                                                LazyColumn(Modifier.fillMaxSize()) {
                                                    item(key = "card") {
                                                        val origin = rememberPageOrigin()
                                                        Box(Modifier.size(120.dp).pageOrigin(origin).background(Color.Blue).testTag("open-b").clickable {
                                                            origin.leave()
                                                            stack.add(b)
                                                        })
                                                    }
                                                }
                                            }
                                        }
                                        b -> {
                                            val origin = rememberPageOrigin()
                                            Box(Modifier.fillMaxSize().background(Color.Blue)) {
                                                Box(Modifier.size(80.dp).pageOrigin(origin).background(Color.Green).testTag("open-c").clickable {
                                                    if (sharedThird) origin.leave()
                                                    stack.add(c)
                                                })
                                            }
                                        }
                                        else -> Box(Modifier.fillMaxSize().background(Color.Green))
                                    }
                                }
                            },
                        )
                        PageDisplay(rememberPageScenes(entries, listOf(FramedSinglePaneSceneStrategy())), peek) { from, to, peeking ->
                            PageTransitions.between(from, to, overlap, relayout = false, peek = peeking, origins = origins)
                        }
                    }
                }
            }
        }
        val cardHeight = composeRule.onNodeWithTag("open-b").fetchSemanticsNode().boundsInRoot.height
        composeRule.onNodeWithTag("open-b").performClick()
        composeRule.waitForIdle()
        if (openThird) {
            composeRule.onNodeWithTag("open-c").performClick()
            composeRule.waitForIdle()
            composeRule.runOnIdle { stack.removeAt(stack.lastIndex) }
            composeRule.waitForIdle()
        }
        if (edge) {
            composeRule.runOnIdle { peek.start(b.id, a.id, NavigationEvent.EDGE_LEFT) }
            composeRule.waitForIdle()
            assertTrue(assertNotNull(origins.morphState).isMatchFound, "B must still match its card in A")
        }

        // A fade alone keeps the blue page full size and then reveals the small card at once.
        // A shared-element return must draw blue bounds between those two sizes.
        composeRule.mainClock.autoAdvance = false
        composeRule.runOnIdle {
            peek.committed = edge
            stack.removeAt(stack.lastIndex)
        }
        val bottoms = mutableListOf<Int>()
        var screenHeight = 0
        repeat(40) {
            composeRule.mainClock.advanceTimeByFrame()
            val image = composeRule.onRoot().captureToImage()
            screenHeight = image.height
            val pixels = image.toPixelMap()
            bottoms += (image.height - 1 downTo 0 step 4).firstOrNull { y ->
                val color = pixels[image.width / 6, y]
                color.blue > color.red + 0.1f
            } ?: 0
        }
        assertTrue(
            bottoms.filter { it > cardHeight + 20 && it < screenHeight * 0.85f }.distinct().size >= 5,
            "The shared return ended before drawing a full shrink animation: $bottoms",
        )
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
    }
}
