package com.rogue.brainrottracker.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rogue.brainrottracker.data.local.UsageEntity
import com.rogue.brainrottracker.data.preferences.TrackingMode
import com.rogue.brainrottracker.data.preferences.UserSettings
import com.rogue.brainrottracker.data.repository.UsageRepository
import com.rogue.brainrottracker.util.DateUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class DayTotal(
    val weekday: String,
    val dayOfMonth: String,
    val total: Int,
    val totalDurationMs: Long = 0L,
    val isToday: Boolean,
)

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModel(
    private val repository: UsageRepository,
    private val userSettings: UserSettings
) : ViewModel() {

    private val _currentDate = MutableStateFlow(DateUtils.todayIsoDate())
    private val _usageAccessGranted = MutableStateFlow(false)
    private val _accessibilityEnabled = MutableStateFlow(false)

    val usageAccessGranted: StateFlow<Boolean> = _usageAccessGranted.asStateFlow()
    val accessibilityEnabled: StateFlow<Boolean> = _accessibilityEnabled.asStateFlow()

    fun updatePermissionStatus(usageAccessGranted: Boolean, accessibilityEnabled: Boolean) {
        _usageAccessGranted.value = usageAccessGranted
        _accessibilityEnabled.value = accessibilityEnabled
    }

    fun updateCurrentDate(isoDate: String) {
        if (_currentDate.value != isoDate) {
            _currentDate.value = isoDate
        }
    }

    private val weeklyStream = _currentDate
        .flatMapLatest { today -> repository.getWeeklyUsageFlow(today) }
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5000), replay = 1)

    private fun yesterdayFor(today: String): String {
        val (todayStart, _) = DateUtils.localDayBoundsMs(today)
        val cal = Calendar.getInstance().apply {
            timeInMillis = todayStart
            add(Calendar.DAY_OF_YEAR, -1)
        }
        return DateUtils.formatIsoDate(cal.timeInMillis)
    }

    /** Full [UsageEntity] rows for today keyed by canonical platform name. */
    val todayUsageRows: StateFlow<Map<String, UsageEntity>> = combine(weeklyStream, _currentDate) { list, today ->
        list.filter { it.date == today }
            .associateBy { it.platform }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    /** Full [UsageEntity] rows for yesterday keyed by canonical platform name. */
    val yesterdayUsageRows: StateFlow<Map<String, UsageEntity>> = combine(weeklyStream, _currentDate) { list, today ->
        val yesterday = yesterdayFor(today)
        list.filter { it.date == yesterday }
            .associateBy { it.platform }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    /** Per-platform swipe counts for today, e.g. {"Instagram" to 14, "YouTube" to 3}. */
    val todayStats: StateFlow<Map<String, Int>> = todayUsageRows
        .map { rows -> rows.mapValues { it.value.count } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    /** Per-platform swipe counts for yesterday — used to compute deltas. */
    val yesterdayStats: StateFlow<Map<String, Int>> = yesterdayUsageRows
        .map { rows -> rows.mapValues { it.value.count } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    /** Total tracked foreground duration (ms) for today across all platforms. */
    val todayTotalDurationMs: StateFlow<Long> = todayUsageRows
        .map { rows -> rows.values.sumOf { it.durationMs } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    /** Stored user preference (null before user explicitly chooses a mode). */
    val preferredMode: StateFlow<TrackingMode?> = userSettings.trackingMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val hasDismissedDisclosure: StateFlow<Boolean> = userSettings.hasDismissedDisclosure
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    /** Resolved runtime mode based on preference + currently granted OS permissions. */
    val effectiveMode: StateFlow<TrackingMode> = combine(
        userSettings.trackingMode,
        _usageAccessGranted,
        _accessibilityEnabled,
        userSettings.authMode,
    ) { preferred, usageGranted, accessibilityOn, _ ->
        UserSettings.resolveEffectiveMode(
            preferred = preferred,
            usageAccessGranted = usageGranted,
            accessibilityEnabled = accessibilityOn,
            hasLegacyState = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TrackingMode.USAGE_STATS)

    /** The user's configured daily swipe limit. */
    val dailyLimit: StateFlow<Int> = userSettings.dailyLimit
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings.DEFAULT_DAILY_SWIPE_LIMIT)

    /** The user's configured daily time limit in minutes. */
    val dailyTimeLimitMinutes: StateFlow<Int> = userSettings.dailyTimeLimitMinutes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings.DEFAULT_DAILY_TIME_LIMIT_MINUTES)

    val isPerfectWeek: StateFlow<Boolean> = combine(
        weeklyStream,
        effectiveMode,
        userSettings.dailyLimit,
        userSettings.dailyTimeLimitMinutes,
    ) { list, mode, swipeLimit, timeLimitMinutes ->
        val dailyGrouped = list.groupBy { it.date }
        if (dailyGrouped.size < 7) return@combine false
        if (mode == TrackingMode.USAGE_STATS) {
            val limitMs = timeLimitMinutes.toLong() * 60_000L
            dailyGrouped.none { (_, entries) -> entries.sumOf { it.durationMs } >= limitMs }
        } else {
            dailyGrouped.none { (_, entries) -> entries.sumOf { it.count } >= swipeLimit }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    /** Per-day totals for the last 7 calendar days (oldest→newest), zero-filled for missing days. */
    val weeklyDailyTotals: StateFlow<List<DayTotal>> = combine(weeklyStream, _currentDate) { list, today ->
        val byDate = list.groupBy { it.date }
        val (todayStart, _) = DateUtils.localDayBoundsMs(today)
        val labelFmt = SimpleDateFormat("EEE", Locale.ROOT)
        val dayFmt = SimpleDateFormat("d", Locale.ROOT)
        (6 downTo 0).map { back ->
            val cal = Calendar.getInstance().apply {
                timeInMillis = todayStart
                add(Calendar.DAY_OF_YEAR, -back)
            }
            val key = DateUtils.formatIsoDate(cal.timeInMillis)
            val entries = byDate[key].orEmpty()
            DayTotal(
                weekday = labelFmt.format(cal.time),
                dayOfMonth = dayFmt.format(cal.time),
                total = entries.sumOf { it.count },
                totalDurationMs = entries.sumOf { it.durationMs },
                isToday = back == 0,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val userName: StateFlow<String?> = userSettings.userName
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val friendCode: StateFlow<String?> = userSettings.friendCode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** Minutes elapsed in the current (still-warm) scrolling session, or null if idle. */
    val activeSessionMinutes: StateFlow<Int?> = repository.observeActiveSessionMinutes()
        .map { session ->
            session?.let {
                val end = it.endTime ?: it.startTime
                val durationMs = maxOf(0L, if (it.durationMs > 0L) it.durationMs else end - it.startTime)
                (durationMs / 60_000L).toInt()
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
}
