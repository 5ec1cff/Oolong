package oolong.client.ui.thread

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import oolong.client.R
import oolong.client.media.ImageUtil
import oolong.client.model.PhotoViewData
import oolong.client.model.PostContent
import oolong.client.model.SubPost
import oolong.client.model.TextSpan
import oolong.client.ui.components.Badge
import oolong.client.ui.components.NetworkImage
import oolong.client.ui.components.rememberSubPostText
import oolong.client.ui.designsystem.theme.Symbols
import oolong.core.designsystem.theme.Corners

/** Keep all pictures in one row at the first picture, with the text on either side. */
@Composable
internal fun SubPostPreviewBody(
    subPost: SubPost,
    isLz: Boolean,
    nameColor: Color,
    photoViewData: (PostContent.Image) -> PhotoViewData?,
    modifier: Modifier = Modifier,
    trailingText: AnnotatedString = AnnotatedString(""),
    text: @Composable (AnnotatedString) -> Unit,
) {
    val images = remember(subPost.content) { subPost.content.filterIsInstance<PostContent.Image>() }
    val firstImage = remember(subPost.content) { subPost.content.indexOfFirst { it is PostContent.Image } }
    val before = remember(subPost, firstImage) {
        if (firstImage < 0) subPost else subPost.copy(content = subPost.content.take(firstImage).toImmutableList())
    }
    val header = rememberSubPostText(before, isLz, nameColor)
    val lastText = if (images.isEmpty()) header else rememberFollowingText(subPost, firstImage, nameColor)
    val last = remember(lastText, trailingText) {
        buildAnnotatedString {
            append(lastText)
            if (trailingText.isNotEmpty()) {
                if (lastText.isNotEmpty()) append("  ")
                append(trailingText)
            }
        }
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (images.isEmpty()) {
            text(last)
        } else {
            text(header)
            SubPostImageRow(images, photoViewData)
            if (last.isNotEmpty()) text(last)
        }
    }
}

/** Leave out picture separators and keep line breaks within the actual text. */
@Composable
private fun rememberFollowingText(subPost: SubPost, firstImage: Int, nameColor: Color): AnnotatedString {
    val blocks = remember(subPost.content, firstImage) {
        subPost.content.drop(firstImage + 1).filterIsInstance<PostContent.Text>().filter { block ->
            block.spans.any { it !is TextSpan.Plain || it.text.isNotBlank() }
        }
    }
    val paragraphs = blocks.map { block ->
        val part = remember(subPost, block) { subPost.copy(content = persistentListOf(block)) }
        val text = rememberSubPostText(part, isLz = false, nameColor = nameColor, withAuthor = false)
        remember(text) {
            val start = text.indexOfFirst { !it.isWhitespace() }
            if (start < 0) AnnotatedString("") else text.subSequence(start, text.indexOfLast { !it.isWhitespace() } + 1)
        }
    }
    return remember(paragraphs) {
        buildAnnotatedString {
            paragraphs.filter { it.isNotEmpty() }.forEachIndexed { index, paragraph ->
                if (index > 0) append('\n')
                append(paragraph)
            }
        }
    }
}

@Composable
private fun SubPostImageRow(images: List<PostContent.Image>, photoViewData: (PostContent.Image) -> PhotoViewData?) {
    val context = LocalContext.current
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(4) { index ->
            val image = images.getOrNull(index)
            if (image == null) {
                Spacer(Modifier.weight(1f))
            } else {
                val url = remember(image) { ImageUtil.getUrl(context, true, image.originUrl, *image.urls.toTypedArray()) }
                Box(modifier = Modifier.weight(1f).aspectRatio(1f).clip(Corners.sm)) {
                    NetworkImage(
                        imageUri = url,
                        contentDescription = stringResource(R.string.desc_image),
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        photoViewData = photoViewData(image),
                    )
                    if (index == 3 && images.size > 4) {
                        Badge(
                            icon = Symbols.Image,
                            text = "+${images.size - 4}",
                            modifier = Modifier.align(Alignment.BottomEnd)
                                .padding(4.dp),
                        )
                    }
                }
            }
        }
    }
}
