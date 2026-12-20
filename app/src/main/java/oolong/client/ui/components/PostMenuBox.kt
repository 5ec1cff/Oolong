package oolong.client.ui.components

import androidx.compose.foundation.Indication
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import oolong.client.ui.designsystem.ContextMenuItem
import oolong.client.ui.designsystem.longPressMenu

/** Actions for the post or reply that contains the pressed picture, link or voice. */
internal val LocalPostMenuItems = compositionLocalOf<() -> List<ContextMenuItem>> { { emptyList() } }

@Composable
internal fun PostMenuBox(
    items: () -> List<ContextMenuItem>,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    indication: Indication? = LocalIndication.current,
    content: @Composable () -> Unit,
) {
    Box(modifier.longPressMenu(postItems = items, onClick = onClick, indication = indication)) {
        CompositionLocalProvider(LocalPostMenuItems provides items, content = content)
    }
}
