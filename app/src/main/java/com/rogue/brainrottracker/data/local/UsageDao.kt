package com.rogue.brainrottracker.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface UsageDao {

    @Upsert
    suspend fun upsertUsage(usage: UsageEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertUsageIfAbsent(usage: UsageEntity): Long

    @Query(
        """
        UPDATE usage_stats
        SET count = count + 1,
            trackingSource = CASE
                WHEN trackingSource = 'USAGE_STATS' THEN 'HYBRID'
                ELSE trackingSource
            END
        WHERE date = :date AND platform = :platform
        """
    )
    suspend fun addOneSwipe(date: String, platform: String): Int

    /** Atomically increments exact swipe count without creating duplicate (date, platform) rows. */
    @Transaction
    suspend fun incrementSwipeCount(date: String, platform: String) {
        val insertedId = insertUsageIfAbsent(
            UsageEntity(
                date = date,
                platform = platform,
                count = 1,
                durationMs = 0L,
                trackingSource = "ACCESSIBILITY",
            )
        )
        if (insertedId == -1L) {
            addOneSwipe(date, platform)
        }
    }

    @Query(
        """
        UPDATE usage_stats
        SET durationMs = :durationMs,
            trackingSource = CASE
                WHEN trackingSource = 'HYBRID' THEN 'HYBRID'
                WHEN trackingSource = 'ACCESSIBILITY' AND :source IN ('USAGE_STATS', 'HYBRID') THEN 'HYBRID'
                WHEN trackingSource = 'USAGE_STATS' AND :source IN ('ACCESSIBILITY', 'HYBRID') THEN 'HYBRID'
                ELSE :source
            END
        WHERE date = :date AND platform = :platform
        """
    )
    suspend fun updateDurationForDate(
        date: String,
        platform: String,
        durationMs: Long,
        source: String,
    ): Int

    /** Idempotently replaces foreground duration (never adds) and promotes trackingSource to HYBRID if mixed. */
    @Transaction
    suspend fun upsertDuration(
        date: String,
        platform: String,
        durationMs: Long,
        source: String = "USAGE_STATS",
    ) {
        val safeDuration = durationMs.coerceAtLeast(0L)
        val insertedId = insertUsageIfAbsent(
            UsageEntity(
                date = date,
                platform = platform,
                count = 0,
                durationMs = safeDuration,
                trackingSource = source,
            )
        )
        if (insertedId == -1L) {
            updateDurationForDate(date, platform, safeDuration, source)
        }
    }

    @Query(
        """
        UPDATE usage_stats
        SET count = MAX(count, :count),
            durationMs = MAX(durationMs, :durationMs),
            trackingSource = CASE
                WHEN trackingSource = 'HYBRID' OR :trackingSource = 'HYBRID' THEN 'HYBRID'
                WHEN trackingSource = 'ACCESSIBILITY' AND :trackingSource = 'USAGE_STATS' THEN 'HYBRID'
                WHEN trackingSource = 'USAGE_STATS' AND :trackingSource = 'ACCESSIBILITY' THEN 'HYBRID'
                WHEN MAX(count, :count) > 0 AND MAX(durationMs, :durationMs) > 0 THEN 'HYBRID'
                ELSE trackingSource
            END
        WHERE date = :date AND platform = :platform
        """
    )
    suspend fun mergeUsageRow(
        date: String,
        platform: String,
        count: Int,
        durationMs: Long,
        trackingSource: String,
    ): Int

    /** Atomically merges pulled server stats using per-field MAX so concurrent local swipes are never lost. */
    @Transaction
    suspend fun mergeUsageFromServer(
        date: String,
        platform: String,
        count: Int,
        durationMs: Long,
        trackingSource: String,
    ) {
        val safeCount = count.coerceAtLeast(0)
        val safeDuration = durationMs.coerceAtLeast(0L)
        val insertedId = insertUsageIfAbsent(
            UsageEntity(
                date = date,
                platform = platform,
                count = safeCount,
                durationMs = safeDuration,
                trackingSource = trackingSource,
            )
        )
        if (insertedId == -1L) {
            mergeUsageRow(date, platform, safeCount, safeDuration, trackingSource)
        }
    }

    @Query("SELECT * FROM usage_stats WHERE date = :date AND platform = :platform LIMIT 1")
    suspend fun getUsageByDate(date: String, platform: String): UsageEntity?

    @Query("SELECT * FROM usage_stats WHERE date = :date ORDER BY platform ASC")
    fun getAllUsageForDate(date: String): Flow<List<UsageEntity>>

    @Query("SELECT * FROM usage_stats WHERE date = :date ORDER BY platform ASC")
    suspend fun getAllUsageForDateSync(date: String): List<UsageEntity>

    @Query("SELECT * FROM usage_stats WHERE date >= :cutoffDate ORDER BY date ASC")
    fun getWeeklyUsage(cutoffDate: String): Flow<List<UsageEntity>>

    @Query("SELECT * FROM usage_stats WHERE date >= :cutoffDate AND date <= :today ORDER BY date ASC")
    fun getWeeklyUsage(cutoffDate: String, today: String): Flow<List<UsageEntity>>

    @Query("SELECT SUM(count) FROM usage_stats WHERE date = :date")
    fun getTotalCountForDate(date: String): Flow<Int?>

    @Query("SELECT SUM(count) FROM usage_stats WHERE date = :date")
    suspend fun getTotalCountForDateSync(date: String): Int?

    @Query("SELECT SUM(durationMs) FROM usage_stats WHERE date = :date")
    fun getTotalDurationForDate(date: String): Flow<Long?>

    @Query("SELECT SUM(durationMs) FROM usage_stats WHERE date = :date")
    suspend fun getTotalDurationForDateSync(date: String): Long?
}
