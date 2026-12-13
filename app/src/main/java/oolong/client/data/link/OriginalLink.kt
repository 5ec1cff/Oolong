package oolong.client.data.link

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** The address named by Tieba's check page, without visiting that page. Other links stay as given. */
fun originalLink(url: String): String {
    var current = url
    while (true) {
        val page = current.toHttpUrlOrNull() ?: return current
        if (!isTiebaHost(page.host) || page.encodedPath != "/mo/q/checkurl") return current
        val target = page.queryParameter("url")?.takeIf { it.isNotBlank() }
            ?.replace("http://https://", "https://") ?: return current
        if (target == current) return current
        current = target
    }
}
