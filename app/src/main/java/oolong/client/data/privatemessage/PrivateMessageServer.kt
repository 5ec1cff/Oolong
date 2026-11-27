package oolong.client.data.privatemessage

import kotlinx.coroutines.flow.Flow
import oolong.core.network.im.ImMessage
import oolong.core.network.im.ImPush
import oolong.core.network.im.ImRemoteDataSource
import oolong.core.network.im.ImSession

/** The private message server as [PrivateMessageRepository] uses it; replaced in tests. */
interface PrivateMessageServer {
    /** Connects unless connected, and tells who the account is and what groups it has. */
    suspend fun connect(): ImSession

    /** The messages of group [groupId] after message [after]. */
    suspend fun messages(groupId: Long, after: Long): List<ImMessage>

    /** New-message notices while connected. */
    val pushes: Flow<ImPush>

    /** Waits until the connection ends. */
    suspend fun awaitDisconnect(): Throwable

    suspend fun close()
}

internal class ImServer(private val remote: ImRemoteDataSource) : PrivateMessageServer {
    override suspend fun connect() = remote.connect()

    override suspend fun messages(groupId: Long, after: Long) = remote.messages(groupId, after)

    override val pushes: Flow<ImPush> get() = remote.pushes

    override suspend fun awaitDisconnect() = remote.awaitDisconnect()

    override suspend fun close() = remote.close()
}
