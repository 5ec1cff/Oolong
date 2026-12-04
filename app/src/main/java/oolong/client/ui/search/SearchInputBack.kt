package oolong.client.ui.search

import android.os.Build
import android.view.KeyEvent
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreInterceptKeyBeforeSoftKeyboard
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import oolong.client.R
import oolong.client.navigation.LocalIsTopEntry
import oolong.client.ui.designsystem.LocalContextMenus
import oolong.client.ui.designsystem.NativeTextFieldPreIme

/** Lets an empty search close before the IME takes back to hide itself. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Modifier.exitSearchOnImeBack(enabled: Boolean, onBack: () -> Unit): Modifier {
    val active = enabled && LocalIsTopEntry.current && LocalContextMenus.current?.request == null
    val view = LocalView.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val exit by rememberUpdatedState {
        keyboard?.hide()
        focus.clearFocus()
        onBack()
    }
    val imeVisible = WindowInsets.isImeVisible
    DisposableEffect(view, active, imeVisible) {
        // Android 13 IMEs register at the default priority, bypassing pre-IME key dispatch
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && active && imeVisible) {
            val dispatcher = view.findOnBackInvokedDispatcher()
            val callback = OnBackInvokedCallback { exit() }
            dispatcher?.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_OVERLAY, callback)
            onDispose { dispatcher?.unregisterOnBackInvokedCallback(callback) }
        } else {
            onDispose { }
        }
    }
    val back = remember(active) { PreImeBackPress() }
    DisposableEffect(view, active, back) {
        val handler = NativeTextFieldPreIme { active && back.onKeyEvent(it, exit) }
        if (active) view.setTag(R.id.native_text_field_pre_ime, handler)
        onDispose {
            if (view.getTag(R.id.native_text_field_pre_ime) === handler) view.setTag(R.id.native_text_field_pre_ime, null)
        }
    }
    return onPreInterceptKeyBeforeSoftKeyboard { active && back.onKeyEvent(it.nativeKeyEvent, exit) }
}

/** Tracks a full back press, so a cancelled press never closes search. */
internal class PreImeBackPress {
    private var pressed = false

    fun onKeyEvent(event: KeyEvent, onBack: () -> Unit): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_BACK) return false
        return when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount == 0) pressed = true
                pressed
            }
            KeyEvent.ACTION_UP -> {
                val handled = pressed
                pressed = false
                if (handled && !event.isCanceled) onBack()
                handled
            }
            else -> false
        }
    }
}
