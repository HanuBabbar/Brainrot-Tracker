package com.rogue.brainrottracker.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException

// Define the dataStore extension on Context with corruption recovery
val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "user_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class UserSettings(private val context: Context) {

    companion object {
        private val AUTH_MODE_KEY = stringPreferencesKey("auth_mode")
        private val DAILY_LIMIT_KEY = intPreferencesKey("daily_limit")
        private val DAILY_TIME_LIMIT_MINUTES_KEY = intPreferencesKey("daily_time_limit_minutes")
        private val LAST_NOTIFIED_DATE_KEY = stringPreferencesKey("last_notified_date")
        private val LAST_TIME_NOTIFIED_DATE_KEY = stringPreferencesKey("last_time_notified_date")
        private val CPU_MODE_KEY = stringPreferencesKey("cpu_mode")
        private val USER_ID_KEY = stringPreferencesKey("user_id")
        private val FRIEND_CODE_KEY = stringPreferencesKey("friend_code")
        private val USER_NAME_KEY = stringPreferencesKey("user_name")
        private val VIBRATION_ENABLED_KEY = booleanPreferencesKey("vibration_enabled")
        private val THEME_MODE_KEY = stringPreferencesKey("theme_mode")
        private val PERSISTENT_NOTIFICATION_ENABLED_KEY = booleanPreferencesKey("persistent_notification_enabled")
        private val STRICT_MODE_ENABLED_KEY = booleanPreferencesKey("strict_mode_enabled")
        private val NOTIFIED_FRIEND_REQUESTS_KEY = stringSetPreferencesKey("notified_friend_requests")
        private val COOLDOWN_DURATION_MINUTES_KEY = intPreferencesKey("cooldown_duration_minutes")
        private val COOLDOWN_UNTIL_KEY = longPreferencesKey("cooldown_until")
        private val BREATHE_SCREEN_ENABLED_KEY = booleanPreferencesKey("breathe_screen_enabled")
        private val BREATHE_INTERVAL_REELS_KEY = intPreferencesKey("breathe_interval_reels")
        private val GRAYSCALE_RAMP_ENABLED_KEY = booleanPreferencesKey("grayscale_ramp_enabled")
        private val TRACKING_MODE_KEY = stringPreferencesKey("tracking_mode")
        private val LAST_USAGE_STATS_POLL_MS_KEY = longPreferencesKey("last_usage_stats_poll_ms")
        private val HAS_DISMISSED_DISCLOSURE_KEY = booleanPreferencesKey("has_dismissed_disclosure")

        const val DEFAULT_DAILY_SWIPE_LIMIT = 100
        const val DEFAULT_DAILY_TIME_LIMIT_MINUTES = 60
        const val MIN_TIME_LIMIT_MINUTES = 1
        const val MAX_TIME_LIMIT_MINUTES = 480

        /**
         * Resolves the effective runtime [TrackingMode] from actual granted OS permissions,
         * the user's stored preference, and whether this is a legacy install.
         *
         * OS reality takes precedence whenever Accessibility is enabled: `BrainrotTrackerService`
         * is actively running and banking/UPI apps will detect it, so this never reports
         * UPI-safe [TrackingMode.USAGE_STATS] while Accessibility is turned on.
         */
        fun resolveEffectiveMode(
            preferred: TrackingMode?,
            usageAccessGranted: Boolean,
            accessibilityEnabled: Boolean,
            hasLegacyState: Boolean,
        ): TrackingMode = when {
            usageAccessGranted && accessibilityEnabled -> TrackingMode.HYBRID
            accessibilityEnabled -> TrackingMode.ACCESSIBILITY_ONLY
            usageAccessGranted -> TrackingMode.USAGE_STATS
            preferred == TrackingMode.ACCESSIBILITY_ONLY -> TrackingMode.ACCESSIBILITY_ONLY
            preferred == null && hasLegacyState -> TrackingMode.ACCESSIBILITY_ONLY
            else -> TrackingMode.USAGE_STATS
        }
    }

    private val safeData: Flow<Preferences>
        get() = context.dataStore.data.catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }

    suspend fun setAuthMode(mode: AuthMode) {
        context.dataStore.edit { prefs ->
            prefs[AUTH_MODE_KEY] = mode.name
        }
    }

    suspend fun setDailyLimit(limit: Int) {
        context.dataStore.edit { prefs ->
            prefs[DAILY_LIMIT_KEY] = limit.coerceAtLeast(1)
        }
    }

    suspend fun setDailyTimeLimitMinutes(minutes: Int) {
        context.dataStore.edit { prefs ->
            prefs[DAILY_TIME_LIMIT_MINUTES_KEY] = minutes.coerceIn(MIN_TIME_LIMIT_MINUTES, MAX_TIME_LIMIT_MINUTES)
        }
    }

    suspend fun setLastNotifiedDate(date: String) {
        context.dataStore.edit { prefs ->
            prefs[LAST_NOTIFIED_DATE_KEY] = date
        }
    }

    suspend fun setLastTimeNotifiedDate(date: String) {
        context.dataStore.edit { prefs ->
            prefs[LAST_TIME_NOTIFIED_DATE_KEY] = date
        }
    }

    suspend fun setCPUMode(mode: CPUMode) {
        context.dataStore.edit { prefs ->
            prefs[CPU_MODE_KEY] = mode.name
        }
    }

    suspend fun setUserId(userId: String?) {
        context.dataStore.edit { prefs ->
            if (userId != null) {
                prefs[USER_ID_KEY] = userId
            } else {
                prefs.remove(USER_ID_KEY)
            }
        }
    }

    suspend fun setFriendCode(code: String?) {
        context.dataStore.edit { prefs ->
            if (code != null) {
                prefs[FRIEND_CODE_KEY] = code
            } else {
                prefs.remove(FRIEND_CODE_KEY)
            }
        }
    }

    suspend fun setUserName(name: String?) {
        context.dataStore.edit { prefs ->
            if (name != null) {
                prefs[USER_NAME_KEY] = name
            } else {
                prefs.remove(USER_NAME_KEY)
            }
        }
    }

    suspend fun setVibrationEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[VIBRATION_ENABLED_KEY] = enabled
        }
    }

    suspend fun setPersistentNotificationEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[PERSISTENT_NOTIFICATION_ENABLED_KEY] = enabled
        }
    }

    suspend fun setStrictModeEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[STRICT_MODE_ENABLED_KEY] = enabled
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[THEME_MODE_KEY] = mode.name
        }
    }

    suspend fun addNotifiedFriendRequest(friendId: String) {
        context.dataStore.edit { prefs ->
            val currentSet = prefs[NOTIFIED_FRIEND_REQUESTS_KEY] ?: emptySet()
            prefs[NOTIFIED_FRIEND_REQUESTS_KEY] = currentSet + friendId
        }
    }

    suspend fun clearNotifiedFriendRequests() {
        context.dataStore.edit { prefs ->
            prefs.remove(NOTIFIED_FRIEND_REQUESTS_KEY)
        }
    }

    suspend fun setCooldownDurationMinutes(minutes: Int) {
        context.dataStore.edit { prefs -> prefs[COOLDOWN_DURATION_MINUTES_KEY] = minutes.coerceAtLeast(1) }
    }

    suspend fun setCooldownUntil(epochMillis: Long) {
        context.dataStore.edit { prefs -> prefs[COOLDOWN_UNTIL_KEY] = epochMillis }
    }

    suspend fun setBreatheScreenEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[BREATHE_SCREEN_ENABLED_KEY] = enabled }
    }

    suspend fun setBreatheIntervalReels(count: Int) {
        context.dataStore.edit { prefs -> prefs[BREATHE_INTERVAL_REELS_KEY] = count.coerceAtLeast(1) }
    }

    suspend fun setGrayscaleRampEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[GRAYSCALE_RAMP_ENABLED_KEY] = enabled }
    }

    suspend fun setTrackingMode(mode: TrackingMode) {
        context.dataStore.edit { prefs ->
            prefs[TRACKING_MODE_KEY] = mode.name
        }
    }

    suspend fun setLastUsageStatsPollMs(ts: Long) {
        context.dataStore.edit { prefs ->
            prefs[LAST_USAGE_STATS_POLL_MS_KEY] = ts.coerceAtLeast(0L)
        }
    }

    suspend fun setHasDismissedDisclosure(dismissed: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[HAS_DISMISSED_DISCLOSURE_KEY] = dismissed
        }
    }

    val authMode: Flow<AuthMode> = safeData.map { prefs ->
        val stored = prefs[AUTH_MODE_KEY]
        try {
            stored?.let { AuthMode.valueOf(it) } ?: AuthMode.UNKNOWN
        } catch (e: IllegalArgumentException) {
            AuthMode.UNKNOWN
        }
    }.distinctUntilChanged()

    val dailyLimit: Flow<Int> = safeData.map { prefs ->
        (prefs[DAILY_LIMIT_KEY] ?: DEFAULT_DAILY_SWIPE_LIMIT).coerceAtLeast(1)
    }.distinctUntilChanged()

    val dailyTimeLimitMinutes: Flow<Int> = safeData.map { prefs ->
        (prefs[DAILY_TIME_LIMIT_MINUTES_KEY] ?: DEFAULT_DAILY_TIME_LIMIT_MINUTES)
            .coerceIn(MIN_TIME_LIMIT_MINUTES, MAX_TIME_LIMIT_MINUTES)
    }.distinctUntilChanged()

    val lastNotifiedDate: Flow<String?> = safeData.map { prefs ->
        prefs[LAST_NOTIFIED_DATE_KEY]
    }.distinctUntilChanged()

    val lastTimeNotifiedDate: Flow<String?> = safeData.map { prefs ->
        prefs[LAST_TIME_NOTIFIED_DATE_KEY]
    }.distinctUntilChanged()

    val cpuMode: Flow<CPUMode> = safeData.map { prefs ->
        val stored = prefs[CPU_MODE_KEY]
        try {
            stored?.let { CPUMode.valueOf(it) } ?: CPUMode.MEDIUM
        } catch (e: IllegalArgumentException) {
            CPUMode.MEDIUM
        }
    }.distinctUntilChanged()

    val userId: Flow<String?> = safeData.map { prefs ->
        prefs[USER_ID_KEY]
    }.distinctUntilChanged()

    val friendCode: Flow<String?> = safeData.map { prefs ->
        prefs[FRIEND_CODE_KEY]
    }.distinctUntilChanged()

    val userName: Flow<String?> = safeData.map { prefs ->
        prefs[USER_NAME_KEY]
    }.distinctUntilChanged()

    val vibrationEnabled: Flow<Boolean> = safeData.map { prefs ->
        prefs[VIBRATION_ENABLED_KEY] ?: true
    }.distinctUntilChanged()

    val persistentNotificationEnabled: Flow<Boolean> = safeData.map { prefs ->
        prefs[PERSISTENT_NOTIFICATION_ENABLED_KEY] ?: false
    }.distinctUntilChanged()

    val strictModeEnabled: Flow<Boolean> = safeData.map { prefs ->
        prefs[STRICT_MODE_ENABLED_KEY] ?: false
    }.distinctUntilChanged()

    val themeMode: Flow<ThemeMode> = safeData.map { prefs ->
        val stored = prefs[THEME_MODE_KEY]
        try {
            stored?.let { ThemeMode.valueOf(it) } ?: ThemeMode.SYSTEM
        } catch (e: IllegalArgumentException) {
            ThemeMode.SYSTEM
        }
    }.distinctUntilChanged()

    val notifiedFriendRequests: Flow<Set<String>> = safeData.map { prefs ->
        prefs[NOTIFIED_FRIEND_REQUESTS_KEY] ?: emptySet()
    }.distinctUntilChanged()

    val cooldownDurationMinutes: Flow<Int> = safeData.map { prefs ->
        (prefs[COOLDOWN_DURATION_MINUTES_KEY] ?: 15).coerceAtLeast(1)
    }.distinctUntilChanged()

    val cooldownUntil: Flow<Long> = safeData.map { prefs ->
        prefs[COOLDOWN_UNTIL_KEY] ?: 0L
    }.distinctUntilChanged()

    val breatheScreenEnabled: Flow<Boolean> = safeData.map { prefs ->
        prefs[BREATHE_SCREEN_ENABLED_KEY] ?: false
    }.distinctUntilChanged()

    val breatheIntervalReels: Flow<Int> = safeData.map { prefs ->
        (prefs[BREATHE_INTERVAL_REELS_KEY] ?: 20).coerceAtLeast(1)
    }.distinctUntilChanged()

    val grayscaleRampEnabled: Flow<Boolean> = safeData.map { prefs ->
        prefs[GRAYSCALE_RAMP_ENABLED_KEY] ?: false
    }.distinctUntilChanged()

    /** Emits `null` if the user has never explicitly chosen a tracking mode. */
    val trackingMode: Flow<TrackingMode?> = safeData.map { prefs ->
        prefs[TRACKING_MODE_KEY]?.let { raw ->
            TrackingMode.entries.firstOrNull { it.name == raw }
        }
    }.distinctUntilChanged()

    val lastUsageStatsPollMs: Flow<Long> = safeData.map { prefs ->
        prefs[LAST_USAGE_STATS_POLL_MS_KEY] ?: 0L
    }.distinctUntilChanged()

    val hasDismissedDisclosure: Flow<Boolean> = safeData.map { prefs ->
        prefs[HAS_DISMISSED_DISCLOSURE_KEY] ?: false
    }.distinctUntilChanged()
}
