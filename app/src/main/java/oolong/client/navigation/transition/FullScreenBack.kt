package oolong.client.navigation.transition

import android.app.Activity
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import oolong.client.navigation.LocalIsTopEntry
import oolong.client.ui.designsystem.theme.ExtendedTheme
import kotlin.math.abs

/** The full-screen gesture's tuning values, separate from the system predictive-back preview. */
internal object FullScreenBackDefaults {
    const val CompleteThreshold = 0.25f
    const val FlingVelocityPxPerSecond = 3_500f
    const val InitialScrimTransparency = 0.6f
    const val InitialScrimAlpha = 1f - InitialScrimTransparency

    fun settleDurationMillis(progress: Float, complete: Boolean): Int =
        if (complete) (200 * (1f - progress)).toInt().coerceAtLeast(50)
        else (320 * progress).toInt().coerceAtLeast(120)
}

/** Separate from PagePeek so a full-screen drag does not change the system back animation. */
@Stable
class FullScreenBackState {
    var topKey: Any? by mutableStateOf(null)
        private set
    var offset by mutableFloatStateOf(0f)
        internal set
    var hidden by mutableStateOf(false)
        internal set
    var root by mutableStateOf(false)
        private set
    internal var settling by mutableStateOf(false)

    // The page is home, but its scene must settle before shared elements can resume.
    internal var cancelled by mutableStateOf(false)
    private var width by mutableFloatStateOf(0f)
    val progress: Float get() = if (width > 0f) (offset / width).coerceIn(0f, 1f) else 0f
    val scrimAlpha: Float get() = FullScreenBackDefaults.InitialScrimAlpha * (1f - progress)
    internal fun shouldComplete(velocity: Velocity): Boolean =
        progress > FullScreenBackDefaults.CompleteThreshold ||
            (velocity.x >= FullScreenBackDefaults.FlingVelocityPxPerSecond && velocity.x >= abs(velocity.y))

    internal val holding get() = topKey != null
    internal var prepareRoot: () -> Boolean = { false }
    internal var restoreWindow: () -> Unit = {}
    internal var pageBack: (() -> Unit)? = null
    internal var canLeave: () -> Boolean = { true }
    internal var candidatePointer: PointerId? = null
    internal var yieldedPointer: PointerId? = null
    internal var blockedPointer: PointerId? = null

    internal fun start(key: Any, root: Boolean, width: Float): Boolean {
        if (width <= 0f || holding || !canLeave() || (root && !prepareRoot())) return false
        this.root = root
        this.width = width
        topKey = key
        offset = 0f
        hidden = false
        return true
    }

    internal fun reset() {
        if (root) restoreWindow()
        topKey = null
        offset = 0f
        hidden = false
        root = false
        settling = false
        cancelled = false
    }
}

val LocalFullScreenBack = staticCompositionLocalOf<FullScreenBackState?> { null }

/** The last page moves its window's background too, revealing the activity behind it. */
@Composable
fun FullScreenBackHost(activity: Activity, content: @Composable (Modifier) -> Unit) {
    val state = remember { FullScreenBackState() }
    DisposableEffect(activity, state) {
        state.prepareRoot = {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && activity.setTranslucent(true)
        }
        state.restoreWindow = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !activity.isFinishing) activity.setTranslucent(false)
        }
        onDispose { state.reset() }
    }
    CompositionLocalProvider(LocalFullScreenBack provides state) {
        Box(Modifier.fillMaxSize().drawBehind {
            if (state.root && state.holding) drawRect(Color.Black.copy(alpha = state.scrimAlpha))
        }) {
            content(Modifier.graphicsLayer { if (state.root) translationX = state.offset })
        }
    }
}

/** A full-screen activity without the app's page stack, such as widget setup. */
@Composable
fun FullScreenBackActivity(activity: Activity, onBack: () -> Unit, content: @Composable () -> Unit) {
    FullScreenBackHost(activity) { modifier ->
        val state = checkNotNull(LocalFullScreenBack.current)
        LaunchedEffect(state.cancelled) {
            if (state.cancelled) {
                withFrameNanos { }
                state.reset()
            }
        }
        Box(modifier.fillMaxSize().background(ExtendedTheme.colors.background)) {
            SwipeBackPage(state, key = activity, enabled = true, root = true, onBack = onBack, content = content)
        }
    }
}

@Composable
fun Modifier.swipeBackAtPagerStart(pagerState: PagerState): Modifier =
    swipeBackAtPagerStart { !pagerState.canScrollBackward && !pagerState.isScrollInProgress }

/** Runs the page's own back action after it has slid fully out of sight. */
@Composable
fun FullScreenBackAction(enabled: Boolean = true, onBack: () -> Unit) {
    val state = LocalFullScreenBack.current ?: return
    if (!LocalIsTopEntry.current) return
    val currentEnabled by rememberUpdatedState(enabled)
    val currentBack by rememberUpdatedState(onBack)
    DisposableEffect(state) {
        val action = { currentBack() }
        state.pageBack = action
        state.canLeave = { currentEnabled }
        onDispose {
            if (state.pageBack === action) {
                state.pageBack = null
                state.canLeave = { true }
            }
        }
    }
}

