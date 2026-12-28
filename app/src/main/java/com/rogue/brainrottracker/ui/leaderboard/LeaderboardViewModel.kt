package com.rogue.brainrottracker.ui.leaderboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rogue.brainrottracker.data.model.LeaderboardEntry
import com.rogue.brainrottracker.data.preferences.TrackingMode
import com.rogue.brainrottracker.data.preferences.UserSettings
import com.rogue.brainrottracker.data.remote.LeaderboardApiService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

enum class LeaderboardTab { GLOBAL, FRIENDS }

enum class LeaderboardMetric(val apiValue: String, val label: String) {
    TIME("time", "Time"),
    SWIPES("swipes", "Swipes"),
}

data class LeaderboardUiState(
    val selectedMetric: LeaderboardMetric = LeaderboardMetric.TIME,
    val globalEntries: List<LeaderboardEntry> = emptyList(),
    val friendsEntries: List<LeaderboardEntry> = emptyList(),
    val globalMyRank: Int? = null,
    val friendsMyRank: Int? = null,
    val globalMyDurationSeconds: Int? = null,
    val friendsMyDurationSeconds: Int? = null,
    val date: String = "",
    val isLoadingGlobal: Boolean = false,
    val isLoadingFriends: Boolean = false,
    val errorGlobal: String? = null,
    val errorFriends: String? = null,
    val isUsageStatsOnly: Boolean = false,
)

class LeaderboardViewModel(private val userSettings: UserSettings) : ViewModel() {

    private val _uiState = MutableStateFlow(LeaderboardUiState())
    val uiState: StateFlow<LeaderboardUiState> = _uiState.asStateFlow()

    private val lastRefreshTime = mutableMapOf<Pair<LeaderboardTab, LeaderboardMetric>, Long>()
    private var currentTab: LeaderboardTab = LeaderboardTab.GLOBAL

    init {
        viewModelScope.launch {
            val storedMode = userSettings.trackingMode.first()
            _uiState.value = _uiState.value.copy(
                isUsageStatsOnly = storedMode == null || storedMode == TrackingMode.USAGE_STATS
            )
        }
        loadGlobal(_uiState.value.selectedMetric)
        loadFriends(_uiState.value.selectedMetric)
    }

    fun refresh() {
        val metric = _uiState.value.selectedMetric
        lastRefreshTime.remove(LeaderboardTab.GLOBAL to metric)
        lastRefreshTime.remove(LeaderboardTab.FRIENDS to metric)
        loadGlobal(metric)
        loadFriends(metric)
    }

    fun onMetricSelected(metric: LeaderboardMetric) {
        if (_uiState.value.selectedMetric == metric) return
        _uiState.value = _uiState.value.copy(selectedMetric = metric)
        loadGlobalIfStale(metric)
        loadFriendsIfStale(metric)
    }

    fun onTabSelected(tab: LeaderboardTab) {
        currentTab = tab
        val metric = _uiState.value.selectedMetric
        when (tab) {
            LeaderboardTab.GLOBAL -> loadGlobalIfStale(metric)
            LeaderboardTab.FRIENDS -> loadFriendsIfStale(metric)
        }
    }

    private fun loadGlobalIfStale(metric: LeaderboardMetric) {
        val now = System.currentTimeMillis()
        val last = lastRefreshTime[LeaderboardTab.GLOBAL to metric] ?: 0L
        if (now - last > THROTTLE_MS) {
            loadGlobal(metric)
        }
    }

    private fun loadFriendsIfStale(metric: LeaderboardMetric) {
        val now = System.currentTimeMillis()
        val last = lastRefreshTime[LeaderboardTab.FRIENDS to metric] ?: 0L
        if (now - last > THROTTLE_MS) {
            loadFriends(metric)
        }
    }

    private fun loadGlobal(metric: LeaderboardMetric) {
        viewModelScope.launch {
            val userId = userSettings.userId.first()
            val storedMode = userSettings.trackingMode.first()
            _uiState.value = _uiState.value.copy(
                isLoadingGlobal = true,
                errorGlobal = null,
                isUsageStatsOnly = storedMode == null || storedMode == TrackingMode.USAGE_STATS,
            )
            LeaderboardApiService.getGlobalLeaderboard(userId, metric.apiValue).fold(
                onSuccess = { response ->
                    lastRefreshTime[LeaderboardTab.GLOBAL to metric] = System.currentTimeMillis()
                    if (_uiState.value.selectedMetric == metric) {
                        _uiState.value = _uiState.value.copy(
                            globalEntries = response.leaderboard,
                            globalMyRank = response.myRank,
                            globalMyDurationSeconds = response.myDurationSeconds,
                            date = response.date.ifEmpty { _uiState.value.date },
                            isLoadingGlobal = false,
                        )
                    } else {
                        _uiState.value = _uiState.value.copy(isLoadingGlobal = false)
                    }
                },
                onFailure = {
                    if (_uiState.value.selectedMetric == metric) {
                        _uiState.value = _uiState.value.copy(
                            isLoadingGlobal = false,
                            errorGlobal = GLOBAL_ERROR_MESSAGE,
                        )
                    } else {
                        _uiState.value = _uiState.value.copy(isLoadingGlobal = false)
                    }
                }
            )
        }
    }

    private fun loadFriends(metric: LeaderboardMetric) {
        viewModelScope.launch {
            val userId = userSettings.userId.first() ?: run {
                _uiState.value = _uiState.value.copy(
                    errorFriends = "Log in to see your friends leaderboard",
                    isLoadingFriends = false,
                )
                return@launch
            }
            _uiState.value = _uiState.value.copy(isLoadingFriends = true, errorFriends = null)
            LeaderboardApiService.getFriendsLeaderboard(userId, metric.apiValue).fold(
                onSuccess = { response ->
                    lastRefreshTime[LeaderboardTab.FRIENDS to metric] = System.currentTimeMillis()
                    if (_uiState.value.selectedMetric == metric) {
                        _uiState.value = _uiState.value.copy(
                            friendsEntries = response.leaderboard,
                            friendsMyRank = response.myRank,
                            friendsMyDurationSeconds = response.myDurationSeconds,
                            date = response.date.ifEmpty { _uiState.value.date },
                            isLoadingFriends = false,
                        )
                    } else {
                        _uiState.value = _uiState.value.copy(isLoadingFriends = false)
                    }
                },
                onFailure = {
                    if (_uiState.value.selectedMetric == metric) {
                        _uiState.value = _uiState.value.copy(
                            isLoadingFriends = false,
                            errorFriends = FRIENDS_ERROR_MESSAGE,
                        )
                    } else {
                        _uiState.value = _uiState.value.copy(isLoadingFriends = false)
                    }
                }
            )
        }
    }

    companion object {
        const val THROTTLE_MS = 10_000L
        const val GLOBAL_ERROR_MESSAGE = "Could not load global leaderboard. Please check your internet connection."
        const val FRIENDS_ERROR_MESSAGE = "Could not load friends leaderboard. Please check your internet connection."
    }
}
