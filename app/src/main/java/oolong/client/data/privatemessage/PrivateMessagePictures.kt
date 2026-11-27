package oolong.client.data.privatemessage

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import oolong.client.media.image.downloadImage
import oolong.client.ui.components.pictureName
import java.io.File

/**
 * Private messages' pictures, each saved once as a file by its name, apart from the database:
 * their addresses expire and the server is not counted on to keep them. A picture is saved the
 * first time it is shown, and once cleared is saved again from its address while that still works.
 */
class PrivateMessagePictures(private val context: Context) {
    private val root get() = File(context.filesDir, Root)

    private fun dir(owner: Long) = File(File(root, owner.toString()), Pictures)

    /** Where the picture at [url] is or would be saved for account [owner]. */
    fun file(owner: Long, url: String): File = File(dir(owner), pictureName(url) ?: "u" + url.hashCode().toUInt().toString(16))

    /** The saved picture at [url], saving it first if it isn't yet; null when it can't be had. */
    suspend fun get(owner: Long, url: String): File? = withContext(Dispatchers.IO) {
        val file = file(owner, url)
        if (file.exists()) return@withContext file
        val bytes = context.downloadImage(url) ?: return@withContext null
        file.parentFile?.mkdirs()
        val partial = File(file.parentFile, file.name + ".part")
        partial.writeBytes(bytes)
        if (partial.renameTo(file)) file else null
    }

    /** Deletes account [owner]'s saved pictures of [urls], other than those still in [kept]. */
    suspend fun delete(owner: Long, urls: Collection<String>, kept: Collection<String>) = withContext(Dispatchers.IO) {
        val keep = kept.map { file(owner, it).name }.toSet()
        urls.map { file(owner, it) }.filter { it.name !in keep }.forEach { it.delete() }
    }

    /** Every account's saved pictures, in bytes. */
    suspend fun bytes(): Long = withContext(Dispatchers.IO) {
        root.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    /** Deletes every saved picture; the messages stay, and their pictures are saved again when shown. */
    suspend fun clear() = withContext(Dispatchers.IO) {
        root.listFiles().orEmpty().forEach { File(it, Pictures).deleteRecursively() }
    }

    /** Deletes account [owner]'s saved pictures, for an account removed from the device. */
    suspend fun deleteOwner(owner: Long) = withContext(Dispatchers.IO) {
        File(root, owner.toString()).deleteRecursively()
    }

    private companion object {
        const val Root = "messages"
        const val Pictures = "pictures"
    }
}
