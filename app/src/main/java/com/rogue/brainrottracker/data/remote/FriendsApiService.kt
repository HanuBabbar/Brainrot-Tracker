package com.rogue.brainrottracker.data.remote

import com.rogue.brainrottracker.data.model.FriendsResponse
import com.rogue.brainrottracker.data.model.UserSearchResult
import io.ktor.client.call.*
import io.ktor.client.request.*
import io.ktor.http.*
import kotlinx.serialization.Serializable

@Serializable
data class FriendActionRequest(val fromUserId: String, val toUserId: String)

@Serializable
data class AcceptDeclineRequest(val userId: String, val friendUserId: String)

@Serializable
data class RemoveFriendRequest(val userId: String, val friendUserId: String)

object FriendsApiService {
    private val client get() = NetworkClient.client
    private val base get() = NetworkClient.BASE_URL + "friends"

    suspend fun searchByCode(code: String): Result<UserSearchResult> = runCatching {
        val response = client.get("$base/search") {
            parameter("code", code.trim().uppercase())
        }
        if (!response.status.isSuccess()) {
            error("Friend search failed: ${response.status.value}")
        }
        response.body()
    }

    suspend fun sendRequest(fromUserId: String, toUserId: String): Result<Unit> = runCatching {
        val response = client.post("$base/request") {
            contentType(ContentType.Application.Json)
            setBody(FriendActionRequest(fromUserId, toUserId))
        }
        if (!response.status.isSuccess()) {
            error("Failed to send friend request: ${response.status.value}")
        }
    }

    suspend fun acceptRequest(userId: String, friendUserId: String): Result<Unit> = runCatching {
        val response = client.post("$base/accept") {
            contentType(ContentType.Application.Json)
            setBody(AcceptDeclineRequest(userId, friendUserId))
        }
        if (!response.status.isSuccess()) {
            error("Failed to accept friend request: ${response.status.value}")
        }
    }

    suspend fun declineRequest(userId: String, friendUserId: String): Result<Unit> = runCatching {
        val response = client.post("$base/decline") {
            contentType(ContentType.Application.Json)
            setBody(AcceptDeclineRequest(userId, friendUserId))
        }
        if (!response.status.isSuccess()) {
            error("Failed to decline friend request: ${response.status.value}")
        }
    }

    suspend fun removeFriend(userId: String, friendUserId: String): Result<Unit> = runCatching {
        val response = client.delete("$base/remove") {
            contentType(ContentType.Application.Json)
            setBody(RemoveFriendRequest(userId, friendUserId))
        }
        if (!response.status.isSuccess()) {
            error("Failed to remove friend: ${response.status.value}")
        }
    }

    suspend fun getFriends(userId: String): Result<FriendsResponse> =
        getFriends(userId, null)

    suspend fun getFriends(userId: String, date: String?): Result<FriendsResponse> = runCatching {
        val encodedUserId = userId.encodeURLPathPart()
        val response = client.get("$base/$encodedUserId") {
            if (!date.isNullOrBlank()) {
                parameter("date", date)
            }
        }
        if (!response.status.isSuccess()) {
            error("Failed to load friends: ${response.status.value}")
        }
        response.body()
    }
}
