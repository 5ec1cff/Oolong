package oolong.client.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
class LoadMoreEffectTest {
    @get:Rule
    val legacyApp = LegacyAppRule()

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var list: LazyListState
    private var count by mutableIntStateOf(60)
    private var enabled by mutableStateOf(true)
    private var requests = 0

    private fun show(prefetchItems: Int = 30, height: Dp = 100.dp, onLoad: () -> Unit = { requests++ }) {
        composeRule.setContent {
            ScreenshotFrame {
                list = rememberLazyListState()
                LoadMoreEffect(list, enabled, onLoad, prefetchItems)
                LazyColumn(state = list, modifier = Modifier.width(320.dp).height(200.dp)) {
                    items(count) { Box(Modifier.height(height)) }
                }
            }
        }
    }

    @Test
    fun `load with thirty items remaining rather than waiting for the last screen`() {
        show()
        composeRule.runOnIdle {
            assertEquals(0, requests)
            list.requestScrollToItem(29)
        }
        composeRule.runOnIdle { assertEquals(1, requests) }
    }

    @Test
    fun `tall posts and fast page responses still fill the item buffer`() {
        count = 15
        show(height = 2_000.dp) {
            requests++
            // A cached page can arrive before a Loading state is drawn.
            count += 15
        }
        composeRule.runOnIdle {
            assertEquals(2, requests)
            assertEquals(45, count)
        }
    }

    @Test
    fun `loading errors and the end of data disable automatic requests`() {
        count = 15
        enabled = false
        show()
        composeRule.runOnIdle {
            assertEquals(0, requests)
            enabled = true
        }
        composeRule.runOnIdle {
            assertEquals(1, requests)
            enabled = false
        }
        composeRule.runOnIdle {
            count += 5
            list.requestScrollToItem(10)
        }
        composeRule.runOnIdle { assertEquals(1, requests) }
    }

    @Test
    fun `other lists retain their screen distance policy`() {
        count = 15
        show(prefetchItems = 0)
        composeRule.runOnIdle {
            assertEquals(0, requests)
            list.requestScrollToItem(12)
        }
        composeRule.runOnIdle { assertEquals(1, requests) }
    }
}
