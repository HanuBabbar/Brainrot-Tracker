package com.rogue.brainrottracker.data.model

import kotlinx.serialization.Serializable

@Serializable
data class FriendProfile(
    val userId: String,
    val name: String,
    val friendCode: String? = null,
    val todayTotal: Int = 0,
    val todayDurationSeconds: Int = 0,
    val todaySource: String? = null,
)

@Serializable
data class FriendRequest(
    val userId: String,
    val name: String,
    val friendCode: String? = null,
)

@Serializable
data class FriendsResponse(
    val friends: List<FriendProfile> = emptyList(),
    val pendingRequests: List<FriendRequest> = emptyList(),
    val sentRequests: List<FriendRequest> = emptyList(),
)

@Serializable
data class UserSearchResult(
    val userId: String,
    val name: String,
    val friendCode: String? = null,
)

@Serializable
data class LeaderboardEntry(
    val rank: Int,
    val userId: String? = null,
    val name: String,
    val totalCount: Int = 0,
    val isMe: Boolean = false,
    val totalDurationSeconds: Int = 0,
    val trackingSource: String? = null,
)

@Serializable
data class LeaderboardResponse(
    val date: String = "",
    val leaderboard: List<LeaderboardEntry> = emptyList(),
    val myRank: Int? = null,
    val myEntry: LeaderboardEntry? = null,
    val metric: String? = null,
    val myDurationSeconds: Int? = null,
)
