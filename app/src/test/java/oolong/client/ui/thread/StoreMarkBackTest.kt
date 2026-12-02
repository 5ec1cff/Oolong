package oolong.client.ui.thread

import androidx.activity.ComponentActivity
import androidx.compose.material.Button
import androidx.compose.material.Text
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import kotlinx.coroutines.runBlocking
import oolong.client.data.settings.SettingKeys
import oolong.client.data.settings.Settings
import oolong.client.data.settings.StoreMarkUpdateMode
import oolong.client.model.Post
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
class StoreMarkBackTest {
    @get:Rule
    val legacyApp = LegacyAppRule()

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val mark = ThreadPreviewData.post(5)
    private var update: Post? = mark
    private val updated = mutableListOf<Long>()
    private val modeAtExit = mutableListOf<String>()
    private var exits = 0
    private val settings get() = Settings.of(composeRule.activity)

    private fun open(mode: StoreMarkUpdateMode? = null, enabled: Boolean = true) {
        runBlocking { settings.save(SettingKeys.AutoUpdateStore, mode?.name ?: SettingKeys.AutoUpdateStore.default) }
        fun leave() {
            modeAtExit += settings[SettingKeys.AutoUpdateStore]
            exits++
        }
        composeRule.setContent {
            ScreenshotFrame {
                val back = rememberStoreMarkBack(
                    enabled = enabled,
                    update = { update },
                    onUpdate = {
                        updated += it
                        leave()
                    },
                    onBack = ::leave,
                )
                Button(onClick = back) { Text("返回") }
            }
        }
    }

    @Test
    fun `automatic mode updates on system back without asking`() {
        open(StoreMarkUpdateMode.Auto)
        composeRule.runOnIdle { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        assertEquals(listOf(mark.id), updated)
        assertEquals(1, exits)
        composeRule.onNodeWithText("记住选择").assertDoesNotExist()
    }

    @Test
    fun `never mode leaves from the toolbar without updating or asking`() {
        open(StoreMarkUpdateMode.Never)
        composeRule.onNodeWithText("返回").performClick()
        assertEquals(emptyList(), updated)
        assertEquals(1, exits)
        composeRule.onNodeWithText("记住选择").assertDoesNotExist()
    }

    @Test
    fun `the default asks and an unremembered confirmation leaves the setting alone`() {
        open()
        composeRule.onNodeWithText("返回").performClick()
        composeRule.onNodeWithText("记住选择").assertIsOff()
        composeRule.onNodeWithText("确定").performClick()
        assertEquals(listOf(mark.id), updated)
        assertEquals(listOf(StoreMarkUpdateMode.Ask.name), modeAtExit)
    }

    @Test
    fun `an unremembered cancellation leaves without updating or changing the mode`() {
        open()
        composeRule.onNodeWithText("返回").performClick()
        composeRule.onNodeWithText("取消").performClick()
        assertEquals(emptyList(), updated)
        assertEquals(listOf(StoreMarkUpdateMode.Ask.name), modeAtExit)
    }

    @Test
    fun `remembered confirmation saves automatic mode before leaving and stops future questions`() {
        open()
        composeRule.runOnIdle { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.onNodeWithText("记住选择").performClick()
        composeRule.onNodeWithText("确定").performClick()
        assertEquals(listOf(StoreMarkUpdateMode.Auto.name), modeAtExit)

        composeRule.onNodeWithText("返回").performClick()
        assertEquals(listOf(mark.id, mark.id), updated)
        assertEquals(2, exits)
        composeRule.onNodeWithText("记住选择").assertDoesNotExist()
    }

    @Test
    fun `remembered cancellation saves never mode before leaving and stops future questions`() {
        open()
        composeRule.onNodeWithText("返回").performClick()
        composeRule.onNodeWithText("记住选择").performClick()
        composeRule.onNodeWithText("取消").performClick()
        assertEquals(listOf(StoreMarkUpdateMode.Never.name), modeAtExit)

        composeRule.onNodeWithText("返回").performClick()
        assertEquals(emptyList(), updated)
        assertEquals(2, exits)
        composeRule.onNodeWithText("记住选择").assertDoesNotExist()
    }

    @Test
    fun `dismissing the dialog saves no choice and resets its checkbox on the next question`() {
        open()
        composeRule.onNodeWithText("返回").performClick()
        composeRule.onNodeWithText("记住选择").performClick()
        composeRule.onNode(isDialog()).performTouchInput { click(Offset(centerX, 10f)) }
        assertEquals(StoreMarkUpdateMode.Ask.name, settings[SettingKeys.AutoUpdateStore])
        assertEquals(0, exits)

        composeRule.onNodeWithText("返回").performClick()
        composeRule.onNodeWithText("记住选择").assertIsOff()
    }

    @Test
    fun `an unchanged mark leaves without asking even in ask mode`() {
        update = null
        open()
        composeRule.onNodeWithText("返回").performClick()
        assertEquals(emptyList(), updated)
        assertEquals(1, exits)
        composeRule.onNodeWithText("记住选择").assertDoesNotExist()
    }

    @Test
    fun `a disabled handler keeps toolbar back from updating a mark`() {
        open(enabled = false)
        composeRule.onNodeWithText("返回").performClick()
        assertEquals(emptyList(), updated)
        assertEquals(1, exits)
        composeRule.onNodeWithText("记住选择").assertDoesNotExist()
    }
}
