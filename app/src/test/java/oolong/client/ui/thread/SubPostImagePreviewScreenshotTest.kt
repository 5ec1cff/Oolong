package oolong.client.ui.thread

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import oolong.client.testing.LegacyAppRule
import oolong.client.testing.ScreenshotFrame
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "+w393dp-h851dp-xxhdpi")
class SubPostImagePreviewScreenshotTest {
    @get:Rule
    val legacyApp = LegacyAppRule()

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun loadImages() = SubPostImagePreviewData.installImages()

    @Test
    fun timeline() = capture(classic = false)

    @Test
    fun classic() = capture(classic = true)

    private fun capture(classic: Boolean) {
        composeRule.setContent {
            ScreenshotFrame {
                Column(
                    modifier = Modifier.padding(16.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    for (count in listOf(1, 4, 7)) {
                        Text("$count 张图片")
                        val reply = SubPostImagePreviewData.reply(count)
                        if (classic) {
                            ClassicSubPostLine(
                                reply, isLz = false, photoViewData = { SubPostImagePreviewData.photos(reply, it) },
                                onClick = {}, menuItems = { emptyList() },
                            )
                        } else {
                            SubPostLine(
                                reply, isLz = false, onClick = {}, menuItems = { emptyList() }, onAgree = {}, imagePreviews = true,
                                photoViewData = { SubPostImagePreviewData.photos(reply, it) },
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitUntil { SubPostImagePreviewData.loaded.containsAll(listOf(1, 2, 3, 4)) }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage()
    }
}
