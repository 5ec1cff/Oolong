package oolong.client.data.link

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Test
import kotlin.test.assertEquals

class OriginalLinkTest {
    private fun check(target: String) = "https://tieba.baidu.com/mo/q/checkurl".toHttpUrl().newBuilder()
        .addQueryParameter("url", target).addQueryParameter("urlrefer", "post").build().toString()

    @Test
    fun `check links keep the original query encoding and fragment`() {
        val url = "https://example.com/a?q=中 文&encoded=%2F&plus=a+b#part"
        assertEquals(url, originalLink(check(url)))
        assertEquals(url, originalLink(check(url).replace("https://tieba", "http://tieba")))
    }

    @Test
    fun `check links repair the double scheme and unwrap nested check pages`() {
        assertEquals("https://example.com/a", originalLink(check("http://https://example.com/a")))
        assertEquals("https://example.com/a", originalLink(check(check("https://example.com/a"))))
    }

    @Test
    fun `ordinary links and check pages without a target stay unchanged`() {
        for (url in listOf(
            "https://example.com/a?q=%2f#part",
            "https://tieba.baidu.com/p/123?pid=4#4",
            "https://tieba.baidu.com/mo/q/checkurl",
            "https://tieba.baidu.com/mo/q/checkurl?url=",
            "https://tieba.baidu.com/mo/q/checkurl?url=%20",
            "not a URL",
            check("https://example.com").replace("tieba.baidu.com", "tieba.baidu.com.example.org"),
        )) {
            assertEquals(url, originalLink(url))
        }
    }
}
