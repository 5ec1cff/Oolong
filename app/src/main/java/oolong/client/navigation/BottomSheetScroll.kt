package oolong.client.navigation

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Velocity

internal val LocalBottomSheetScroll = staticCompositionLocalOf<BottomSheetScroll?> { null }

/**
 * Touch behavior to preserve when changing or rebasing the replies sheet:
 *
 * - Content scrolls normally. Its remaining fling velocity at either edge must not move the
 *   sheet or make the sheet take over the next content gesture.
 * - A downward drag can reach the content's top and continue into dragging the sheet without
 *   lifting the finger first.
 * - Once the sheet takes over, it owns the rest of that gesture and keeps following downward
 *   movement. Reversing upward can raise the sheet, but reaching its top must not start scrolling
 *   or flinging content.
 * - A new gesture can scroll content again. The handle only drags the sheet when content is at
 *   rest at the top.
 */
@Stable
internal class BottomSheetScroll {
    var list: LazyListState? by mutableStateOf(null)
    private var pressed by mutableStateOf(false)
    private var canPull by mutableStateOf(false)
    private var pulling by mutableStateOf(false)

    private val atTop: Boolean get() = list?.let { !it.canScrollBackward && !it.isScrollInProgress } ?: true
    val enabled: Boolean get() = if (pressed || pulling) canPull else atTop

    fun down() {
        canPull = atTop
        pulling = false
        pressed = true
    }

    fun up() {
        pressed = false
    }

    val connection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            // The parent raises the sheet first. Keep any remaining upward drag out of content
            if (source == NestedScrollSource.UserInput && pulling && available.y < 0f) return Offset(0f, available.y)
            return Offset.Zero
        }

        // An upward release must not fling content after the sheet reaches the top
        override suspend fun onPreFling(available: Velocity): Velocity =
            if (pulling && available.y < 0f) Velocity(0f, available.y) else Velocity.Zero

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (source != NestedScrollSource.UserInput) return Offset.Zero
            if (!pulling && consumed.y != 0f && list?.canScrollBackward == true) canPull = false
            // Only a finger still dragging down can hand the gesture over, never a content fling
            if (pressed && available.y > 0f && list?.canScrollBackward != true) {
                canPull = true
                pulling = true
            }
            return if (canPull) Offset.Zero else Offset(0f, available.y)
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
            if (canPull && pulling) Velocity.Zero else Velocity(0f, available.y)
    }
}

internal fun Modifier.watchSheetGesture(scroll: BottomSheetScroll): Modifier = pointerInput(scroll) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        // Read the list before it handles the touch and stops a fling
        scroll.down()
        try {
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
            } while (event.changes.any { it.pressed })
        } finally {
            scroll.up()
        }
    }
}

/** The list keeps its fling, while a downward touch drag can pass to the sheet at the top. */
@Composable
internal fun Modifier.bottomSheetScroll(state: LazyListState): Modifier {
    val sheet = LocalBottomSheetScroll.current ?: return this
    DisposableEffect(sheet, state) {
        sheet.list = state
        onDispose { if (sheet.list === state) sheet.list = null }
    }
    return nestedScroll(sheet.connection)
}
