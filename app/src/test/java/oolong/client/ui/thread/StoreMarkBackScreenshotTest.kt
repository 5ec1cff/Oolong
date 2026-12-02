package oolong.client.ui.thread

import androidx.compose.material.Button
import androidx.compose.material.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.coroutines.runBlocking
import oolong.client.data.settings.SettingKeys
import oolong.client.data.settings.Settings
import oolong.client.data.settings.StoreMarkUpdateMode
import oolong.client.testing.LegacyAppRule
import oolong.client.testing.ScreenshotFrame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "+w393dp-h851dp-xxhdpi")
@OptIn(ExperimentalRoborazziApi::class)
class StoreMarkBackScreenshotTest {
    @get:Rule
    val legacyApp = LegacyAppRule()

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun ask() {
        runBlocking { Settings.of(RuntimeEnvironment.getApplication()).save(SettingKeys.AutoUpdateStore, StoreMarkUpdateMode.Ask.name) }
        val post = ThreadPreviewData.post(5)
        composeRule.setContent {
            ScreenshotFrame {
                val back = rememberStoreMarkBack(enabled = true, update = { post }, onUpdate = {}, onBack = {})
                Button(onClick = back) { Text("返回") }
            }
        }
        composeRule.onNodeWithText("返回").performClick()
        composeRule.waitForIdle()
        captureScreenRoboImage()
    }
}
