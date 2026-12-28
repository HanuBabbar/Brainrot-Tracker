package com.rogue.brainrottracker.data.repository

import androidx.glance.appwidget.updateAll
import com.rogue.brainrottracker.data.local.SessionDao
import com.rogue.brainrottracker.data.local.SessionEntity
import com.rogue.brainrottracker.data.local.UsageDao
import com.rogue.brainrottracker.data.local.UsageEntity
import com.rogue.brainrottracker.data.preferences.UserSettings
import com.rogue.brainrottracker.data.remote.NetworkClient
import com.rogue.brainrottracker.data.remote.PullResponse
import com.rogue.brainrottracker.data.remote.SyncRequest
import com.rogue.brainrottracker.data.remote.UsageSyncDto
import com.rogue.brainrottracker.util.DateUtils
import com.rogue.brainrottracker.util.NotificationHelper
import com.rogue.brainrottracker.widget.BrainrotMeterWidget
import com.rogue.brainrottracker.widget.BrainrotWidget
import io.ktor.client.call.*
import io.ktor.client.request.*
import io.ktor.http.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

data class IncrementResult(
    val shouldBlock: Boolean,
    val totalCountToday: Int,
    val dailyLimit: Int,
)

class UsageRepository(
    private val usageDao: UsageDao,
    private val userSettings: UserSettings,
    private val notificationHelper: NotificationHelper,
    private val sessionDao: SessionDao,
) {

    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lastSyncAttemptMs = AtomicLong(0L)
    private val minSyncIntervalMs = 30_000L
    private val sessionIdleGapMs = 2 * 60 * 1000L

    private companion object {
        const val MAX_DURATION_SECONDS_PER_DAY = 90_000
    }

    suspend fun incrementUsage(platform: String): IncrementResult {
        val date = DateUtils.todayIsoDate()
        usageDao.incrementSwipeCount(date, platform)

        checkLimitAndNotify(date)

        val strictModeEnabled = userSettings.strictModeEnabled.first()
        val limit = userSettings.dailyLimit.first()
        val totalCount = usageDao.getTotalCountForDateSync(date) ?: 0

        // Decouple widget updates and cloud sync so network latency never stalls strict-mode blocking
        backgroundScope.launch {
            runCatching { updateWidgets() }
                .onFailure { android.util.Log.e("UsageRepository", "Widget update failed", it) }
        }
        scheduleThrottledSync()

        return IncrementResult(
            shouldBlock = strictModeEnabled && totalCount >= limit,
            totalCountToday = totalCount,
            dailyLimit = limit,
        )
    }

    /**
     * Persists a full-day `UsageStatsManager` snapshot idempotently.
     * Replaces `durationMs` (never adds) and replaces `USAGE_STATS` session rows for [date]
     * without touching `ACCESSIBILITY` swipe counts or sessions.
     */
    suspend fun saveUsageStatsSnapshot(
        date: String,
        platformDurationsMs: Map<String, Long>,
        sessions: List<SessionEntity>,
    ) {
        for ((platform, durationMs) in platformDurationsMs) {
            usageDao.upsertDuration(date, platform, durationMs, source = "USAGE_STATS")
        }

        val (dayStart, dayEnd) = DateUtils.localDayBoundsMs(date)
        val normalizedSessions = sessions.map { session ->
            val safeDuration = when {
                session.durationMs > 0L -> session.durationMs
                session.endTime != null && session.endTime >= session.startTime -> session.endTime - session.startTime
                else -> 0L
            }
            session.copy(source = "USAGE_STATS", durationMs = safeDuration)
        }
        sessionDao.replaceUsageStatsSessionsForRange(dayStart, dayEnd, normalizedSessions)

        backgroundScope.launch {
            runCatching { updateWidgets() }
                .onFailure { android.util.Log.e("UsageRepository", "Widget update failed", it) }
        }
        scheduleThrottledSync()
    }

    private fun scheduleThrottledSync() {
        backgroundScope.launch {
            val userId = userSettings.userId.first() ?: return@launch
            if (userId.isBlank()) return@launch
            val now = System.currentTimeMillis()
            val prev = lastSyncAttemptMs.get()
            if (now - prev >= minSyncIntervalMs && lastSyncAttemptMs.compareAndSet(prev, now)) {
                syncData()
            }
        }
    }

    /**
     * Extends the most recent Accessibility session if it's the same platform and within the idle gap,
     * ignoring `USAGE_STATS`-only rows and guarding against backward clock jumps.
     * Returns true if a brand-new session was started (i.e. the prior one just ended).
     */
    suspend fun trackSwipeForSession(platform: String): Boolean {
        val now = System.currentTimeMillis()
        val latest = sessionDao.getActiveAccessibilitySession()
        val lastActivity = latest?.endTime ?: latest?.startTime

        val withinGap = latest != null &&
            latest.platform == platform &&
            lastActivity != null &&
            now >= lastActivity &&
            (now - lastActivity) <= sessionIdleGapMs

        return if (withinGap) {
            val safeDuration = maxOf(0L, now - latest.startTime)
            sessionDao.updateSession(
                latest.copy(
                    endTime = now,
                    swipeCount = latest.swipeCount + 1,
                    durationMs = safeDuration,
                )
            )
            false
        } else {
            sessionDao.insertSession(
                SessionEntity(
                    platform = platform,
                    startTime = now,
                    endTime = now,
                    swipeCount = 1,
                    source = "ACCESSIBILITY",
                    durationMs = 0L,
                )
            )
            latest != null
        }
    }

    /** Active session if the latest session is still "warm" (within the idle gap), else null. */
    fun observeActiveSessionMinutes(): Flow<SessionEntity?> = sessionDao.observeLatestSession()
        .map { session ->
            val lastActivity = session?.endTime ?: session?.startTime
            val now = System.currentTimeMillis()
            if (session != null && lastActivity != null && now >= lastActivity && (now - lastActivity) <= sessionIdleGapMs) {
                session
            } else {
                null
            }
        }

    fun getSessionsForDate(dateMillisStart: Long, dateMillisEnd: Long): Flow<List<SessionEntity>> =
        sessionDao.getSessionsForDay(dateMillisStart, dateMillisEnd)

    fun getSessionsForDay(date: String): Flow<List<SessionEntity>> {
        val (dayStart, dayEnd) = DateUtils.localDayBoundsMs(date)
        return sessionDao.getSessionsForDayFlow(dayStart, dayEnd)
    }

    private suspend fun checkLimitAndNotify(date: String = DateUtils.todayIsoDate()) {
        val totalCount = usageDao.getTotalCountForDateSync(date) ?: 0
        val limit = userSettings.dailyLimit.first()
        val lastNotifiedDate = userSettings.lastNotifiedDate.first()
        val vibrate = userSettings.vibrationEnabled.first()

        android.util.Log.d(
            "BrainrotTracker",
            "Limit Check: Total=$totalCount, Limit=$limit, LastNotified=$lastNotifiedDate, Date=$date"
        )

        if (totalCount >= limit && lastNotifiedDate != date) {
            android.util.Log.d("BrainrotTracker", "CONDITION MET: Triggering notification!")
            notificationHelper.sendLimitReachedNotification(totalCount, vibrate)
            userSettings.setLastNotifiedDate(date)
        }
    }

    fun getWeekly(): Flow<List<UsageEntity>> = getWeeklyUsageFlow(DateUtils.todayIsoDate())

    fun getWeeklyUsageFlow(today: String): Flow<List<UsageEntity>> {
        val (todayStart, _) = DateUtils.localDayBoundsMs(today)
        val cal = java.util.Calendar.getInstance().apply {
            timeInMillis = todayStart
            add(java.util.Calendar.DAY_OF_YEAR, -6)
        }
        val cutoff = DateUtils.formatIsoDate(cal.timeInMillis)
        return usageDao.getWeeklyUsage(cutoff, today)
    }

    fun getAllUsageForDate(date: String): Flow<List<UsageEntity>> =
        usageDao.getAllUsageForDate(date)

    fun getTodayTotal(): Flow<Int?> = usageDao.getTotalCountForDate(DateUtils.todayIsoDate())

    fun getTotalDurationForDate(date: String): Flow<Long?> =
        usageDao.getTotalDurationForDate(date)

    fun getTodayTotalDurationMs(): Flow<Long?> =
        usageDao.getTotalDurationForDate(DateUtils.todayIsoDate())

    suspend fun getTotalDurationTodaySync(): Long =
        usageDao.getTotalDurationForDateSync(DateUtils.todayIsoDate()) ?: 0L

    suspend fun syncData() {
        val userId = userSettings.userId.first() ?: return
        val today = DateUtils.todayIsoDate()
        val cutoff = DateUtils.daysAgoIsoDate(6)
        val stats = usageDao.getWeeklyUsage(cutoff, today).first()
        if (stats.isEmpty()) return

        val dtoStats = stats.map { entity ->
            UsageSyncDto(
                date = entity.date,
                platform = entity.platform,
                count = entity.count.coerceAtLeast(0),
                durationSeconds = (entity.durationMs.coerceAtLeast(0L) / 1000L)
                    .toInt()
                    .coerceIn(0, MAX_DURATION_SECONDS_PER_DAY),
                trackingSource = entity.trackingSource,
            )
        }

        try {
            val url = "${NetworkClient.BASE_URL}sync"
            val response = NetworkClient.client.post(url) {
                contentType(ContentType.Application.Json)
                setBody(SyncRequest(userId, dtoStats))
            }
            if (response.status.isSuccess()) {
                android.util.Log.d("UsageRepository", "Sync successful: ${response.status}")
            } else {
                android.util.Log.w("UsageRepository", "Sync rejected: ${response.status}")
            }
        } catch (e: Exception) {
            android.util.Log.e("UsageRepository", "Sync failed", e)
        }
    }

    suspend fun pullData() {
        val userId = userSettings.userId.first() ?: return

        try {
            val url = "${NetworkClient.BASE_URL}sync/pull"
            val response = NetworkClient.client.get(url) {
                parameter("userId", userId)
            }
            if (!response.status.isSuccess()) {
                android.util.Log.w("UsageRepository", "Pull rejected: ${response.status}")
                return
            }
            val pullResponse = response.body<PullResponse>()

            for (stat in pullResponse.stats) {
                val safeCount = stat.count.coerceAtLeast(0)
                val safeDurationMs = stat.durationSeconds.coerceAtLeast(0).toLong() * 1000L
                val source = stat.trackingSource ?: when {
                    safeCount > 0 && safeDurationMs > 0L -> "HYBRID"
                    safeDurationMs > 0L -> "USAGE_STATS"
                    else -> "ACCESSIBILITY"
                }
                usageDao.mergeUsageFromServer(
                    date = stat.date,
                    platform = stat.platform,
                    count = safeCount,
                    durationMs = safeDurationMs,
                    trackingSource = source,
                )
            }
            updateWidgets()
        } catch (e: Exception) {
            android.util.Log.e("UsageRepository", "Pull failed", e)
        }
    }

    suspend fun updateWidgets() {
        notificationHelper.getContext().let { context ->
            BrainrotWidget().updateAll(context)
            BrainrotMeterWidget().updateAll(context)
        }
    }
}
