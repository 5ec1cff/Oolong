package oolong.client.navigation.transition

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.rememberLifecycleOwner
import androidx.navigation3.scene.OverlayScene
import androidx.navigation3.scene.Scene
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import kotlinx.coroutines.flow.collectLatest
import kotlin.coroutines.coroutineContext
import kotlin.reflect.KClass

/** A scene by its class and key: recalculated for the same pages, a scene is still the same one. */
data class SceneKey(val type: KClass<*>, val key: Any) {
    constructor(scene: Scene<*>) : this(scene::class, scene.key)
}

/**
 * How the display moves from one scene to another: the content transform, whose animations must
 * all be [PageTransitions.seeked], as the display plays them by fraction; [drive], what takes
 * that fraction from 0 to 1; and [zIndex], where the scene coming in goes against the one going.
 */
class PageTransition(
    val transform: AnimatedContentTransitionScope<SceneKey>.() -> ContentTransform,
    val drive: FiniteAnimationSpec<Float>,
    val zIndex: Float,
    /**
     * For a peek: how far the transition itself goes as the peek grows to its furthest, so that
     * letting go carries on the same motion; 0 for a peek the page's frame draws on its own.
     */
    val peekReach: Float = 0f,
)

/**
 * Shows [scenes], with overlays above, moving between them as [transitionFor] describes. What
 * Navigation 3's NavDisplay does, but every transition runs on one fraction that a spring of its
 * own drives, so whatever is told by that transition (slides, the page dim, shared elements)
 * moves as one, and back while pages move turns them round from where they are, as fast as they
 * go, instead of playing the opening backwards.
 *
 * While [peek] holds a peek, the scene under the top one is brought in at a fraction of 0, so it
 * is laid out underneath; [transitionFor] is told, so pages can stay where they are.
 */