@Composable
internal fun SwipeBackPage(
    state: FullScreenBackState?,
    key: Any,
    enabled: Boolean,
    root: Boolean,
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val currentBack by rememberUpdatedState(onBack)
    val currentEnabled by rememberUpdatedState(enabled)
    var width by remember { mutableFloatStateOf(0f) }
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val edge = with(LocalDensity.current) { 24.dp.toPx() }
    var animation by remember { mutableStateOf<Job?>(null) }
    var dragging by remember { mutableStateOf(false) }
    fun settle(complete: Boolean) {
        if (state == null) return
        animation?.cancel()
        state.settling = true
        animation = scope.launch {
            val value = Animatable(state.offset)
            val duration = FullScreenBackDefaults.settleDurationMillis(state.progress, complete)
            value.animateTo(if (complete) width else 0f, tween(duration)) { state.offset = this.value }
            if (complete) {
                state.settling = false
                state.hidden = true
                (state.pageBack ?: currentBack)()
            } else state.cancelled = true
        }
    }
    // A cancelled saved-position dialog restores the page rather than leaving an empty window.
    BackHandler(enabled = state?.topKey == key && state.hidden) { settle(false) }
    DisposableEffect(key) {
        onDispose {
            animation?.cancel()
        }
    }
    Box(
        Modifier.fillMaxSize()
            .onSizeChanged { width = it.width.toFloat() }
            .onGloballyPositioned { coordinates = it }
            .pointerInput(state, key) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        // Once the page owns a drag, child scroll and click handlers stay out.
                        if (dragging) event.changes.forEach { it.consume() }
                    }
                }
            }
            .pointerInput(state, key, root, edge) {
                if (state == null) return@pointerInput
                val tracker = VelocityTracker()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val start = coordinates?.localToRoot(down.position) ?: down.position
                    if (!currentEnabled || state.holding || !state.canLeave() || down.position.x < edge || down.position.x > size.width - edge || view.blocksSwipeAt(start)) return@awaitEachGesture
                    tracker.addPointerInputChange(down)
                    state.candidatePointer = down.id
                    var owned = false
                    try {
                        while (true) {
                            // Children get first choice, including horizontal scrolling and text selection.
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            // Initial and Main can deliver the same down event. A clickable consumes
                            // down to show a press, which does not mean it owns a horizontal drag.
                            if (!change.previousPressed && change.pressed) continue
                            if (event.changes.size != 1 || state.blockedPointer == down.id) break
                            tracker.addPointerInputChange(change)
                            val position = coordinates?.localToRoot(change.position) ?: change.position
                            val delta = position - start
                            if (!owned) {
                                if (change.isConsumed && state.yieldedPointer != down.id) break
                                if (abs(delta.y) > viewConfiguration.touchSlop || delta.x < -viewConfiguration.touchSlop) break
                                if (delta.x > viewConfiguration.touchSlop) {
                                    if (!state.start(key, root, width)) break
                                    owned = true
                                    dragging = true
                                    state.offset = delta.x.coerceIn(0f, width)
                                }
                            } else {
                                state.offset = delta.x.coerceIn(0f, width)
                            }
                            if (owned) change.consume()
                            if (!change.pressed) {
                                if (owned) {
                                    settle(state.shouldComplete(tracker.calculateVelocity()))
                                    owned = false
                                }
                                break
                            }
                        }
                    } finally {
                        state.candidatePointer = null
                        state.yieldedPointer = null
                        state.blockedPointer = null
                        dragging = false
                        if (owned) settle(false)
                    }
                }
            },
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { if (state?.topKey == key && !state.root) translationX = state.offset }) { content() }
    }
}

/** Inside a pager page, lets rightward drags return when the pager started at its first tab. */
@Composable
fun Modifier.swipeBackAtPagerStart(enabled: () -> Boolean): Modifier {
    val state = LocalFullScreenBack.current ?: return this
    val currentEnabled by rememberUpdatedState(enabled)
    return pointerInput(state) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (state.candidatePointer != down.id) return@awaitEachGesture
            // Only this region blocks page back. Keep that choice even if the drag reaches tab 0.
            if (!currentEnabled()) {
                state.blockedPointer = down.id
                return@awaitEachGesture
            }
            while (true) {
                // Children get first choice before the pager sees this event.
                val event = awaitPointerEvent(PointerEventPass.Main)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.previousPressed && change.pressed) continue
                if (state.candidatePointer != down.id || change.isConsumed || !change.pressed || event.changes.size != 1) break
                val delta = change.position - down.position
                if (abs(delta.y) > viewConfiguration.touchSlop || delta.x < -viewConfiguration.touchSlop) break
                if (delta.x > viewConfiguration.touchSlop) {
                    // Stop the pager before it consumes the drag. The page recognises this handoff.
                    state.yieldedPointer = down.id
                    change.consume()
                    break
                }
            }
        }
    }
}

/** Native editors drag the cursor even when their text fits without horizontal scrolling. */
private fun View.blocksSwipeAt(position: Offset): Boolean {
    val hostLocation = IntArray(2).also(::getLocationOnScreen)
    val x = position.x + hostLocation[0]
    val y = position.y + hostLocation[1]
    fun blocked(view: View): Boolean {
        if (!view.isShown) return false
        val rect = android.graphics.Rect()
        if (!view.getGlobalVisibleRect(rect) || !rect.contains(x.toInt(), y.toInt())) return false
        // The Compose host reports scrollability through semantics. Its children already get
        // first choice through pointer consumption, so only inspect native views here.
        if (view is EditText || (view !== this@blocksSwipeAt && view.canScrollHorizontally(-1))) return true
        return view is ViewGroup && (view.childCount - 1 downTo 0).any { blocked(view.getChildAt(it)) }
    }
    return blocked(rootView)
}
