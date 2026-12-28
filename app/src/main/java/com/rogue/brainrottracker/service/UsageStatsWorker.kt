package com.rogue.brainrottracker.service

import android.content.Context
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.rogue.brainrottracker.data.local.AppDatabase
import com.rogue.brainrottracker.data.preferences.UserSettings
import com.rogue.brainrottracker.data.remote.FriendsApiService
import com.rogue.brainrottracker.data.repository.UsageRepository
import com.rogue.brainrottracker.util.DateUtils
import com.rogue.brainrottracker.util.NotificationHelper
import com.rogue.brainrottracker.widget.BrainrotMeterWidget
import com.rogue.brainrottracker.widget.BrainrotWidget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class UsageStatsWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        val database = AppDatabase.getDatabase(context)
        val userSettings = UserSettings(context)
        val notificationHelper = NotificationHelper(context)
        val repository = UsageRepository(
            database.usageDao(),
            userSettings,
            notificationHelper,
            database.sessionDao()
        )

        var collectedUsage = false

        try {
            if (UsageStatsCollector.hasUsageAccess(context)) {
                val nowMs = System.currentTimeMillis()
                val today = DateUtils.todayIsoDate()
                val (todayStartMs, _) = DateUtils.localDayBoundsMs(today)
                val lastPollMs = userSettings.lastUsageStatsPollMs.first()

                // Finalize yesterday once after crossing midnight so late-night usage isn't lost.
                if (lastPollMs in 1L until todayStartMs) {
                    val yesterday = DateUtils.daysAgoIsoDate(1)
                    val yesterdaySnapshot = UsageStatsCollector.collectDaySnapshot(context, yesterday, nowMs)
                    repository.saveUsageStatsSnapshot(
                        date = yesterday,
                        platformDurationsMs = yesterdaySnapshot.platformDurationsMs,
                        sessions = yesterdaySnapshot.sessions,
                    )
                }

                val todaySnapshot = UsageStatsCollector.collectDaySnapshot(context, today, nowMs)
                repository.saveUsageStatsSnapshot(
                    date = today,
                    platformDurationsMs = todaySnapshot.platformDurationsMs,
                    sessions = todaySnapshot.sessions,
                )
                userSettings.setLastUsageStatsPollMs(nowMs)
                collectedUsage = true

                // Daily time-limit notification (deduped via lastTimeNotifiedDate).
                val totalDurationMs = todaySnapshot.platformDurationsMs.values.sum()
                val limitMinutes = userSettings.dailyTimeLimitMinutes.first()
                val lastTimeNotified = userSettings.lastTimeNotifiedDate.first()
                val totalMinutes = (totalDurationMs / 60_000L).toInt()
                if (limitMinutes > 0 && totalMinutes >= limitMinutes && lastTimeNotified != today) {
                    val vibrate = userSettings.vibrationEnabled.first()
                    notificationHelper.sendTimeLimitReachedNotification(totalMinutes, limitMinutes, vibrate)
                    userSettings.setLastTimeNotifiedDate(today)
                }

                if (userSettings.userId.first() != null) {
                    try {
                        repository.syncData()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "UsageStats background sync failed: ${e.message}")
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error collecting UsageStats snapshot: ${e.message}")
        }

        // Refresh widgets on each run (also handles midnight rollover when AccessibilityService is off).
        try {
            BrainrotWidget().updateAll(context)
            BrainrotMeterWidget().updateAll(context)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error updating widgets from worker: ${e.message}")
        }

        // Friend-request polling (replaces leaky while(true) loop in BrainrotTrackerService).
        try {
            val userId = userSettings.userId.first()
            if (userId != null && NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                val response = FriendsApiService.getFriends(userId).getOrNull()
                if (response != null) {
                    val notifiedSet = userSettings.notifiedFriendRequests.first()
                    response.pendingRequests.forEach { pendingUser ->
                        if (!notifiedSet.contains(pendingUser.userId)) {
                            notificationHelper.sendFriendRequestNotification(
                                friendName = pendingUser.name,
                                friendId = pendingUser.userId
                            )
                            userSettings.addNotifiedFriendRequest(pendingUser.userId)
                        }
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error polling friends in worker: ${e.message}")
        }

        Log.d(TAG, "UsageStatsWorker complete (collectedUsage=$collectedUsage)")
        return Result.success()
    }

    companion object {
        private const val TAG = "BrainrotTracker"
        const val UNIQUE_WORK_NAME = "brainrot_usage_stats_periodic"
        const val ONE_TIME_WORK_NAME = "brainrot_usage_stats_now"

        fun schedulePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<UsageStatsWorker>(15, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun enqueueImmediate(context: Context) {
            val request = OneTimeWorkRequestBuilder<UsageStatsWorker>().build()
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                ONE_TIME_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
