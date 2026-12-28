package com.rogue.brainrottracker.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "usage_stats",
    indices = [Index(value = ["date", "platform"], unique = true)]
)
data class UsageEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val date: String,
    val platform: String,
    val count: Int,
    @ColumnInfo(defaultValue = "0")
    val durationMs: Long = 0L,
    @ColumnInfo(defaultValue = "'ACCESSIBILITY'")
    val trackingSource: String = "ACCESSIBILITY",
)
