package oolong.client.ui.components

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import oolong.client.R
import oolong.client.data.link.postLink
import oolong.client.data.settings.SettingKeys
import oolong.client.data.settings.settingAsState
import oolong.client.model.Post
import oolong.client.model.SubPost
import oolong.client.ui.designsystem.ContextMenuItem
import oolong.client.ui.designsystem.theme.Symbols
import oolong.client.util.TiebaUtil

enum class PostCopyAction(@param:StringRes val title: Int) {
    Full(R.string.copy_full_text),
    Select(R.string.copy_select_text),
    FullWithLink(R.string.copy_full_with_link),
    ;

    companion object {
        fun of(value: String): PostCopyAction = entries.firstOrNull { it.name == value } ?: Select
    }
}

@Immutable
class PostCopyMenuLabels(
    val defaultAction: PostCopyAction,
    val full: String,
    val select: String,
    val fullWithLink: String,
) {
    fun label(action: PostCopyAction): String = when (action) {
        PostCopyAction.Full -> full
        PostCopyAction.Select -> select
        PostCopyAction.FullWithLink -> fullWithLink
    }
}

@Composable
fun postCopyMenuLabels(): PostCopyMenuLabels {
    val default by settingAsState(SettingKeys.DefaultPostCopyAction)
    return PostCopyMenuLabels(
        PostCopyAction.of(default),
        stringResource(PostCopyAction.Full.title),
        stringResource(PostCopyAction.Select.title),
        stringResource(PostCopyAction.FullWithLink.title),
    )
}

/** The row runs the default action; its arrow opens every copy action. */
fun postCopyMenuItem(labels: PostCopyMenuLabels, onCopy: (PostCopyAction) -> Unit): ContextMenuItem =
    ContextMenuItem(
        Symbols.ContentCopy,
        labels.label(labels.defaultAction),
        children = PostCopyAction.entries.map { action ->
            ContextMenuItem(
                Symbols.ContentCopy,
                labels.label(action),
                selected = action == labels.defaultAction,
            ) { onCopy(action) }
        },
        childrenOnArrow = true,
    ) { onCopy(labels.defaultAction) }

/** Null means to show the text picker. A comment never takes its parent floor's title. */
internal fun postCopyText(action: PostCopyAction, threadId: Long, post: Post, subPost: SubPost? = null): String? {
    if (action == PostCopyAction.Select) return null
    val link = postLink(threadId, post.id, subPost?.id ?: 0)
    val content = postContentCopyText(subPost?.content ?: post.content)
    if (action == PostCopyAction.Full) return content
    return listOfNotNull(
        post.title.takeIf { subPost == null && post.floor == 1 && it.isNotEmpty() },
        link,
        content.takeIf { it.isNotEmpty() },
    ).joinToString("\n")
}

fun copyPost(context: Context, sheets: CopySheets?, action: PostCopyAction, threadId: Long, post: Post, subPost: SubPost? = null) {
    val text = postCopyText(action, threadId, post, subPost)
    if (text == null) sheets?.show(subPost?.content ?: post.content) else TiebaUtil.copyText(context, text)
}
