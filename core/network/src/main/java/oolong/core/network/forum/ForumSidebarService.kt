package oolong.core.network.forum

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.QueryMap

interface ForumSidebarService {
    @GET("c/f/pc/frsSidebarRight")
    suspend fun sidebar(@QueryMap params: Map<String, String>): ForumSidebarResponse
}

@Serializable
data class ForumSidebarResponse(val data: ForumSidebar? = null)

/** Public details from the right sidebar of a forum's PC page. */
@Serializable
data class ForumSidebar(
    @SerialName("forum_brief") val brief: Brief? = null,
    @SerialName("friend_forum") val friends: List<Friend> = emptyList(),
) {
    @Serializable
    data class Brief(@SerialName("create_day") val createDay: String = "")

    @Serializable
    data class Friend(
        @SerialName("forum_name") val name: String = "",
        val avatar: String = "",
    )
}
