package oolong.client.media

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SavePostPicturesTest {
    @Test
    fun `cached images get distinct seconds and appear in post order when newest is first`() = runTest {
        val added = mutableListOf<Pair<String, Long>>()
        val urls = listOf("first", "second", "third")
        val saved = ImageUtil.savePostPictures(
            urls,
            download = { it.toByteArray() },
            now = { testScheduler.currentTime + 900L },
        ) { url, bytes ->
            assertEquals(url, bytes.decodeToString())
            added += url to (testScheduler.currentTime + 900L) / 1000L
        }
        assertEquals(3, saved)
        assertEquals(listOf("third" to 0L, "second" to 1L, "first" to 2L), added)
        assertEquals(urls, added.sortedByDescending { it.second }.map { it.first })
        assertEquals(1_100L, testScheduler.currentTime)
    }

    @Test
    fun `failed images do not stop the batch and a slow download needs no extra wait`() = runTest {
        val added = mutableListOf<Pair<String, Long>>()
        val saved = ImageUtil.savePostPictures(
            listOf("first", "write error", "missing", "slow", "last"),
            download = {
                if (it == "slow") delay(1_500)
                if (it == "missing") null else it.toByteArray()
            },
            now = { testScheduler.currentTime },
        ) { url, _ ->
            if (url == "write error") throw IOException()
            added += url to testScheduler.currentTime
        }
        assertEquals(3, saved)
        assertEquals(listOf("last" to 0L, "slow" to 1_500L, "first" to 2_000L), added)
    }
}
