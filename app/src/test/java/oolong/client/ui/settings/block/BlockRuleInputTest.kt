package oolong.client.ui.settings.block

import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.core.view.descendants
import oolong.client.R
import oolong.client.model.BlockRule
import oolong.client.model.BlockRule.Condition
import oolong.client.model.BlockRule.Pattern
import oolong.client.testing.LegacyAppRule
import oolong.client.testing.ScreenshotFrame
import oolong.client.ui.designsystem.NativeEditText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "+w393dp-h851dp-xxhdpi")
class BlockRuleInputTest {
    @get:Rule
    val legacyApp = LegacyAppRule()

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `adding a candidate focuses its native field and leaving it empty removes it`() {
        var state by mutableStateOf(BlockRuleState(draft = BlockRule(condition = Condition.Text(Pattern.Words(listOf("剧透")))), now = 0))
        composeRule.setContent {
            ScreenshotFrame {
                BlockRuleScreen(
                    state = state,
                    onBack = {}, onEdit = {}, onJoin = {},
                    onTest = { index, test ->
                        val conditions = state.conditions!!
                        val changed = conditions.copy(tests = conditions.tests.mapIndexed { i, old -> if (i == index) test else old })
                        state = state.copy(draft = state.draft!!.copy(condition = changed.toCondition()))
                    },
                    onAddTest = {}, onRemoveTest = {}, onExpiry = {}, onSave = {}, onDelete = {},
                )
            }
        }
        fun fields() = (composeRule.activity.window.decorView as ViewGroup).descendants.filterIsInstance<NativeEditText>().toList()
        composeRule.runOnIdle { assertTrue(fields().single().requestFocus()) }
        composeRule.onNodeWithContentDescription(composeRule.activity.getString(R.string.rule_add_alternative_description)).performClick()
        composeRule.runOnIdle {
            assertEquals(2, fields().size)
            assertTrue(fields()[1].hasFocus(), "The new candidate must be ready to type into")
            fields()[1].setText("结局")
        }
        composeRule.runOnIdle {
            assertEquals(listOf("剧透", "结局"), state.conditions!!.tests.single().values.map { it.typedValue })
            fields()[1].setText("")
        }
        composeRule.runOnIdle { fields()[0].requestFocus() }
        composeRule.runOnIdle {
            assertEquals(1, fields().size)
            assertTrue(fields().single().hasFocus())
            assertEquals(listOf("剧透"), state.conditions!!.tests.single().values.map { it.typedValue })
        }
    }
}
