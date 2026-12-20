package oolong.client.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLayoutResult
import oolong.client.R
import oolong.client.data.link.originalLink
import oolong.client.ui.designsystem.ContextMenuItem
import oolong.client.ui.designsystem.LocalContextMenus
import oolong.client.ui.designsystem.theme.Symbols
import oolong.client.util.TiebaUtil

/** Leaves taps to the text's links and takes a long press before it can open a link. */
@Composable
internal fun Modifier.postLinkMenu(text: AnnotatedString, layout: () -> TextLayoutResult?): Modifier {
    val menus = LocalContextMenus.current ?: return this
    if (text.getLinkAnnotations(0, text.length).none { it.item is LinkAnnotation.Url }) return this
    val postItems by rememberUpdatedState(LocalPostMenuItems.current)
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val copy = stringResource(R.string.title_copy_link)
    val open = stringResource(R.string.title_open_link)
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    return onGloballyPositioned { coordinates = it }
        .pointerInput(text, menus, context, copy, open) {
            awaitEachGesture {
                // A link's child consumes down in Main, so watch it before that pass
                val down = awaitFirstDown(pass = PointerEventPass.Initial)
                val result = layout() ?: return@awaitEachGesture
                val offset = result.getOffsetForPosition(down.position)
                val link = text.getLinkAnnotations((offset - 1).coerceAtLeast(0), (offset + 1).coerceAtMost(text.length)).firstOrNull { range ->
                    // The nearest caret may be after the character under the finger
                    range.item is LinkAnnotation.Url && (offset - 1..offset).any { index ->
                        index in range.start until range.end && down.position in result.getBoundingBox(index)
                    }
                }?.item as? LinkAnnotation.Url ?: return@awaitEachGesture
                val ended = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    waitForUpOrCancellation(PointerEventPass.Initial)
                    true
                }
                if (ended != null) return@awaitEachGesture
                val at = coordinates?.takeIf { it.isAttached }?.localToWindow(down.position) ?: return@awaitEachGesture
                menus.show(
                    listOf(
                        ContextMenuItem(Symbols.ContentCopy, copy) { TiebaUtil.copyText(context, originalLink(link.url)) },
                        ContextMenuItem(Symbols.Link, open) { link.linkInteractionListener?.onClick(link) },
                    ),
                    anchor = Rect(at, Size.Zero),
                    postItems = postItems(),
                )
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.first()
                    val position = coordinates?.takeIf { it.isAttached }?.localToWindow(change.position) ?: at
                    if (change.pressed) menus.moveFinger(position) else menus.liftFinger(position)
                    // Consume up before the link's click handler sees it
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
            }
        }
}
