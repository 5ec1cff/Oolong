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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope
import oolong.client.navigation.transition.PageDisplay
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
import kotlin.test.assertEquals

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
    private val keys get() = stack.map { it.key }

    private fun back() {
        navigator.navigateUp()
    }

    private fun open(key: Key) {
        navigator.forPage(thread).navigate(key)
    }

    private fun show() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            ScreenshotFrame {
                BackHandler(enabled = stack.size > 1, onBack = ::back)
                val strategies = remember { listOf(BottomSheetSceneStrategy<NavKey>(::back), PageStrategy()) }
                val entries = stack.map { navKey ->
                    val page = navKey as Page
                    val sheet = page.key is SubPostsSheetKey
                    NavEntry<NavKey>(page, contentKey = page.id, metadata = if (sheet) BottomSheetSceneStrategy.bottomSheet() else emptyMap()) {
                        if (sheet) {
                            Column(Modifier.fillMaxWidth().height(560.dp).verticalScroll(rememberScrollState()).testTag("sheet")) {
                                Text(page.key.toString())
                                Text("Close", Modifier.clickable { navigator.forPage(page).navigateUp() }.padding(16.dp))
                                repeat(40) { Text("Reply $it", Modifier.padding(8.dp)) }
                            }
                        } else {
                            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                Text(page.key.toString())
                                Text("Open first", Modifier.clickable { open(first) }.padding(16.dp))
                                Text("Open second", Modifier.clickable { open(second) }.padding(16.dp))
                            }
                        }
                    }
                }
                PageDisplay(scenes = rememberPageScenes(entries, strategies), peek = null) { _, _, _ ->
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
