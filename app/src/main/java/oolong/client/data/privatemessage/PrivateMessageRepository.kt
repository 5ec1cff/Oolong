package oolong.client.data.privatemessage

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import oolong.client.arch.ApplicationScope
import oolong.client.database.PrivateChatEntity
import oolong.client.database.PrivateMessageCursorEntity
import oolong.client.database.PrivateMessageDao
import oolong.client.database.PrivateMessageEntity
import oolong.client.model.PrivateChat
import oolong.client.model.PrivateMessage
import oolong.client.model.User
import oolong.core.network.im.ImGroup
import oolong.core.network.im.ImMessage
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Where keeping up with the server stands. */
sealed interface PrivateMessageSync {
    /** Not connected: nobody is looking, or no account is signed in. */
    data object Idle : PrivateMessageSync

    data object Connecting : PrivateMessageSync

    /** Caught up, and getting new messages as they come. */
    data object Live : PrivateMessageSync

    /** The last try failed; another follows after a pause. */
    data class Failed(val error: Throwable) : PrivateMessageSync
}

/**
 * The account's private messages. The copy on the device is the one the user keeps, as the
 * server is not counted on to: messages are only ever added by pulling, and taken away by the
 * user deleting a conversation. They are pulled while someone looks at them: collecting [sync]
 * connects, catches up and follows new messages, and the connection closes a few seconds after
 * the last collector leaves.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class PrivateMessageRepository @Inject constructor(
    private val server: PrivateMessageServer,
    private val dao: PrivateMessageDao,
    private val pictures: PrivateMessagePictures,
    @ApplicationScope scope: CoroutineScope,
    account: AccountUid,
) {
    private val owner: StateFlow<Long?> = account.uid
    private val pulling = Mutex()

    init {
        // A removed account's messages and pictures go with it
        scope.launch {
            account.all.collect { kept ->
                dao.owners().filter { it !in kept }.forEach { gone ->
                    dao.deleteOwner(gone)
                    pictures.deleteOwner(gone)
                }
            }
        }
    }

    val sync: StateFlow<PrivateMessageSync> = owner
        .flatMapLatest { uid -> if (uid == null) flowOf(PrivateMessageSync.Idle) else follow(uid) }
        .stateIn(scope, SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000), PrivateMessageSync.Idle)

    val chats: Flow<List<PrivateChat>> = owner.flatMapLatest { uid ->
        if (uid == null) {
            flowOf(emptyList())
        } else {
            dao.chats(uid, CountedTypes).map { rows -> rows.map { PrivateChat(it.chat.toUser(), it.last.toMessage(), it.unread) } }
        }
    }

    /** Whether any conversation has messages from the other side not seen yet. */
    val hasUnread: Flow<Boolean> = chats.map { list -> list.any { it.unread > 0 } }.distinctUntilChanged()

    /** The newest [limit] messages with [peerId], oldest first. */
    fun messages(peerId: Long, limit: Int = Int.MAX_VALUE): Flow<List<PrivateMessage>> = owner.flatMapLatest { uid ->
        if (uid == null) flowOf(emptyList()) else dao.latest(uid, peerId, limit).map { list -> list.asReversed().map { it.toMessage() } }
    }

    /** The other side of the conversation with [peerId], once a message with them is kept. */
    fun peer(peerId: Long): Flow<User?> = owner.flatMapLatest { uid ->
        if (uid == null) flowOf(null) else dao.chatFlow(uid, peerId).map { it?.toUser() }
    }

    /** The saved file of the picture at [url], saving it first; null when it can't be had. */
    suspend fun picture(url: String): java.io.File? {
        val uid = owner.value ?: return null
        return pictures.get(uid, url)
    }

    /** Roughly how much the kept messages' text takes, every account's. */
    suspend fun textBytes(): Long = dao.bytes()

    /** How much the saved pictures take, every account's. */
    suspend fun pictureBytes(): Long = pictures.bytes()

    /** Deletes the saved pictures; the messages stay and save theirs again when shown, if the address still works. */
    suspend fun clearPictures() = pictures.clear()

    /** Deletes the conversation with [peerId] from the device, with its pictures. It can't be had again. */
    suspend fun deleteChat(peerId: Long) {
        val uid = owner.value ?: return
        pulling.withLock {
            val gone = dao.pictures(uid, peerId)
            dao.deleteChat(uid, peerId)
            // A picture sent in another conversation too stays for that one
            pictures.delete(uid, gone, kept = dao.allPictures(uid))
        }
    }

    /** Marks the conversation with [peerId] read up to its newest message, on this device only. */
    suspend fun markRead(peerId: Long) {
        val uid = owner.value ?: return
        val last = dao.lastId(uid, peerId) ?: return
        dao.markRead(uid, peerId, last)
    }

    private fun follow(uid: Long): Flow<PrivateMessageSync> = flow {
        var failures = 0
        while (true) {
            try {
                emit(PrivateMessageSync.Connecting)
                val session = server.connect()
                if (session.userId != uid) throw IOException("Connected as another account")
                val group = session.groups.firstOrNull { it.type == ImGroup.PrivateMessages }
                coroutineScope {
                    if (group != null) {
                        // Listening before catching up, so nothing that comes in between is missed
                        launch(start = CoroutineStart.UNDISPATCHED) {
                            server.pushes.filter { it.groupId == group.id }.collect { catchUp(uid, group.id) }
                        }
                        catchUp(uid, group.id)
                    }
                    failures = 0
                    emit(PrivateMessageSync.Live)
                    server.awaitDisconnect()
                    this.coroutineContext.cancelChildren()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failures++
                emit(PrivateMessageSync.Failed(e))
                server.close()
                delay(RetryDelaysMillis[(failures - 1).coerceAtMost(RetryDelaysMillis.lastIndex)])
            }
        }
    }.onCompletion {
        withContext(NonCancellable) { server.close() }
    }

    /** Pulls group [groupId] from where the last pull stopped, or from its start the first time. */
    internal suspend fun catchUp(uid: Long, groupId: Long) = pulling.withLock {
        val stored = dao.cursor(uid, groupId)
        var after = stored ?: ImGroup.FromStart
        // Each answer runs from the cursor on; a later one is asked for only if it may have stopped short
        for (attempt in 0 until MaxPulls) {
            val messages = server.messages(groupId, after)
            val newest = messages.maxOfOrNull { it.id } ?: break
            if (newest <= after) break
            keep(uid, messages, first = stored == null)
            after = newest
            dao.upsertCursor(PrivateMessageCursorEntity(uid, groupId, after))
        }
    }

    /**
     * Keeps [messages] for account [uid], newest last, and names their conversations as they do.
     * On the [first] pull of all, only what came in the last few days counts as unread: the rest
     * is history, not news.
     */
    private suspend fun keep(uid: Long, messages: List<ImMessage>, first: Boolean) {
        val kept = messages.mapNotNull { message -> message.toEntity(uid)?.let { message to it } }
        dao.insert(kept.map { it.second })
        val recent = System.currentTimeMillis() / 1000 - FreshSeconds
        kept.groupBy { it.second.peerId }.forEach { (peerId, list) ->
            val existing = dao.chat(uid, peerId)
            val readUpTo = existing?.readUpTo
                ?: if (first) list.filter { it.second.time < recent }.maxOfOrNull { it.second.id } ?: 0 else 0
            // Named as the newest message that names the other side does
            val named = list.sortedByDescending { it.second.id }.map { it.first.toChat(uid, readUpTo) }.firstOrNull { it.name.isNotEmpty() }
            dao.upsertChat(named ?: existing?.copy(readUpTo = readUpTo) ?: list.first().first.toChat(uid, readUpTo))
        }
    }

    companion object {
        /** The kinds of message kept; read receipts and the rest are left out. */
        internal val KeptTypes = setOf(ImMessage.Text, ImMessage.Picture, ImMessage.Tip)

        /** The kinds that count as unread when the other side sends them. */
        internal val CountedTypes = listOf(ImMessage.Text, ImMessage.Picture)

        private const val MaxPulls = 50
        private const val FreshSeconds = 7 * 24 * 3600L
        private val RetryDelaysMillis = longArrayOf(3_000, 10_000, 30_000, 60_000)
    }
}

