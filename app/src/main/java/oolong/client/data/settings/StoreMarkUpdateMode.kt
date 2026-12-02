package oolong.client.data.settings

import androidx.annotation.StringRes
import oolong.client.R

/** Whether leaving a saved thread moves its saved reading position. */
enum class StoreMarkUpdateMode(@param:StringRes val title: Int) {
    Auto(R.string.store_update_auto),
    Never(R.string.store_update_never),
    Ask(R.string.store_update_ask),
    ;

    companion object {
        fun of(value: String): StoreMarkUpdateMode = entries.firstOrNull { it.name == value } ?: Ask
    }
}
