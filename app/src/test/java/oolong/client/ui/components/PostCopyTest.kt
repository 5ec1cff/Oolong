package oolong.client.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import kotlinx.collections.immutable.persistentListOf
import oolong.client.model.PostContent
import oolong.client.model.SubPost
import oolong.client.model.TextSpan
import oolong.client.ui.thread.ThreadPreviewData
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
class PostCopyTest {
    private val content = persistentListOf<PostContent>(
        PostContent.Text(persistentListOf(TextSpan.Plain("正文 "), TextSpan.Link("网页", "https://example.com?a=1&b=2"))),
        PostContent.Image("image", persistentListOf(), "", 1, 1, false, 0),
        PostContent.Text(persistentListOf(TextSpan.Emoticon("image_emoticon25", "滑稽"))),
    )
    private val post = ThreadPreviewData.post(1).copy(id = 77, title = "帖子标题", content = content)
    private val body = "正文 [网页](https://example.com?a=1&b=2)\n#(滑稽)"

    @Test
    fun `copy full text takes only content and agrees with the picker`() {
        assertEquals(body, postCopyText(PostCopyAction.Full, 9000, post))
        assertEquals(body, oolong.client.ui.designsystem.WordPickerState(copyPieces(content)).copied)
    }

    @Test
    fun `all copy modes unwrap check links and compare labels against the original address`() {
        val url = "https://example.com?a=1&b=2"
        val check = "https://tieba.baidu.com/mo/q/checkurl?url=https%3A%2F%2Fexample.com%3Fa%3D1%26b%3D2"
        val content = persistentListOf<PostContent>(PostContent.Text(persistentListOf(
            TextSpan.Link("网页", check), TextSpan.Plain(" "), TextSpan.Link(url, check),
            TextSpan.Plain(" "), TextSpan.Link(check, check),
        )))
        val expected = "[网页]($url) $url $url"
        val linkedPost = post.copy(content = content)
        assertEquals(expected, postCopyText(PostCopyAction.Full, 9000, linkedPost))
        assertEquals("帖子标题\nhttps://tieba.baidu.com/p/9000?pid=77#77\n$expected", postCopyText(PostCopyAction.FullWithLink, 9000, linkedPost))
        assertEquals(expected, oolong.client.ui.designsystem.WordPickerState(copyPieces(content)).copied)
        val comment = SubPost(201, post.author, content, time = 0)
        assertEquals(expected, postCopyText(PostCopyAction.Full, 9000, post, comment))
    }

    @Test
    fun `copy text and link includes the title only for the first floor`() {
        assertEquals("帖子标题\nhttps://tieba.baidu.com/p/9000?pid=77#77\n$body", postCopyText(PostCopyAction.FullWithLink, 9000, post))
        assertEquals("https://tieba.baidu.com/p/9000?pid=77#77\n$body", postCopyText(PostCopyAction.FullWithLink, 9000, post.copy(floor = 2)))
    }

    @Test
    fun `copying a comment uses its content and comment link without the floor title`() {
        val comment = SubPost(201, post.author, persistentListOf(PostContent.Text(persistentListOf(TextSpan.Plain("回复")))), time = 0)
        assertEquals("回复", postCopyText(PostCopyAction.Full, 9000, post, comment))
        assertEquals("https://tieba.baidu.com/p/9000?pid=77&cid=201#201\n回复", postCopyText(PostCopyAction.FullWithLink, 9000, post, comment))
    }

    @Test
    fun `selection opens the picker without writing the clipboard while full copy writes at once`() {
        val context = RuntimeEnvironment.getApplication()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("before", "之前的内容"))
        val sheets = CopySheets()

        copyPost(context, sheets, PostCopyAction.Select, 9000, post)
        assertEquals(content, sheets.request!!.content)
        assertEquals("之前的内容", clipboard.primaryClip!!.getItemAt(0).text.toString())
        sheets.request = null

        copyPost(context, sheets, PostCopyAction.Full, 9000, post)
        assertNull(sheets.request)
        assertEquals(body, clipboard.primaryClip!!.getItemAt(0).text.toString())
    }
}
