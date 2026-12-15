package oolong.client.ui.search

import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.activity.ComponentActivity
import androidx.appcompat.widget.AppCompatEditText
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.descendants
import io.mockk.every
import io.mockk.mockk
import io.mockk.spyk
import kotlinx.coroutines.flow.MutableStateFlow
import oolong.client.R
import oolong.client.navigation.Key
import oolong.client.navigation.Navigator
import oolong.client.testing.LegacyAppRule
import oolong.client.testing.ScreenshotFrame
import oolong.client.ui.designsystem.BaseTextField
import oolong.client.ui.designsystem.NativeFocusRequester
import oolong.client.ui.forum.searchpost.ForumSearchPostScreen
import oolong.client.ui.forum.searchpost.ForumSearchPostState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "+w393dp-h851dp-xxhdpi")
class SearchPageTest {
    @get:Rule
    val legacyApp = LegacyAppRule()

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var exits = 0
    private var shown = 0
    private var hidden = 0
    private lateinit var view: View
    private val state = MutableStateFlow(SearchState(forums = SearchPreviewData.forums))
    private val viewModel = mockk<SearchViewModel>(relaxed = true).also { model ->
        every { model.state } returns state
        every { model.search(any()) } answers {
            state.value = state.value.copy(keyword = firstArg<String>().trim())
        }
    }
    private val navigator = object : Navigator {
        override fun navigate(key: Key) = Unit
        override fun navigateUp() {
            exits++
        }
    }
    private val keyboard = object : SoftwareKeyboardController {
        override fun show() {
            shown++
        }

        override fun hide() {
            hidden++
        }
    }

    private fun input(): AppCompatEditText = (composeRule.activity.window.decorView as ViewGroup)
        .descendants.filterIsInstance<AppCompatEditText>().single()

