package oolong.client.ui.designsystem

import android.text.InputType
import android.view.ViewGroup
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.core.view.descendants
import oolong.client.testing.LegacyAppRule
import oolong.client.testing.ScreenshotFrame
import oolong.client.ui.components.SearchBox
import oolong.client.ui.designsystem.NativeFocusRequester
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "+w393dp-h851dp-xxhdpi")
class NativeTextFieldTest {
    @get:Rule
    val legacyApp = LegacyAppRule()

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun input(): NativeEditText = (composeRule.activity.window.decorView as ViewGroup)
        .descendants.filterIsInstance<NativeEditText>().single()

    @Test
    fun `a search hint stays centered without shrinking the native input touch area`() {
        val hint = "搜索帖子、吧或用户"
        composeRule.setContent {
            ScreenshotFrame {
                SearchBox(
                    keyword = "", onKeywordChange = {},
                    placeholder = { Text(hint) },
                    modifier = Modifier.width(320.dp).height(48.dp).testTag("search"),
                )
            }
        }
        val field = composeRule.onNodeWithTag("search").fetchSemanticsNode().boundsInRoot
        val placeholder = composeRule.onNodeWithText(hint).fetchSemanticsNode().boundsInRoot
        assertTrue(placeholder.height < field.height)
        assertEquals(field.center.y, placeholder.center.y, 1f)
        composeRule.runOnIdle { assertEquals(field.height.toInt(), input().height) }
    }

    @Test
    fun `editing in the middle keeps the native selection and IME composing text`() {
        var value by mutableStateOf("前后")
        var unrelated by mutableStateOf(false)
        composeRule.setContent {
            ScreenshotFrame {
                NativeTextField(value, { value = it }, modifier = Modifier.width(if (unrelated) 220.dp else 200.dp))
            }
        }
        composeRule.waitForIdle()
        val view = input()
        lateinit var connection: android.view.inputmethod.InputConnection
        composeRule.runOnIdle {
            view.requestFocus()
            view.setSelection(1)
            connection = assertNotNull(view.onCreateInputConnection(EditorInfo()))
            connection.setComposingText("zhong", 1)
        }
        composeRule.waitForIdle()
        val editable = view.text
        composeRule.runOnIdle { unrelated = true }
        composeRule.runOnIdle {
            assertEquals("前zhong后", value)
            assertSame(editable, view.text)
            assertEquals(6, view.selectionStart)
            assertEquals(1, BaseInputConnection.getComposingSpanStart(assertNotNull(view.text)))
            assertEquals(6, BaseInputConnection.getComposingSpanEnd(assertNotNull(view.text)))
            connection.commitText("中", 1)
        }
        composeRule.runOnIdle {
            assertEquals("前中后", value)
            assertEquals(2, view.selectionStart)
        }
    }

    @Test
    fun `rejected and shortened edits restore the model even when rejection changes no state`() {
        var value by mutableStateOf("12")
        composeRule.setContent {
            ScreenshotFrame {
                NativeTextField(value, { typed -> if (typed.all(Char::isDigit)) value = typed.take(3) }, singleLine = true)
            }
        }
        composeRule.waitForIdle()
        val view = input()
        composeRule.runOnIdle { view.append("x") }
        composeRule.runOnIdle { assertEquals("12", view.text.toString()) }
        composeRule.runOnIdle { view.append("345") }
        composeRule.runOnIdle {
            assertEquals("123", value)
            assertEquals("123", view.text.toString())
            assertTrue(view.selectionStart <= 3)
        }
    }

    @Test
    fun `the picture editor selection is shared with the native field`() {
        var value by mutableStateOf(TextFieldValue("caption", TextRange(7)))
        composeRule.setContent {
            ScreenshotFrame { NativeTextField(value, { value = it }) }
        }
        composeRule.waitForIdle()
        val view = input()
        composeRule.runOnIdle {
            assertEquals(7, view.selectionStart)
            view.setSelection(2, 4)
        }
        composeRule.runOnIdle {
            assertEquals(TextRange(2, 4), value.selection)
            value = value.copy(selection = TextRange(1))
        }
        composeRule.runOnIdle {
            assertEquals(1, view.selectionStart)
            view.text!!.insert(1, "新")
        }
        composeRule.runOnIdle {
            assertEquals("c新aption", value.text)
            assertEquals(value.selection.start, view.selectionStart)
        }
    }

    @Test
    fun `focus requests and IME search action work with the native field`() {
        var submitted = false
        composeRule.setContent {
            val focus = remember { NativeFocusRequester() }
            ScreenshotFrame {
                NativeTextField(
                    "123", {},
                    focusRequester = focus,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { submitted = true }),
                )
            }
            LaunchedEffect(Unit) { focus.requestFocus() }
        }
        composeRule.runOnIdle {
            val view = input()
            assertTrue(view.hasFocus(), "focusable=${view.isFocusable}, touch=${view.isFocusableInTouchMode}, window=${view.hasWindowFocus()}, type=${view.inputType}")
            val info = EditorInfo()
            assertNotNull(view.onCreateInputConnection(info))
            assertEquals(InputType.TYPE_CLASS_NUMBER, info.inputType and InputType.TYPE_MASK_CLASS)
            assertEquals(EditorInfo.IME_ACTION_SEARCH, info.imeOptions and EditorInfo.IME_MASK_ACTION)
            view.onEditorAction(EditorInfo.IME_ACTION_SEARCH)
            assertTrue(submitted)
        }
    }
}
