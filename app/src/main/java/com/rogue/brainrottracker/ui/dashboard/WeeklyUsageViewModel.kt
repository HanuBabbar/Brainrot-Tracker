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
import kotlinx.coroutines.flow.stateIn

enum class UsageChartMetric { TIME, SWIPES }

data class SessionStats(
    val averageMinutes: Int,
    val longestMinutes: Int,
    val sessionCount: Int,
)

@OptIn(ExperimentalCoroutinesApi::class)
class WeeklyUsageViewModel(
    private val repository: UsageRepository,
    private val userSettings: UserSettings? = null,
) : ViewModel() {

    private val _currentDate = MutableStateFlow(DateUtils.todayIsoDate())
    val currentDate: StateFlow<String> = _currentDate.asStateFlow()

    private val _usageAccessGranted = MutableStateFlow(false)
    private val _accessibilityEnabled = MutableStateFlow(false)

    fun updatePermissionStatus(usageAccessGranted: Boolean, accessibilityEnabled: Boolean) {
        _usageAccessGranted.value = usageAccessGranted
        _accessibilityEnabled.value = accessibilityEnabled
    }

    fun updateCurrentDate(isoDate: String) {
        if (_currentDate.value != isoDate) {
            _currentDate.value = isoDate
        }
    }

    val weeklyUsage: StateFlow<List<UsageEntity>> = _currentDate
        .flatMapLatest { today -> repository.getWeeklyUsageFlow(today) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val effectiveMode: StateFlow<TrackingMode> = if (userSettings != null) {
        combine(
            userSettings.trackingMode,
            _usageAccessGranted,
            _accessibilityEnabled,
        ) { preferred, usageGranted, accessibilityOn ->
            UserSettings.resolveEffectiveMode(
                preferred = preferred,
                usageAccessGranted = usageGranted,
                accessibilityEnabled = accessibilityOn,
                hasLegacyState = false,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TrackingMode.USAGE_STATS)
    } else {
        MutableStateFlow(TrackingMode.USAGE_STATS).asStateFlow()
    }

    val hasAnySwipeData: StateFlow<Boolean> = weeklyUsage
        .map { list -> list.any { it.count > 0 } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val hasMixedSources: StateFlow<Boolean> = weeklyUsage
        .map { list ->
            val sources = list.map { it.trackingSource }.toSet()
            sources.contains("HYBRID") || (sources.contains("USAGE_STATS") && sources.contains("ACCESSIBILITY"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val todaySessionStats: StateFlow<SessionStats> = _currentDate
        .flatMapLatest { today -> repository.getSessionsForDay(today) }
        .map { sessions ->
            val durationsMs = sessions.mapNotNull { s ->
                when {
                    s.durationMs > 0L -> s.durationMs
                    s.endTime != null && s.endTime >= s.startTime -> s.endTime - s.startTime
                    else -> null
                }
            }
            SessionStats(
                averageMinutes = if (durationsMs.isNotEmpty()) (durationsMs.average() / 60_000.0).toInt() else 0,
                longestMinutes = if (durationsMs.isNotEmpty()) (durationsMs.max() / 60_000L).toInt() else 0,
                sessionCount = sessions.size,
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SessionStats(0, 0, 0))
}
