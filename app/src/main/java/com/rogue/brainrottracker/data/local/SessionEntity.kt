package com.rogue.brainrottracker.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "sessions",
    indices = [Index(value = ["startTime"])]
)
data class SessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val platform: String,
    val startTime: Long,
    val endTime: Long?,
    val swipeCount: Int,
    @ColumnInfo(defaultValue = "'ACCESSIBILITY'")
    val source: String = "ACCESSIBILITY",
    @ColumnInfo(defaultValue = "0")
    val durationMs: Long = 0L,
)
