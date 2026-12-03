package oolong.client.ui.thread

import androidx.compose.ui.text.AnnotatedString
import kotlinx.collections.immutable.persistentListOf
import oolong.client.model.PostContent
import oolong.client.model.TextSpan
import oolong.client.ui.components.wordsAround
import kotlin.test.Test
import kotlin.test.assertEquals

class ReplyWordsTest {
    private val picture = PostContent.Image("", persistentListOf(), "", 1, 1, showOriginButton = false, originSize = 0)

    private fun words(vararg blocks: Any) = blocks.map {
        if (it is String) PostContent.Text(persistentListOf(TextSpan.Plain(it))) else it as PostContent
    }.wordsAround { AnnotatedString((it.spans.single() as TextSpan.Plain).text) }.text

    @Test
    fun `pictures leave no blank lines behind`() {
        assertEquals("看图", words("看图\n", picture, "\n", picture))
        assertEquals("看图\n如上", words("看图\n", picture, "\n", picture, "\n如上"))
        assertEquals("如上", words(picture, "\n如上"))
        assertEquals("", words(picture, "\n", picture))
    }

    @Test
    fun `words either side of a picture stay apart`() {
        assertEquals("左 右", words("左", picture, "右"))
        assertEquals("左\n右", words("左", picture, "\n右"))
    }

    @Test
    fun `words without a picture stay as written`() {
        assertEquals("一\n\n二\n", words("一\n", "\n二\n"))
    }
}