@Composable
fun <T : Any> PageDisplay(
    scenes: PageScenes<T>,
    peek: PagePeek?,
    modifier: Modifier = Modifier,
    onShown: (List<Scene<T>>) -> Unit = {},
    swipeEnabled: Boolean = false,
    onSwipeBack: () -> Unit = {},
    transitionFor: (from: Scene<T>, to: Scene<T>, peek: Boolean) -> PageTransition,
) {
    val swipe = LocalFullScreenBack.current
    val current = scenes.currentScene
    val under = scenes.previousScenes.lastOrNull()
    val swiping = swipe?.topKey == current.key && swipe.holding && !swipe.cancelled && under != null
    val peeking = swiping || (peek != null && peek.holding && !peek.committed && peek.topKey == current.key && under != null)
    val wanted = SceneKey(if (peeking) under!! else current)
    LaunchedEffect(current.key) {
        if (swipe?.holding == true && swipe.topKey != current.key && !swipe.hidden) swipe.reset()
    }

    // The latest scene for each key, kept while a transition still shows it. The one underneath
    // is kept too, for a peek, unless it shares the key of the current one, as the panes side by
    // side do, when the current one is what shows
    val known = remember { mutableStateMapOf<SceneKey, Scene<T>>() }
    if (under != null && SceneKey(under) != SceneKey(current) && known[SceneKey(under)] !== under) {
        known[SceneKey(under)] = under
    }
    if (known[SceneKey(current)] !== current) known[SceneKey(current)] = current

    val state = remember { SeekableTransitionState(wanted) }
    val transition = rememberTransition(state, label = "Pages")
    val fraction = remember { Fraction() }
    val segment = remember { Segment() }
    val zIndices = remember { mutableStateMapOf(wanted to 0f) }

    // How fast the transition moves while it plays by itself, for turning it round from that pace.
    // Sampled only then: waiting on every frame keeps the frame clock, and the CPU, awake
    LaunchedEffect(state) {
        snapshotFlow { fraction.played }.collectLatest { playing ->
            if (!playing) return@collectLatest
            var last = state.fraction
            var lastTime = withFrameNanos { it }
            while (true) {
                val time = withFrameNanos { it }
                val now = state.fraction
                val dt = (time - lastTime) / 1_000_000_000f
                if (dt > 0f && state.currentState != state.targetState) fraction.velocity = (now - last) / dt
                last = now
                lastTime = time
            }
        }
    }
    // Keyed on the peek too: letting go of one wants the same scene, now to be gone through
    LaunchedEffect(wanted, peeking, swipe?.cancelled) {
        val from = state.currentState
        val to = state.targetState
        // After a transition that played by itself, pick up from where it got to
        if (fraction.played) {
            fraction.value = state.fraction
            fraction.played = false
        }
        if (swipe?.cancelled == true && swipe.topKey == current.key) {
            state.snapTo(wanted)
            // Keep shared elements disabled while the settled scene takes its place.
            withFrameNanos { }
            swipe.reset()
        } else if (swipe?.hidden == true && swipe.topKey != current.key) {
            state.snapTo(wanted)
            swipe.reset()
        } else when (wanted) {
            // Going on, or settled with the scene recalculated
            to -> {
                segment.turningRound = false
                val releaseSpeed = if (peek != null && peek.committed) peek.releaseSpeed else 0f
                if (from != to && releaseSpeed > 0f) {
                    // Let go of a peek, the page slides out at the finger's pace
                    fraction.velocity = releaseSpeed
                    state.driveTo(1f, segment.drive, fraction)
                    state.snapTo(wanted)
                } else if (from != to) {
                    state.play(wanted, segment.drive, fraction)
                }
            }
            // Turning round: driven, from where it is and as fast as it moves, so it carries on a
            // moment before it comes back
            from -> {
                segment.turningRound = true
                state.driveTo(0f, segment.drive, fraction)
                state.snapTo(wanted)
                segment.turningRound = false
            }
            // Somewhere new, from where things are going: a move still under way ends there at
            // once, as only two scenes can move at a time. Left to carry on, the scene it was
            // leaving would move as if it were the one being gone from, the scene it was going
            // to stranded beside it. One being turned round is going back where it came from
            else -> {
                val landing = if (segment.turningRound) from else to
                segment.turningRound = false
                if (from != to) {
                    state.snapTo(landing)
                    // A frame for the scenes to take up where they landed, or the next move
                    // starts them from where they were part way
                    withFrameNanos { }
                }
                val fromScene = known[landing]
                val toScene = known.getValue(wanted)
                val next = if (swiping) {
                    PageTransition({ EnterTransition.None togetherWith ExitTransition.KeepUntilTransitionsFinished }, tween(0), -1f)
                } else fromScene?.let { transitionFor(it, toScene, peeking) }
                segment.transform = next?.transform
                segment.drive = next?.drive ?: segment.drive
                // A page coming in goes over every page still showing, and one coming back under them
                val shownZ = listOf(landing).mapNotNull { zIndices[it] }
                zIndices[wanted] = when {
                    next == null || next.zIndex == 0f -> zIndices[landing] ?: 0f
                    next.zIndex > 0f -> (shownZ.maxOrNull() ?: 0f) + next.zIndex
                    else -> (shownZ.minOrNull() ?: 0f) + next.zIndex
                }
                fraction.value = 0f
                fraction.velocity = 0f
                // Shown at its start first: the first frames of a page never shown before can take
                // long, and played at once the motion would be half over by the time they are drawn
                state.seekTo(0f, wanted)
                val reach = next?.peekReach ?: 0f
                if (peeking && peek != null && reach > 0f) {
                    // The peek is the start of the transition, which goes on from there once let go
                    peek.drawsItself = false
                    snapshotFlow { peek.amount }.collect { amount ->
                        fraction.value = amount * reach
                        state.seekTo(fraction.value)
                    }
                } else if (!peeking) {
                    // A peek waits there for the finger to let go
                    withFrameNanos { }
                    withFrameNanos { }
                    state.play(wanted, segment.drive, fraction)
                }
            }
        }
        // Done with: scenes no longer shown or underneath
        if (state.currentState == state.targetState) {
            val keep = setOf(state.currentState, SceneKey(current)) + scenes.previousScenes.map { SceneKey(it) }
            known.keys.retainAll(keep)
            zIndices.keys.retainAll(keep)
        }
    }

    // Overlays, bottom first. Each entry is drawn by one scene only: overlays first, top down, then
    // the scene coming in, which in a relayout claims the pages it shares with the one going
    val overlayStates = rememberSaveableStateHolder()
    // A back gesture draws an overlay as a page first. Keep the host's state at either position
    val overlaySlots = remember { mutableMapOf<Any, @Composable (Scene<T>) -> Unit>() }
    val sceneContent: @Composable (Scene<T>) -> Unit = { scene ->
        if (scene is OverlayScene<T>) {
            if (scene.entries.any { it.contentKey !in LocalEntriesShownElsewhere.current }) {
                val slot = remember(scene.key) {
                    overlaySlots.getOrPut(scene.key) {
                        movableContentOf { current: Scene<T> ->
                            overlayStates.SaveableStateProvider(current.key) { current.content() }
                        }
                    }
                }
                slot(scene)
            }
        } else {
            scene.content()
        }
    }
    val overlays = remember { mutableStateListOf<OverlayScene<T>>().apply { addAll(scenes.overlayScenes.reversed()) } }
    LaunchedEffect(scenes.overlayScenes) {
        scenes.overlayScenes.reversed().forEach { scene -> if (overlays.none { it.key == scene.key }) overlays.add(scene) }
    }
    SideEffect {
        // Keep the container's state while covered, and drop it once the scene and its exit are gone
        val keep = (scenes.overlayScenes + scenes.previousScenes + overlays).map { it.key }.toSet()
        overlayStates.keys.filterNot { it in keep }.forEach(overlayStates::removeState)
        overlaySlots.keys.retainAll(keep)
    }
    val shown = (overlays.reversed() + listOfNotNull(known[transition.targetState], known[transition.currentState]))
    val elsewhere = buildMap {
        val claimed = mutableSetOf<Any>()
        shown.forEach { scene ->
            putIfAbsent(SceneKey(scene), claimed.toSet())
            claimed.addAll(scene.entries.map { it.contentKey })
        }
    }

    // The pages on screen, coming and going, and the overlays above till they are gone, for what
    // is laid out around them
    val pages = listOfNotNull(known[transition.targetState], known[transition.currentState])
    SideEffect { onShown(overlays.toList() + pages) }

    var contentScope: AnimatedContentScope? = null
    transition.AnimatedContent(
        modifier = modifier.pointerInput(swipe) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (swipe?.settling == true || swipe?.hidden == true) event.changes.forEach { it.consume() }
                }
            }
        },
        transitionSpec = {
            val transform = segment.transform?.invoke(this) ?: PageTransitions.none()
            ContentTransform(
                targetContentEnter = transform.targetContentEnter,
                initialContentExit = transform.initialContentExit,
                targetContentZIndex = zIndices[targetState] ?: 0f,
                sizeTransform = null,
            )
        },
    ) { sceneKey ->
        contentScope = this
        val scene = known[sceneKey] ?: return@AnimatedContent
        // Resumed only once the pages settle, with nothing over them
        val settled = transition.currentState == transition.targetState
        val owner = rememberLifecycleOwner(
            maxLifecycle = if (settled && overlays.isEmpty()) Lifecycle.State.RESUMED else Lifecycle.State.STARTED,
        )
        val cover = remember(sceneKey) { { state.coverOf(sceneKey, known) } }
        CompositionLocalProvider(
            LocalLifecycleOwner provides owner,
            LocalNavAnimatedContentScope provides this,
            LocalEntriesShownElsewhere provides (elsewhere[sceneKey] ?: emptySet()),
            LocalPageCover provides { if (swipe?.holding == true) 0f else cover() },
        ) {
            // A returning overlay can still be the page transition's target for one frame
            if (scene !is OverlayScene<T> || overlays.none { it.key == scene.key }) {
                SwipeBackPage(
                    state = swipe,
                    key = scene.key,
                    enabled = swipeEnabled && scene.key == current.key && settled && scenes.overlayScenes.isEmpty() && peek?.holding != true,
                    root = under == null,
                    onBack = onSwipeBack,
                ) {
                    Box(Modifier.fillMaxSize().drawWithContent {
                        drawContent()
                        if (swipe?.holding == true && !swipe.root && swipe.topKey != scene.key) {
                            drawRect(Color.Black.copy(alpha = swipe.scrimAlpha))
                        }
                    }) { sceneContent(scene) }
                }
            }
        }
    }

    // Overlays above the pages; one taken off the stack stays until it has animated away
    overlays.toList().forEach { overlay ->
        val onTop = scenes.overlayScenes.any { it.key == overlay.key }
        val inBackStack = overlay.entries.all { entry -> scenes.entries.any { it.contentKey == entry.contentKey } }
        if (!onTop && inBackStack) {
            // A page above an overlay only covers it. Do not run its exit callback, which belongs
            // to a pop and can leave it closing when back returns before the animation ends
            LaunchedEffect(overlay.key) { overlays.remove(overlay) }
            return@forEach
        }
        key(overlay.key) {
            val owner = rememberLifecycleOwner(
                maxLifecycle = if (scenes.overlayScenes.firstOrNull()?.key == overlay.key) Lifecycle.State.RESUMED else Lifecycle.State.STARTED,
            )
            CompositionLocalProvider(
                LocalLifecycleOwner provides owner,
                LocalNavAnimatedContentScope provides contentScope!!,
                LocalEntriesShownElsewhere provides (elsewhere[SceneKey(overlay)] ?: emptySet()),
            ) {
                sceneContent(overlay)
            }
            if (!onTop) {
                LaunchedEffect(overlay.key) {
                    overlay.onRemove()
                    overlays.remove(overlay)
                }
            }
        }
    }
}

