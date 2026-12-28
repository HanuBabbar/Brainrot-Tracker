package com.rogue.brainrottracker.data.remote

import kotlinx.serialization.Serializable

@Serializable
data class UsageSyncDto(
    val date: String,
    val platform: String,
    val count: Int,
    val durationSeconds: Int = 0,
    val trackingSource: String? = null,
)

@Serializable
data class SyncRequest(
    val userId: String,
    val stats: List<UsageSyncDto>,
)

@Serializable
data class PullStat(
    val date: String,
    val platform: String,
    val count: Int,
    val durationSeconds: Int = 0,
    val trackingSource: String? = null,
)

@Serializable
data class PullResponse(
    val stats: List<PullStat>,
)