/** The signed-in account's uid, null when signed out, and every account kept on the device. */
interface AccountUid {
    val uid: StateFlow<Long?>

    val all: Flow<Set<Long>>
}

/** Account [uid]'s copy of [this], or null for a kind of message not kept. */
internal fun ImMessage.toEntity(uid: Long): PrivateMessageEntity? {
    if (type !in PrivateMessageRepository.KeptTypes) return null
    val fromMe = senderId == uid
    val peerId = if (fromMe) receiverId else senderId
    if (peerId == 0L) return null
    val picture = picture()
    if (type == ImMessage.Picture && picture == null) return null
    return PrivateMessageEntity(
        owner = uid,
        id = id,
        peerId = peerId,
        fromMe = fromMe,
        type = type,
        text = if (type == ImMessage.Picture) "" else content,
        picture = picture?.large,
        pictureWidth = picture?.width ?: 0,
        pictureHeight = picture?.height ?: 0,
        time = time,
    )
}

/** Account [uid]'s conversation [this] is in, named as [this] names the other side. */
private fun ImMessage.toChat(uid: Long, readUpTo: Long): PrivateChatEntity {
    val fromMe = senderId == uid
    return PrivateChatEntity(
        owner = uid,
        peerId = if (fromMe) receiverId else senderId,
        name = if (fromMe) receiverName else senderName,
        nameShow = if (fromMe) receiverNameShow else senderNameShow,
        portrait = if (fromMe) receiverPortrait else senderPortrait,
        readUpTo = readUpTo,
    )
}

internal fun PrivateMessageEntity.toMessage() = PrivateMessage(
    id = id,
    peerId = peerId,
    fromMe = fromMe,
    content = when (type) {
        ImMessage.Picture -> PrivateMessage.Content.Picture(url = picture.orEmpty(), width = pictureWidth, height = pictureHeight)
        ImMessage.Tip -> PrivateMessage.Content.Tip(text)
        else -> PrivateMessage.Content.Text(text)
    },
    time = time,
)

internal fun PrivateChatEntity.toUser() = User(
    id = peerId,
    name = name,
    nameShow = nameShow.takeIf { it != name }.orEmpty(),
    portrait = portrait,
)
