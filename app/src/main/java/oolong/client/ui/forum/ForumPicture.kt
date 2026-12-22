package oolong.client.ui.forum

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import oolong.client.ui.components.ContentImage
import oolong.client.ui.components.shouldLoadImage
import oolong.client.ui.designsystem.theme.ThemeUtil
import oolong.client.ui.designsystem.window.rememberSystemUiController
import oolong.core.designsystem.theme.Motion

/** The picture a forum has set for its page: whether to leave room for it, and whether it is in. */
@Stable
internal class ForumPictureState(val url: String?, private val loaded: MutableState<Boolean?>) {
    /** There is a picture, on its way or in; one that fails gives its room back. */
    val expected: Boolean get() = url != null && loaded.value != false

    val shown: Boolean get() = url != null && loaded.value == true

    fun onLoaded(success: Boolean) {
        loaded.value = success
    }
}

/** The state of the picture at [url]; there is none while the data-saving setting holds pictures back. */
@Composable
internal fun rememberForumPicture(url: String?): ForumPictureState {
    val context = LocalContext.current
    val allowed = remember(url) { url?.takeIf { shouldLoadImage(context, skipNetworkCheck = false) } }
    // Saved, so it is there from the first frame on the way back from a thread
    val loaded = rememberSaveable(allowed) { mutableStateOf<Boolean?>(null) }
    return remember(allowed, loaded) { ForumPictureState(allowed, loaded) }
}

/**
 * The forum's picture from the top of the screen, melting into the page where the header's avatar
 * and name are, [barBottom] being where the bar's rows end. Black over its top keeps the bar's
 * white buttons clear of a light picture.
 */
@Composable
internal fun ForumPicture(state: ForumPictureState, barBottom: Dp) {
    val url = state.url ?: return
    val shown by animateFloatAsState(if (state.shown) 1f else 0f, Motion.fadeIn(), label = "forumPicture")
    ContentImage(
        imageUri = url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        onSuccess = { state.onLoaded(true) },
        onError = { state.onLoaded(false) },
        modifier = Modifier
            .fillMaxWidth()
            .height(barBottom + PictureBelowBar)
            .graphicsLayer {
                alpha = shown
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithCache {
                val shadeSize = Size(size.width, (barBottom + ShadeBelowBar).toPx())
                val shade = Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.6f),
                    0.6f to Color.Black.copy(alpha = 0.35f),
                    1f to Color.Transparent,
                    endY = shadeSize.height,
                )
                val melt = Brush.verticalGradient(0.4f to Color.Black, 0.88f to Color.Transparent)
                onDrawWithContent {
                    drawContent()
                    drawRect(shade, size = shadeSize)
                    drawRect(melt, blendMode = BlendMode.DstIn)
                }
            },
    )
}

/** Has the status bar's icons light while the page is the one in front. */
@Composable
internal fun LightStatusBarIcons() {
    val controller = rememberSystemUiController()
    LifecycleResumeEffect(controller) {
        controller.setStatusBarColor(Color.Transparent, darkIcons = false)
        onPauseOrDispose { controller.setStatusBarColor(Color.Transparent, darkIcons = ThemeUtil.isStatusBarFontDark()) }
    }
}

/** How much further down the header starts under a picture. */
internal val PictureRoom = 80.dp

/** The page's colour around the avatar, where it meets the picture. */
internal val AvatarRing = 3.dp

/** How far below the bar the picture and the black over it go. */
private val PictureBelowBar = 138.dp
private val ShadeBelowBar = 28.dp
