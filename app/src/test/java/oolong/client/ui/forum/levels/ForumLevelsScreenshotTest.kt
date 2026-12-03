package oolong.client.ui.forum.levels

import androidx.compose.ui.test.junit4.createComposeRule
import kotlinx.collections.immutable.toImmutableList
import oolong.client.arch.LoadState
import oolong.client.model.ForumLevel
import oolong.client.testing.LegacyAppRule
import oolong.client.testing.captureScreenshot
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "+w393dp-h851dp-xxhdpi")
class ForumLevelsScreenshotTest {
    @get:Rule
    val legacyApp = LegacyAppRule()

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun loaded() = capture()

    @Test
    fun largeText() {
        RuntimeEnvironment.setFontScale(2f)
        capture()
    }

    @Test
    @Config(qualifiers = "+en")
    fun english() = capture()

    @Test
    fun error() = captureScreenshot {
        ForumLevelsScreen(LoadState.Error(IOException("network")), onRetry = {}, onBack = {})
    }

    private fun capture() = captureScreenshot {
        ForumLevelsScreen(LoadState.Success(ForumLevelsTestData.levels), onRetry = {}, onBack = {})
    }
}

internal object ForumLevelsTestData {
    private val names = listOf("新兵", "列兵", "下士", "中士", "上士", "少尉", "中尉", "上尉", "大尉", "少校", "中校", "上校", "大校", "少将", "中将", "上将", "大将", "元帅")
    private val experience = listOf(1, 5, 15, 30, 50, 100, 200, 500, 1000, 2000, 3000, 6000, 10000, 18000, 30000, 60000, 100000, 300000)
    val levels = names.mapIndexed { index, name -> ForumLevel(index + 1, name, experience[index]) }.toImmutableList()
}
