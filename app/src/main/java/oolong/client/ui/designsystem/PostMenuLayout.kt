package oolong.client.ui.designsystem

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import kotlin.math.min

internal data class PostMenuLayout(
    val element: IntRect,
    val post: IntRect,
    val elementAbove: Boolean,
    val postAbove: Boolean,
)

/** Both sizes are measured at their own width, before either menu starts scrolling. */
internal fun layoutPostMenus(
    safe: IntRect,
    finger: IntOffset,
    element: IntSize,
    post: IntSize,
    fingerGap: Int,
    menuGap: Int,
    rowHeight: Int,
): PostMenuLayout {
    val narrow = min(element.width, post.width)
    val wide = maxOf(element.width, post.width)
    val narrowLeft = (finger.x - narrow / 2).coerceIn(safe.left, safe.right - narrow)
    val wideLeft = if (narrowLeft + wide <= safe.right) narrowLeft else maxOf(safe.left, narrowLeft + narrow - wide)
    val elementLeft = if (element.width == narrow) narrowLeft else wideLeft
    val postLeft = if (post.width == narrow) narrowLeft else wideLeft

    val upperEdge = (finger.y - fingerGap).coerceIn(safe.top, safe.bottom)
    val lowerEdge = (finger.y + fingerGap).coerceIn(safe.top, safe.bottom)
    val above = upperEdge - safe.top
    val below = safe.bottom - lowerEdge
    val elementAbove = element.height > below
    // Keep the element next to the finger. On a short screen leave at least one
    // row for each menu, even if the pair has to move closer to the finger.
    val gap = min(menuGap, safe.height / 3)
    val minimum = min(rowHeight, (safe.height - gap) / 2)
    val room = if (elementAbove) above else below
    val otherRoom = if (elementAbove) below else above
    val opposite = post.height <= otherRoom && post.height + gap + minimum <= safe.height
    val postAbove = if (opposite) !elementAbove else elementAbove
    val available = maxOf(room, if (opposite) minimum else 2 * minimum + gap)
    val elementHeight = min(element.height, if (opposite) available else available - gap - minimum)
    val postHeight = if (opposite) post.height else min(post.height, available - elementHeight - gap)
    val beyond = if (opposite) 0 else gap + postHeight
    val elementTop = if (elementAbove) {
        maxOf(safe.top + beyond, upperEdge - elementHeight)
    } else {
        minOf(safe.bottom - beyond - elementHeight, lowerEdge)
    }
    val postTop = when {
        opposite && postAbove -> upperEdge - postHeight
        opposite -> lowerEdge
        postAbove -> elementTop - gap - postHeight
        else -> elementTop + elementHeight + gap
    }
    return PostMenuLayout(
        element = IntRect(IntOffset(elementLeft, elementTop), IntSize(element.width, elementHeight)),
        post = IntRect(IntOffset(postLeft, postTop), IntSize(post.width, postHeight)),
        elementAbove = elementAbove,
        postAbove = postAbove,
    )
}
