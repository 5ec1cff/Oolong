package oolong.client.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import oolong.client.testing.LegacyAppRule
import oolong.client.testing.ScreenshotFrame
import oolong.client.ui.designsystem.LazyLoadHorizontalPager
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
class MainPagerTest {
    @get:Rule
    val legacyApp = LegacyAppRule()

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var main: PagerState
    private lateinit var feed: PagerState

    private fun show(mainPage: Int = 1, feedPage: Int = 0) {
        composeRule.setContent {
            ScreenshotFrame {
                main = rememberPagerState(initialPage = mainPage) { 3 }
                feed = rememberPagerState(initialPage = feedPage) { 3 }
                LazyLoadHorizontalPager(
                    state = main,
                    modifier = Modifier.fillMaxSize(),
                    pageNestedScrollConnection = rememberTabsConnection(main),
                    beyondViewportPageCount = 2,
                ) { page ->
                    if (page == 1) {
                        LazyLoadHorizontalPager(feed, Modifier.fillMaxSize()) { Box(Modifier.fillMaxSize()) }
                    } else {
                        Box(Modifier.fillMaxSize())
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun drag(fraction: Float, duration: Long = 100L, pause: Long = 0L) {
        composeRule.onRoot().performTouchInput {
            val start = Offset(width * if (fraction > 0) 0.15f else 0.85f, centerY)
            down(start)
            repeat(10) { moveTo(start + Offset(width * fraction * (it + 1) / 10, 0f), delayMillis = duration / 10) }
            if (pause > 0) advanceEventTime(pause)
            up()
        }
        composeRule.waitForIdle()
    }

    @Test
    fun `a short fling from the first feed tab opens home`() {
        show()
        drag(0.3f)
        assertEquals(0, main.currentPage)
        assertEquals(0, feed.currentPage)
    }

    @Test
    fun `a short fling from the last feed tab opens messages`() {
        show(feedPage = 2)
        drag(-0.3f)
        assertEquals(2, main.currentPage)
        assertEquals(2, feed.currentPage)
    }

    @Test
    fun `a short slow drag at the boundary still returns to feeds`() {
        show()
        drag(0.3f, duration = 1_000)
        assertEquals(1, main.currentPage)
        assertEquals(0f, main.currentPageOffsetFraction)
    }

    @Test
    fun `holding a short fling before release removes its speed`() {
        show()
        drag(0.3f, pause = 200)
        assertEquals(1, main.currentPage)
    }

    @Test
    fun `a long slow drag at the boundary opens home`() {
        show()
        drag(0.65f, duration = 1_000)
        assertEquals(0, main.currentPage)
    }

    @Test
    fun `an internal tab changes before a new gesture can leave feeds`() {
        show(feedPage = 1)
        drag(0.3f)
        assertEquals(1, main.currentPage)
        assertEquals(0, feed.currentPage)
        drag(0.3f)
        assertEquals(0, main.currentPage)
    }

    @Test
    fun `a gesture from home keeps the feed tab in place`() {
        show(mainPage = 0, feedPage = 1)
        drag(-0.65f, duration = 150)
        assertEquals(1, main.currentPage)
        assertEquals(1, feed.currentPage)
        drag(-0.3f)
        assertEquals(1, main.currentPage)
        assertEquals(2, feed.currentPage)
    }

    @Test
    fun `a gesture from messages keeps the feed tab in place`() {
        show(mainPage = 2, feedPage = 1)
        drag(0.65f, duration = 150)
        assertEquals(1, main.currentPage)
        assertEquals(1, feed.currentPage)
    }

    /** Drags across [share] of the width, over [millis], and lets go; then where both pagers rest. */
    private fun swipe(share: Float, millis: Long = 100): Pair<Int, Int> {
        composeRule.onRoot().performTouchInput {
            val from = Offset(if (share > 0) width * 0.2f else width * 0.8f, centerY)
            down(from)
            for (step in 1..10) moveTo(from + Offset(width * share * step / 10, 0f), delayMillis = millis / 10)
            up()
        }
        composeRule.waitForIdle()
        assertEquals(0f, main.currentPageOffsetFraction)
        assertEquals(0f, feed.currentPageOffsetFraction)
        return main.currentPage to feed.currentPage
    }

    @Test
    fun `a short quick swipe past the first feed opens the tab before`() {
        show(feedPage = 0)
        assertEquals(0 to 0, swipe(0.25f))
    }

    @Test
    fun `a short quick swipe past the last feed opens the tab after`() {
        show(feedPage = 2)
        assertEquals(2 to 2, swipe(-0.25f))
    }

    @Test
    fun `a short slow swipe past the last feed goes back`() {
        show(feedPage = 2)
        assertEquals(1 to 2, swipe(-0.25f, millis = 1_500))
    }

    @Test
    fun `a swipe between feeds stays in their tab`() {
        show(feedPage = 1)
        assertEquals(1 to 0, swipe(0.25f))
    }
}
