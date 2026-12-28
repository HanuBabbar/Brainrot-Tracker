package com.rogue.brainrottracker.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {

    @Insert
    suspend fun insertSession(session: SessionEntity): Long

    @Insert
    suspend fun insertSessions(sessions: List<SessionEntity>)

    @Update
    suspend fun updateSession(session: SessionEntity)

    @Query("SELECT * FROM sessions ORDER BY id DESC LIMIT 1")
    suspend fun getLatestSessionOnce(): SessionEntity?

    @Query("SELECT * FROM sessions WHERE source != 'USAGE_STATS' ORDER BY startTime DESC, id DESC LIMIT 1")
    suspend fun getActiveAccessibilitySession(): SessionEntity?

    @Query("SELECT * FROM sessions ORDER BY id DESC LIMIT 1")
    fun observeLatestSession(): Flow<SessionEntity?>

    @Query("SELECT * FROM sessions WHERE startTime >= :dayStartMs AND startTime < :dayEndMs")
    fun getSessionsForDay(dayStartMs: Long, dayEndMs: Long): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE startTime >= :dayStartMs AND startTime < :dayEndMs ORDER BY startTime ASC")
    fun getSessionsForDayFlow(dayStartMs: Long, dayEndMs: Long): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE startTime >= :dayStartMs AND startTime < :dayEndMs AND source = :source ORDER BY startTime ASC")
    suspend fun getSessionsBySourceForDay(dayStartMs: Long, dayEndMs: Long, source: String): List<SessionEntity>

    @Query("DELETE FROM sessions WHERE startTime >= :startMs AND startTime < :endMs AND source = 'USAGE_STATS'")
    suspend fun deleteUsageStatsSessionsForRange(startMs: Long, endMs: Long)

    /** Atomically replaces USAGE_STATS session rows for a day without touching ACCESSIBILITY rows. */
    @Transaction
    suspend fun replaceUsageStatsSessionsForRange(startMs: Long, endMs: Long, sessions: List<SessionEntity>) {
        deleteUsageStatsSessionsForRange(startMs, endMs)
        if (sessions.isNotEmpty()) {
            insertSessions(sessions)
        }
    }
}