/**
 * How far the scene of [key] is covered by the one going over it, 0 to 1, by the one fraction
 * every transition plays on: covered as a deeper scene comes, uncovered as the one over it goes,
 * and back again as a transition turned round goes back. Nothing covers it otherwise, as when the
 * scenes cross-fade at the same depth.
 */
private fun SeekableTransitionState<SceneKey>.coverOf(key: SceneKey, known: Map<SceneKey, Scene<*>>): Float {
    val from = currentState
    val to = targetState
    if (from == to) return 0f
    val fromDepth = known[from]?.previousEntries?.size ?: return 0f
    val toDepth = known[to]?.previousEntries?.size ?: return 0f
    return when {
        key == from && toDepth > fromDepth -> fraction
        key == to && toDepth < fromDepth -> 1f - fraction
        else -> 0f
    }
}

/**
 * How far the scene shown here is covered by the one going over it, 0 to 1; read while drawing.
 * See [PageTransitions.PageFrame], which dims a page by it.
 */
val LocalPageCover = staticCompositionLocalOf<() -> Float> { { 0f } }

/** Where the transition under way is, and how fast it moves, kept across interruptions. */
private class Fraction {
    var value = 0f
    var velocity = 0f

    /** Whether the transition plays by itself, so [value] is out of date and [velocity] sampled. */
    var played by mutableStateOf(false)
}

