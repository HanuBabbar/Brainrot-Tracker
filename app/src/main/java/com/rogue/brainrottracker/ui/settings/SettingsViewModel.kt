package com.rogue.brainrottracker.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rogue.brainrottracker.data.preferences.AuthMode
import com.rogue.brainrottracker.data.preferences.CPUMode
import com.rogue.brainrottracker.data.preferences.ThemeMode
import com.rogue.brainrottracker.data.preferences.TrackingMode
import com.rogue.brainrottracker.data.preferences.UserSettings
import com.rogue.brainrottracker.data.remote.ProfileApiService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val userSettings: UserSettings
) : ViewModel() {

    private val _updateNameState = MutableStateFlow<UiState>(UiState.Idle)
    val updateNameState = _updateNameState.asStateFlow()

    private val _usageAccessGranted = MutableStateFlow(false)
    val usageAccessGranted: StateFlow<Boolean> = _usageAccessGranted.asStateFlow()

    private val _accessibilityEnabled = MutableStateFlow(false)
    val accessibilityEnabled: StateFlow<Boolean> = _accessibilityEnabled.asStateFlow()

    fun updatePermissionStatus(usageAccessGranted: Boolean, accessibilityEnabled: Boolean) {
        _usageAccessGranted.value = usageAccessGranted
        _accessibilityEnabled.value = accessibilityEnabled
    }

    sealed class UiState {
        object Idle : UiState()
        object Loading : UiState()
        data class Success(val message: String) : UiState()
        data class Error(val message: String) : UiState()
    }

    val userId: StateFlow<String?> = userSettings.userId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val authMode: StateFlow<AuthMode> = userSettings.authMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AuthMode.UNKNOWN)

    val userName: StateFlow<String?> = userSettings.userName
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val friendCode: StateFlow<String?> = userSettings.friendCode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val preferredMode: StateFlow<TrackingMode?> = userSettings.trackingMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val effectiveMode: StateFlow<TrackingMode> = combine(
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

    val hasDismissedDisclosure: StateFlow<Boolean> = userSettings.hasDismissedDisclosure
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val dailyLimit: StateFlow<Int> = userSettings.dailyLimit
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings.DEFAULT_DAILY_SWIPE_LIMIT)

    val dailyTimeLimitMinutes: StateFlow<Int> = userSettings.dailyTimeLimitMinutes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings.DEFAULT_DAILY_TIME_LIMIT_MINUTES)

    val cpuMode: StateFlow<CPUMode> = userSettings.cpuMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CPUMode.MEDIUM)

    val vibrationEnabled: StateFlow<Boolean> = userSettings.vibrationEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val persistentNotificationEnabled: StateFlow<Boolean> = userSettings.persistentNotificationEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val strictModeEnabled: StateFlow<Boolean> = userSettings.strictModeEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val themeMode: StateFlow<ThemeMode> = userSettings.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemeMode.SYSTEM)

    val cooldownDurationMinutes: StateFlow<Int> = userSettings.cooldownDurationMinutes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 15)

    val breatheScreenEnabled: StateFlow<Boolean> = userSettings.breatheScreenEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val breatheIntervalReels: StateFlow<Int> = userSettings.breatheIntervalReels
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 20)

    val grayscaleRampEnabled: StateFlow<Boolean> = userSettings.grayscaleRampEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    fun setTrackingMode(mode: TrackingMode) {
        viewModelScope.launch {
            userSettings.setTrackingMode(mode)
        }
    }

    fun setHasDismissedDisclosure(dismissed: Boolean) {
        viewModelScope.launch {
            userSettings.setHasDismissedDisclosure(dismissed)
        }
    }

    fun setDailyLimit(limit: Int) {
        viewModelScope.launch {
            userSettings.setDailyLimit(limit)
        }
    }

    fun setDailyTimeLimitMinutes(minutes: Int) {
        viewModelScope.launch {
            userSettings.setDailyTimeLimitMinutes(minutes)
        }
    }

    fun setCPUMode(mode: CPUMode) {
        viewModelScope.launch {
            userSettings.setCPUMode(mode)
        }
    }

    fun setVibrationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userSettings.setVibrationEnabled(enabled)
        }
    }

    fun setPersistentNotificationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userSettings.setPersistentNotificationEnabled(enabled)
        }
    }

    fun setStrictModeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userSettings.setStrictModeEnabled(enabled)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            userSettings.setThemeMode(mode)
        }
    }

    fun setCooldownDurationMinutes(minutes: Int) {
        viewModelScope.launch {
            userSettings.setCooldownDurationMinutes(minutes)
        }
    }

    fun setBreatheScreenEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userSettings.setBreatheScreenEnabled(enabled)
        }
    }

    fun setBreatheIntervalReels(count: Int) {
        viewModelScope.launch {
            userSettings.setBreatheIntervalReels(count)
        }
    }

    fun setGrayscaleRampEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userSettings.setGrayscaleRampEnabled(enabled)
        }
    }

    fun updateUserName(newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isBlank()) {
            _updateNameState.value = UiState.Error("Name cannot be empty")
            return
        }

        viewModelScope.launch {
            val currentUserId = userSettings.userId.firstOrNull()
            if (currentUserId == null) {
                _updateNameState.value = UiState.Error("User ID not found. Try logging in again.")
                return@launch
            }

            _updateNameState.value = UiState.Loading
            val result = ProfileApiService.updateProfileName(currentUserId, trimmed)

            result.onSuccess {
                userSettings.setUserName(trimmed)
                _updateNameState.value = UiState.Success("Profile updated successfully")
            }.onFailure { error ->
                _updateNameState.value = UiState.Error(error.message ?: "Failed to update profile")
            }
        }
    }

    fun resetUpdateNameState() {
        _updateNameState.value = UiState.Idle
    }

    fun logout(onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            userSettings.setUserId(null)
            userSettings.setFriendCode(null)
            userSettings.setUserName(null)
            userSettings.clearNotifiedFriendRequests()
            userSettings.setAuthMode(AuthMode.UNKNOWN)
            onComplete()
        }
    }
}
