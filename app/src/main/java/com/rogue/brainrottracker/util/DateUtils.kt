package com.rogue.brainrottracker.util

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object DateUtils {
    private const val ISO_DATE_PATTERN = "yyyy-MM-dd"

    private fun isoFormatter(timeZone: TimeZone = TimeZone.getDefault()): SimpleDateFormat =
        SimpleDateFormat(ISO_DATE_PATTERN, Locale.ROOT).apply {
            this.timeZone = timeZone
            isLenient = false
        }

    /** Current local calendar date formatted as `YYYY-MM-DD` using ASCII digits (`Locale.ROOT`). */
    fun todayIsoDate(): String = formatIsoDate(System.currentTimeMillis())

    /** Formats epoch millis into local calendar `YYYY-MM-DD` using `Locale.ROOT`. */
    fun formatIsoDate(timeMs: Long): String = isoFormatter().format(Date(timeMs))

    /** Local ISO date string [days] calendar days before today (e.g. `days = 6` for a 7-day window). */
    fun daysAgoIsoDate(days: Int): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -days)
        return isoFormatter().format(cal.time)
    }

    /**
     * Returns DST-safe local day bounds `[startMs, endExclusiveMs)` for an ISO `YYYY-MM-DD` date.
     * Uses `Calendar.add(DAY_OF_YEAR, 1)` rather than adding `86_400_000L` to handle 23h/25h DST days.
     */
    fun localDayBoundsMs(isoDate: String): Pair<Long, Long> {
        val parsed = try {
            isoFormatter().parse(isoDate)
        } catch (_: Exception) {
            null
        } ?: Date()

        val startCal = Calendar.getInstance().apply {
            time = parsed
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val endCal = (startCal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, 1)
        }
        return startCal.timeInMillis to endCal.timeInMillis
    }

    /** Formats duration in milliseconds as compact human text (e.g. `"0m"`, `"42m"`, `"1h 12m"`). */
    fun formatDuration(durationMs: Long): String {
        val totalMinutes = (durationMs.coerceAtLeast(0L) / 60_000L)
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return if (hours > 0L) "${hours}h ${minutes}m" else "${minutes}m"
    }

    /**
     * Emits the current local ISO date (`YYYY-MM-DD`) immediately, whenever the system date,
     * time, or timezone changes, and right after local midnight rolls over.
     */
    fun dateTickFlow(context: Context): Flow<String> = callbackFlow {
        val appContext = context.applicationContext
        trySend(todayIsoDate())

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                trySend(todayIsoDate())
            }
        }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(appContext, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        val midnightJob = launch {
            while (true) {
                val now = System.currentTimeMillis()
                val (_, nextMidnight) = localDayBoundsMs(todayIsoDate())
                val waitMs = (nextMidnight - now + 500L).coerceAtLeast(1_000L)
                delay(waitMs)
                trySend(todayIsoDate())
            }
        }

        awaitClose {
            midnightJob.cancel()
            try {
                appContext.unregisterReceiver(receiver)
            } catch (_: IllegalArgumentException) {
                // Receiver already unregistered
            }
        }
    }.distinctUntilChanged()
}
