package oolong.client.model

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** What a forum's info page shows about it. */
@Immutable
data class ForumIntro(
    val name: String,
    val avatar: String,
    val memberCount: Int,
    val threadCount: Int,
    val slogan: String,
    /** The introduction, as plain text. */
    val intro: String,
    val createDay: String = "",
    val team: ImmutableList<ForumTeamGroup> = persistentListOf(),
    val friends: ImmutableList<FriendForum> = persistentListOf(),
)

@Immutable
data class ForumTeamGroup(val role: String, val title: String, val members: ImmutableList<ForumTeamMember>)

@Immutable
data class ForumTeamMember(val id: Long, val name: String, val portrait: String)

@Immutable
data class FriendForum(val name: String, val avatar: String)