    private fun open(keyword: String = "") {
        composeRule.setContent {
            view = LocalView.current
            ScreenshotFrame {
                CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) {
                    SearchPage(keyword = keyword, navigator = navigator, viewModel = viewModel)
                }
            }
        }
    }

    @Test
    fun `a page opened for a keyword goes back without opening the keyboard`() {
        open(keyword = "test")
        composeRule.runOnIdle { assertFalse(input().hasFocus()) }
        assertEquals(0, shown)

        composeRule.onNodeWithContentDescription(composeRule.activity.getString(R.string.button_back)).performClick()

        assertEquals(1, exits)
    }

    @Test
    fun `returning from forum results opens the keyboard and empty input can exit`() {
        var forum by mutableStateOf(ForumSearchPostState("测试", list = SearchPreviewData.threads.copy(hasMore = false)))
        composeRule.setContent {
            view = LocalView.current
            ScreenshotFrame {
                CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) {
                    ForumSearchPostScreen(
                        state = forum,
                        onBack = { exits++ },
                        onSearch = { forum = forum.copy(keyword = it) },
                        onRefresh = {},
                        onLoadMore = {},
                        onSetOrder = {},
                        onSetOnlyThreads = {},
                        onForget = {},
                        onClearHistory = {},
                        onOpen = {},
                        onOpenUser = {},
                        onOpenQuoted = {},
                        onOpenThread = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val field = input()
        composeRule.runOnIdle {
            assertTrue(field.hasFocus())
            field.append("test")
        }
        composeRule.runOnIdle { field.onEditorAction(EditorInfo.IME_ACTION_SEARCH) }
        composeRule.runOnIdle { assertFalse(field.hasFocus()) }
        val before = shown

        composeRule.runOnIdle { composeRule.activity.onBackPressedDispatcher.onBackPressed() }

        composeRule.runOnIdle { assertTrue(field.hasFocus()) }
        assertTrue(shown > before)
        assertEquals(0, exits)
        composeRule.runOnIdle {
            view.dispatchKeyEventPreIme(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
            view.dispatchKeyEventPreIme(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK))
        }
        assertEquals(1, exits)
    }

    @Test
    fun `typed text in forum search exits before the keyboard takes back`() {
        composeRule.setContent {
            view = LocalView.current
            ScreenshotFrame {
                CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) {
                    ForumSearchPostScreen(
                        state = ForumSearchPostState("测试"),
                        onBack = { exits++ }, onSearch = {}, onRefresh = {}, onLoadMore = {},
                        onSetOrder = {}, onSetOnlyThreads = {}, onForget = {}, onClearHistory = {},
                        onOpen = {}, onOpenUser = {}, onOpenQuoted = {}, onOpenThread = {},
                    )
                }
            }
        }
        composeRule.runOnIdle { input().append("test") }
        composeRule.runOnIdle {
            view.dispatchKeyEventPreIme(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
            view.dispatchKeyEventPreIme(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK))
        }
        assertEquals(1, exits)
        assertEquals(1, hidden)
    }

    @Test
    fun `returning from results focuses the field and shows the keyboard again`() {
        open()
        composeRule.waitForIdle()
        val field = input()
        composeRule.runOnIdle {
            assertTrue(field.hasFocus())
            field.append("test")
        }
        composeRule.runOnIdle { field.onEditorAction(EditorInfo.IME_ACTION_SEARCH) }
        composeRule.runOnIdle { assertFalse(field.hasFocus()) }
        val before = shown

        composeRule.onNodeWithContentDescription(composeRule.activity.getString(R.string.button_back)).performClick()

        composeRule.runOnIdle { assertTrue(field.hasFocus()) }
        assertTrue(shown > before)
        assertEquals(0, exits)
    }

    @Test
    @Config(sdk = [28, 35])
    fun `an empty field exits before back reaches the keyboard`() {
        open()
        composeRule.runOnIdle { assertTrue(input().hasFocus()) }

        composeRule.runOnIdle {
            view.dispatchKeyEventPreIme(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
            view.dispatchKeyEventPreIme(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK))
        }

        assertEquals(1, exits)
        assertEquals(1, hidden)
    }

    @Test
    @Config(sdk = [28, 35])
    fun `typed text exits on the first keyboard back`() {
        open()
        composeRule.runOnIdle { input().append("test") }

        composeRule.runOnIdle {
            view.dispatchKeyEventPreIme(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
            view.dispatchKeyEventPreIme(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK))
        }

        assertEquals(1, exits)
        assertEquals(1, hidden)
    }

    @Test
    @Config(sdk = [33, 35])
    fun `search keeps gesture back ahead of the IME after typing and releases it when disabled`() {
        val callbacks = linkedMapOf<OnBackInvokedCallback, Int>()
        val ime = OnBackInvokedCallback { error("The IME must not take this back gesture") }
        callbacks[ime] = OnBackInvokedDispatcher.PRIORITY_DEFAULT
        val dispatcher = object : OnBackInvokedDispatcher {
            override fun registerOnBackInvokedCallback(priority: Int, callback: OnBackInvokedCallback) {
                callbacks[callback] = priority
            }

            override fun unregisterOnBackInvokedCallback(callback: OnBackInvokedCallback) {
                callbacks.remove(callback)
            }
        }
        val imeView = spyk(View(composeRule.activity))
        every { imeView.findOnBackInvokedDispatcher() } returns dispatcher
        var input by mutableStateOf("")
        var intercept by mutableStateOf(true)
        composeRule.setContent {
            val realView = LocalView.current
            val focus = remember { NativeFocusRequester() }
            ScreenshotFrame {
                CompositionLocalProvider(LocalView provides imeView, LocalSoftwareKeyboardController provides keyboard) {
                    Box(modifier = Modifier.exitSearchOnImeBack(intercept) { exits++ }) {
                        CompositionLocalProvider(LocalView provides realView) {
                            BaseTextField(value = input, onValueChange = { input = it }, focusRequester = focus)
                        }
                    }
                }
            }
            LaunchedEffect(Unit) { focus.requestFocus() }
        }
        composeRule.runOnIdle {
            ViewCompat.dispatchApplyWindowInsets(
                imeView,
                WindowInsetsCompat.Builder()
                    .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, 300))
                    .setVisible(WindowInsetsCompat.Type.ime(), true)
                    .build(),
            )
        }
        composeRule.waitForIdle()
        val callback = callbacks.maxBy { it.value }.key
        assertNotSame(ime, callback)
        assertEquals(OnBackInvokedDispatcher.PRIORITY_OVERLAY, callbacks[callback])
        composeRule.runOnIdle { callback.onBackInvoked() }
        assertEquals(1, exits)

        composeRule.runOnIdle { input = "test" }
        composeRule.waitForIdle()
        assertSame(callback, callbacks.maxBy { it.value }.key)
        composeRule.runOnIdle { callback.onBackInvoked() }
        assertEquals(2, exits)

        composeRule.runOnIdle { intercept = false }
        composeRule.waitForIdle()
        assertSame(ime, callbacks.keys.single())
    }
}
