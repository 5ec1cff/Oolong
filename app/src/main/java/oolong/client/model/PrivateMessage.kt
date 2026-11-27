package oolong.client.model

import androidx.compose.runtime.Immutable

/** A private message, sent by the user or by the other side of the conversation. */
@Immutable
data class PrivateMessage(
    val id: Long,
    val peerId: Long,
    val fromMe: Boolean,
    val content: Content,
    /** Unix time in seconds. */
    val time: Long,
) {
    @Immutable
    sealed interface Content {
        data class Text(val text: String) : Content

        /** At [url], up to 900 px on its longer side; the size is 0 when unknown. */
        data class Picture(val url: String, val width: Int, val height: Int) : Content

        /** A note from the server inside the conversation, not written by either side. */
        data class Tip(val text: String) : Content
    }
}

/** A conversation as the list of them shows it: who with, the newest message, how many unread. */
@Immutable
data class PrivateChat(
    val peer: User,
    val last: PrivateMessage,
    val unread: Int,
)
