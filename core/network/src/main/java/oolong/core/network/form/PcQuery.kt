package oolong.core.network.form

import okio.ByteString.Companion.encodeUtf8

/** The PC page signs raw values before URL encoding, with its own secret. */
internal fun signedPcQuery(params: Map<String, String>): Map<String, String> {
    val text = params.toSortedMap().entries.joinToString("") { (key, value) -> "$key=$value" }
    val sign = (text + "36770b1f34c9bbf2e7d1a99d2b82fa9e").encodeUtf8().md5().hex()
    return params + ("sign" to sign)
}
