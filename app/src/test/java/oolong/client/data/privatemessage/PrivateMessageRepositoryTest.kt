package oolong.client.data.privatemessage

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import oolong.client.database.AppDatabase
import oolong.client.model.PrivateMessage
import oolong.core.network.im.ImGroup
import oolong.core.network.im.ImMessage
import oolong.core.network.im.ImPush
import oolong.core.network.im.ImSession
import org.junit.After
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
class PrivateMessageRepositoryTest {
    private val database = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(),
        AppDatabase::class.java,
    ).allowMainThreadQueries().build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val server = FakeServer()
    private val accounts = MutableStateFlow(setOf(Me))
    private val repository = PrivateMessageRepository(
        server = server,
        dao = database.privateMessageDao(),
        pictures = PrivateMessagePictures(ApplicationProvider.getApplicationContext()),
        scope = scope,
        account = object : AccountUid {
            override val uid: StateFlow<Long?> = MutableStateFlow(Me)
            override val all = accounts
        },
    )
    private val now = System.currentTimeMillis() / 1000

    @After
    fun tearDown() {
        scope.cancel()
        database.close()
    }

    private fun message(id: Long, from: Long, to: Long, type: Int = ImMessage.Text, content: String = "m$id", time: Long = now) = ImMessage(
        id = id, type = type, content = content, time = time, senderId = from, senderName = "u$from", senderNameShow = "",
        senderPortrait = "p$from", receiverId = to, receiverName = "u$to", receiverPortrait = "p$to",
    )

    @Test
    fun `the first pull starts after message 1 and goes on until nothing new comes`() = runBlocking {
        server.pages[1L] = listOf(message(10, Peer, Me), message(11, Me, Peer))
        server.pages[11L] = listOf(message(12, Peer, Me))

        repository.catchUp(Me, Group)

        assertEquals(listOf(1L, 11L, 12L), server.asked)
        assertEquals(listOf(10L, 11L, 12L), repository.messages(Peer).first().map { it.id })
    }

    @Test
    fun `a later pull starts where the last one stopped`() = runBlocking {
        server.pages[1L] = listOf(message(10, Peer, Me))
        repository.catchUp(Me, Group)
        server.asked.clear()
        server.pages[10L] = listOf(message(20, Peer, Me))

        repository.catchUp(Me, Group)

        assertEquals(listOf(10L, 20L), server.asked)
    }

    @Test
    fun `conversations are told apart by the other side, whoever sent each message`() = runBlocking {
        server.pages[1L] = listOf(message(10, Peer, Me), message(11, Me, Other), message(12, Me, Peer, content = "last"))

        repository.catchUp(Me, Group)

        val chats = repository.chats.first()
        assertEquals(listOf(Peer, Other), chats.map { it.peer.id })
        assertEquals("u$Peer", chats[0].peer.name)
        assertEquals(PrivateMessage.Content.Text("last"), chats[0].last.content)
        // Named from the receiving side when only the user wrote
        assertEquals("p$Other", chats[1].peer.portrait)
    }

    @Test
    fun `only the other side's recent messages count as unread, until the chat is read`() = runBlocking {
        server.pages[1L] = listOf(
            message(10, Peer, Me, time = now - 30 * 24 * 3600),
            message(11, Peer, Me),
            message(12, Peer, Me, type = ImMessage.Tip),
            message(13, Me, Peer),
        )

        repository.catchUp(Me, Group)
        assertEquals(1, repository.chats.first().single().unread)

        repository.markRead(Peer)
        assertEquals(0, repository.chats.first().single().unread)
    }

    @Test
    fun `pictures are kept with their size and read receipts are left out`() = runBlocking {
        server.pages[1L] = listOf(
            message(10, Peer, Me, type = ImMessage.Picture, content = """[{"bsize":"640,480","big_src":"http://a/big.jpg","src":"http://a/small.jpg","type":"3"}]"""),
            message(11, Peer, Me, type = ImMessage.ReadReceipt, content = "{}"),
        )

        repository.catchUp(Me, Group)

        assertEquals(
            listOf<PrivateMessage.Content>(PrivateMessage.Content.Picture("http://a/big.jpg", 640, 480)),
            repository.messages(Peer).first().map { it.content },
        )
    }

    @Test
    fun `a deleted conversation stays deleted, while others and later messages are kept`() = runBlocking {
        server.pages[1L] = listOf(message(10, Peer, Me), message(11, Other, Me))
        repository.catchUp(Me, Group)

        repository.deleteChat(Peer)
        repository.catchUp(Me, Group)
        assertEquals(listOf(Other), repository.chats.first().map { it.peer.id })

        server.pages[11L] = listOf(message(12, Peer, Me))
        repository.catchUp(Me, Group)
        assertEquals(listOf(12L), repository.messages(Peer).first().map { it.id })
    }

    @Test
    fun `pulling the same messages again keeps one copy`() = runBlocking {
        server.pages[1L] = listOf(message(10, Peer, Me), message(11, Peer, Me))
        repository.catchUp(Me, Group)
        // As after a cursor lost: the same messages come again
        database.privateMessageDao().deleteCursors(Me)

        repository.catchUp(Me, Group)

        assertEquals(listOf(10L, 11L), repository.messages(Peer).first().map { it.id })
    }

    @Test
    fun `a removed account's messages go with it`() = runBlocking {
        server.pages[1L] = listOf(message(10, Peer, Me))
        repository.catchUp(Me, Group)

        accounts.value = emptySet()

        // Removing runs on its own; wait for it
        withTimeout(5_000) { while (database.privateMessageDao().owners().isNotEmpty()) delay(20) }
        assertEquals(emptyList(), repository.messages(Peer).first())
    }

    @Test
    fun `the chat shows the newest messages, as many as asked for`() = runBlocking {
        server.pages[1L] = (10L..14L).map { message(it, Peer, Me) }
        repository.catchUp(Me, Group)

        assertEquals(listOf(13L, 14L), repository.messages(Peer, limit = 2).first().map { it.id })
    }

    private class FakeServer : PrivateMessageServer {
        val pages = mutableMapOf<Long, List<ImMessage>>()
        val asked = mutableListOf<Long>()

        override suspend fun connect() = ImSession(Me, "me", "", listOf(ImGroup(Group, ImGroup.PrivateMessages, 0)))

        override suspend fun messages(groupId: Long, after: Long): List<ImMessage> {
            asked += after
            return pages[after].orEmpty()
        }

        override val pushes = MutableSharedFlow<ImPush>()

        override suspend fun awaitDisconnect(): Throwable = kotlinx.coroutines.awaitCancellation()

        override suspend fun close() = Unit
    }

    private companion object {
        const val Me = 1L
        const val Peer = 2L
        const val Other = 3L
        const val Group = 6000L
    }
}