/**
 * Plays the transition on to [target] by [spec], its pace sampled into [fraction] so that turning
 * it round can take up from where it is and how fast it moves.
 */
private suspend fun <S> SeekableTransitionState<S>.play(target: S, spec: FiniteAnimationSpec<Float>, fraction: Fraction) {
    fraction.played = true
    animateTo(target, spec)
    fraction.played = false
    fraction.value = 0f
    fraction.velocity = 0f
}

/**
 * Takes the transition to [target] by [spec], from where [fraction] is and as fast as it moves,
 * seeking every frame. Seeking here, not from another coroutine, keeps every frame's fraction to
 * the transition it was worked out for.
 */
private suspend fun <S> SeekableTransitionState<S>.driveTo(target: Float, spec: FiniteAnimationSpec<Float>, fraction: Fraction) {
    val animation = TargetBasedAnimation(spec, Float.VectorConverter, fraction.value, target, AnimationVector1D(fraction.velocity))
    // At the system's animation scale, so removing animations or slowing them down applies here too
    val scale = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
    if (scale <= 0f) {
        fraction.value = target
        fraction.velocity = 0f
        if (currentState != targetState) seekTo(target.coerceIn(0f, 1f))
        return
    }
    // As if it started a frame ago, so the first frame already moves instead of only telling the time
    val start = withFrameNanos { it } - FrameNanos
    while (true) {
        val time = ((withFrameNanos { it } - start) / scale).toLong()
        val done = animation.isFinishedFromNanos(time)
        fraction.value = if (done) target else animation.getValueFromNanos(time)
        fraction.velocity = if (done) 0f else animation.getVelocityVectorFromNanos(time).value
        if (currentState != targetState) seekTo(fraction.value.coerceIn(0f, 1f))
        if (done) break
    }
}

private const val FrameNanos = 16_666_667L

/** The transition under way: set as it starts, and kept as it is turned round or carried on. */
private class Segment {
    var transform: (AnimatedContentTransitionScope<SceneKey>.() -> ContentTransform)? = null
    var drive: FiniteAnimationSpec<Float> = PageTransitions.drive()

    /** Being turned round, so going back to the scene it started from rather than on to its target. */
    var turningRound = false
}
