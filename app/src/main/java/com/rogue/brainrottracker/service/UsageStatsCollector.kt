package com.rogue.brainrottracker.service

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import com.rogue.brainrottracker.data.local.SessionEntity
import com.rogue.brainrottracker.util.DateUtils

data class UsageStatsDaySnapshot(
    val date: String,
    val platformDurationsMs: Map<String, Long>,
    val sessions: List<SessionEntity>,
)

internal data class RawUsageEvent(
    val packageName: String?,
    val eventType: Int,
    val timestampMs: Long,
)

object UsageStatsCollector {

    private const val PRE_MIDNIGHT_LOOKBACK_MS = 6L * 60L * 60L * 1000L
    private const val SESSION_COALESCE_GAP_MS = 2_000L
    private const val EVENT_ACTIVITY_RESUMED = 1 // MOVE_TO_FOREGROUND (API < 29) / ACTIVITY_RESUMED (API 29+)
    private const val EVENT_ACTIVITY_PAUSED = 2  // MOVE_TO_BACKGROUND (API < 29) / ACTIVITY_PAUSED (API 29+)
    private const val EVENT_ACTIVITY_STOPPED = 23
    private const val EVENT_SCREEN_NON_INTERACTIVE = 16
    private const val EVENT_KEYGUARD_SHOWN = 17

    const val SOURCE_USAGE_STATS = "USAGE_STATS"

    private val packageToDisplayName: Map<String, String> = mapOf(
        "com.instagram.android" to "Instagram",
        "com.google.android.youtube" to "YouTube",
        "com.zhiliaoapp.musically" to "TikTok",
        "com.ss.android.ugc.trill" to "TikTok",
    )

    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun openUsageAccessSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            context.startActivity(
                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }

    fun collectDaySnapshot(
        context: Context,
        isoDate: String,
        nowMs: Long = System.currentTimeMillis(),
    ): UsageStatsDaySnapshot {
        val (dayStartMs, dayEndExclusiveMs) = DateUtils.localDayBoundsMs(isoDate)
        val queryEndMs = minOf(nowMs, dayEndExclusiveMs)
        if (queryEndMs <= dayStartMs || !hasUsageAccess(context)) {
            return UsageStatsDaySnapshot(
                date = isoDate,
                platformDurationsMs = emptyMap(),
                sessions = emptyList(),
            )
        }

        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return UsageStatsDaySnapshot(isoDate, emptyMap(), emptyList())

        val lookbackStartMs = (dayStartMs - PRE_MIDNIGHT_LOOKBACK_MS).coerceAtLeast(0L)
        val rawEvents = mutableListOf<RawUsageEvent>()
        val usageEvents = usm.queryEvents(lookbackStartMs, queryEndMs)
        if (usageEvents != null) {
            val event = UsageEvents.Event()
            while (usageEvents.hasNextEvent()) {
                usageEvents.getNextEvent(event)
                val type = event.eventType
                if (
                    type == EVENT_ACTIVITY_RESUMED ||
                    type == EVENT_ACTIVITY_PAUSED ||
                    type == EVENT_ACTIVITY_STOPPED ||
                    type == EVENT_SCREEN_NON_INTERACTIVE ||
                    type == EVENT_KEYGUARD_SHOWN
                ) {
                    rawEvents.add(
                        RawUsageEvent(
                            packageName = event.packageName,
                            eventType = type,
                            timestampMs = event.timeStamp
                        )
                    )
                }
            }
        }

        return aggregateEvents(
            isoDate = isoDate,
            dayStartMs = dayStartMs,
            queryEndMs = queryEndMs,
            events = rawEvents,
        )
    }

    internal fun aggregateEvents(
        isoDate: String,
        dayStartMs: Long,
        queryEndMs: Long,
        events: List<RawUsageEvent>,
    ): UsageStatsDaySnapshot {
        if (queryEndMs <= dayStartMs) {
            return UsageStatsDaySnapshot(isoDate, emptyMap(), emptyList())
        }

        val sorted = events.sortedBy { it.timestampMs }
        // Track currently foregrounded tracked platform (only one foreground app at a time on standard Android;
        // also guard against delayed PAUSED events when another app takes focus).
        var openPlatform: String? = null
        var openStartMs = 0L
        val rawIntervals = mutableListOf<Triple<String, Long, Long>>()

        fun closeOpenAt(endMs: Long) {
            val platform = openPlatform ?: return
            val clampedStart = maxOf(openStartMs, dayStartMs)
            val clampedEnd = minOf(endMs, queryEndMs)
            if (clampedEnd > clampedStart) {
                rawIntervals.add(Triple(platform, clampedStart, clampedEnd))
            }
            openPlatform = null
            openStartMs = 0L
        }

        for (ev in sorted) {
            when (ev.eventType) {
                EVENT_SCREEN_NON_INTERACTIVE,
                EVENT_KEYGUARD_SHOWN -> {
                    closeOpenAt(ev.timestampMs)
                }

                EVENT_ACTIVITY_RESUMED -> {
                    val pkg = ev.packageName ?: continue
                    val trackedPlatform = packageToDisplayName[pkg]
                    if (trackedPlatform == null) {
                        // Another non-tracked app moved to foreground.
                        closeOpenAt(ev.timestampMs)
                    } else if (openPlatform != trackedPlatform) {
                        closeOpenAt(ev.timestampMs)
                        openPlatform = trackedPlatform
                        openStartMs = ev.timestampMs
                    }
                    // Same platform resuming another internal activity keeps the current session open.
                }

                EVENT_ACTIVITY_PAUSED,
                EVENT_ACTIVITY_STOPPED -> {
                    val pkg = ev.packageName ?: continue
                    val trackedPlatform = packageToDisplayName[pkg] ?: continue
                    if (openPlatform == trackedPlatform) {
                        closeOpenAt(ev.timestampMs)
                    }
                }
            }
        }

        // Keep any still-open session capped at min(now, dayEndExclusive).
        if (openPlatform != null) {
            closeOpenAt(queryEndMs)
        }

        // Coalesce quick intra-package transitions (e.g., internal activity hops / brief overlays).
        val mergedIntervals = mutableListOf<Triple<String, Long, Long>>()
        for (interval in rawIntervals) {
            val last = mergedIntervals.lastOrNull()
            if (last != null && last.first == interval.first && interval.second - last.third <= SESSION_COALESCE_GAP_MS) {
                mergedIntervals[mergedIntervals.lastIndex] = Triple(
                    last.first,
                    last.second,
                    maxOf(last.third, interval.third)
                )
            } else {
                mergedIntervals.add(interval)
            }
        }

        val durations = linkedMapOf<String, Long>()
        val sessions = mergedIntervals.map { (platform, start, end) ->
            val durationMs = maxOf(0L, end - start)
            durations[platform] = (durations[platform] ?: 0L) + durationMs
            SessionEntity(
                platform = platform,
                startTime = start,
                endTime = end,
                swipeCount = 0,
                source = SOURCE_USAGE_STATS,
                durationMs = durationMs,
            )
        }

        return UsageStatsDaySnapshot(
            date = isoDate,
            platformDurationsMs = durations,
            sessions = sessions,
        )
    }
}
