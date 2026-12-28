package com.rogue.brainrottracker.data.remote

import com.rogue.brainrottracker.data.model.LeaderboardResponse
import com.rogue.brainrottracker.util.DateUtils
import io.ktor.client.call.*
import io.ktor.client.request.*
import io.ktor.http.isSuccess

object LeaderboardApiService {
    private val client get() = NetworkClient.client
    private val base get() = NetworkClient.BASE_URL + "leaderboard"

    suspend fun getGlobalLeaderboard(userId: String?): Result<LeaderboardResponse> =
        getGlobalLeaderboard(userId, "time")

    suspend fun getGlobalLeaderboard(userId: String?, metric: String): Result<LeaderboardResponse> = runCatching {
        val response = client.get("$base/daily") {
            if (userId != null) parameter("userId", userId)
            parameter("date", DateUtils.todayIsoDate())
            parameter("metric", metric)
        }
        if (!response.status.isSuccess()) {
            error("Leaderboard request failed: ${response.status.value}")
        }
        response.body()
    }

    suspend fun getFriendsLeaderboard(userId: String): Result<LeaderboardResponse> =
        getFriendsLeaderboard(userId, "time")

    suspend fun getFriendsLeaderboard(userId: String, metric: String): Result<LeaderboardResponse> = runCatching {
        val response = client.get("$base/friends") {
            parameter("userId", userId)
            parameter("date", DateUtils.todayIsoDate())
            parameter("metric", metric)
        }
        if (!response.status.isSuccess()) {
            error("Friends leaderboard request failed: ${response.status.value}")
        }
        response.body()
    }
}
