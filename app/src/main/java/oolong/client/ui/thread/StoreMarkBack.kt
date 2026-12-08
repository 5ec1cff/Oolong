package oolong.client.ui.thread

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.Checkbox
import androidx.compose.material.CheckboxDefaults
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import oolong.client.R
import oolong.client.data.settings.SettingKeys
import oolong.client.data.settings.StoreMarkUpdateMode
import oolong.client.data.settings.rememberSettings
import oolong.client.model.Post
import oolong.client.navigation.transition.LocalFullScreenBack
import oolong.client.ui.designsystem.CheckboxRowInset
import oolong.client.ui.designsystem.Dialog
import oolong.client.ui.designsystem.DialogNegativeButton
import oolong.client.ui.designsystem.DialogPositiveButton
import oolong.client.ui.designsystem.MyBackHandler
import oolong.client.ui.designsystem.rememberDialogState
import oolong.client.ui.designsystem.theme.ExtendedTheme
import oolong.core.designsystem.theme.TextStyles

/** Handles system back and returns the same action for the toolbar, with a dialog when needed. */
@Composable
internal fun rememberStoreMarkBack(
    enabled: Boolean,
    update: () -> Post?,
    onUpdate: (Long) -> Unit,
    onBack: () -> Unit,
): () -> Unit {
    val settings = rememberSettings()
    val dialog = rememberDialogState()
    // Keep the floor and post id with the dialog across recreation.
    var offeredId by rememberSaveable { mutableStateOf<Long?>(null) }
    var offeredFloor by rememberSaveable { mutableIntStateOf(0) }
    var rememberChoice by rememberSaveable { mutableStateOf(false) }
    var answered by rememberSaveable { mutableStateOf(false) }
    val swipe = LocalFullScreenBack.current
    val back: () -> Unit = {
        val post = if (enabled) update() else null
        if (post == null) onBack() else when (StoreMarkUpdateMode.of(settings[SettingKeys.AutoUpdateStore])) {
            StoreMarkUpdateMode.Auto -> onUpdate(post.id)
            StoreMarkUpdateMode.Never -> onBack()
            StoreMarkUpdateMode.Ask -> {
                offeredId = post.id
                offeredFloor = post.floor
                answered = false
                rememberChoice = false
                dialog.show()
            }
        }
    }
    // Other threads keep navigation's own back gesture, which peeks at the page below
    MyBackHandler(enabled = enabled, onBack = back)
    fun answer(confirmed: Boolean) {
        answered = true
        if (rememberChoice) {
            settings[SettingKeys.AutoUpdateStore] = if (confirmed) StoreMarkUpdateMode.Auto.name else StoreMarkUpdateMode.Never.name
        }
        if (confirmed) offeredId?.let(onUpdate) ?: onBack() else onBack()
    }
    Dialog(
        dialogState = dialog,
        onBack = {
            answered = true
            onBack()
        },
        onDismiss = { if (!answered && swipe?.hidden == true) onBack() },
        buttons = {
            DialogPositiveButton(text = stringResource(R.string.button_sure_default), onClick = { answer(true) })
            DialogNegativeButton(text = stringResource(R.string.button_cancel), onClick = { answer(false) })
        },
    ) {
        val colors = ExtendedTheme.colors
        Text(
            text = stringResource(R.string.message_update_collect_mark, offeredFloor),
            style = MaterialTheme.typography.body1,
            color = colors.text,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(horizontal = CheckboxRowInset, vertical = 4.dp)
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .toggleable(value = rememberChoice, role = Role.Checkbox, onValueChange = { rememberChoice = it }),
        ) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Checkbox(
                    checked = rememberChoice,
                    onCheckedChange = null,
                    colors = CheckboxDefaults.colors(checkedColor = colors.emphasis, uncheckedColor = colors.textSecondary),
                )
            }
            Text(text = stringResource(R.string.store_update_remember_choice), style = TextStyles.bodyCompact, color = colors.text)
        }
    }
    return back
}
