package oolong.client.model

import androidx.compose.runtime.Immutable

/** A forum's level title and the total experience needed to reach it. */
@Immutable
data class ForumLevel(val level: Int, val name: String, val experience: Int)
