package com.rogue.brainrottracker.ui.leaderboard

import com.rogue.brainrottracker.data.model.LeaderboardEntry
import com.rogue.brainrottracker.data.model.LeaderboardResponse
import com.rogue.brainrottracker.data.preferences.TrackingMode
import com.rogue.brainrottracker.data.preferences.UserSettings
import com.rogue.brainrottracker.data.remote.LeaderboardApiService
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LeaderboardViewModelTest {

    private lateinit var userSettings: UserSettings
    private lateinit var viewModel: LeaderboardViewModel
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        userSettings = mockk(relaxed = true)
        mockkObject(LeaderboardApiService)

        every { userSettings.userId } returns flowOf("test_user_id")
        every { userSettings.trackingMode } returns flowOf(TrackingMode.USAGE_STATS)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkAll()
    }

    @Test
    fun `initialization loads global leaderboard with default time metric`() = runTest {
        val mockResponse = LeaderboardResponse(
            date = "2024-01-01",
            leaderboard = listOf(
                LeaderboardEntry(
                    rank = 1,
                    userId = "test_user_id",
                    name = "Test User",
                    totalCount = 50,
                    isMe = true,
                    totalDurationSeconds = 1800,
                    trackingSource = "HYBRID",
                )
            ),
            myRank = 1,
            metric = "time",
            myDurationSeconds = 1800,
        )
        coEvery { LeaderboardApiService.getGlobalLeaderboard(any(), "time") } returns Result.success(mockResponse)
        coEvery { LeaderboardApiService.getFriendsLeaderboard(any(), "time") } returns Result.success(
            LeaderboardResponse(date = "2024-01-01", leaderboard = emptyList(), myRank = null, metric = "time")
        )

        viewModel = LeaderboardViewModel(userSettings)
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(LeaderboardMetric.TIME, state.selectedMetric)
        assertEquals(false, state.isLoadingGlobal)
        assertEquals(false, state.isLoadingFriends)
        assertEquals(1, state.globalEntries.size)
        assertEquals("Test User", state.globalEntries[0].name)
        assertEquals(1, state.globalMyRank)
        assertEquals(1800, state.globalMyDurationSeconds)
        assertEquals("2024-01-01", state.date)
        assertEquals(true, state.isUsageStatsOnly)
        assertEquals(null, state.errorGlobal)
        assertEquals(null, state.errorFriends)
    }

    @Test
    fun `refresh loads friends leaderboard and tab selection is throttled`() = runTest {
        coEvery { LeaderboardApiService.getGlobalLeaderboard(any(), "time") } returns Result.success(
            LeaderboardResponse(date = "2024-01-01", leaderboard = emptyList(), myRank = null, metric = "time")
        )
        coEvery { LeaderboardApiService.getFriendsLeaderboard("test_user_id", "time") } returns Result.success(
            LeaderboardResponse(date = "2024-01-01", leaderboard = emptyList(), myRank = null, metric = "time")
        )

        viewModel = LeaderboardViewModel(userSettings)
        testDispatcher.scheduler.advanceUntilIdle()

        // Selecting tab immediately after successful init stays within the 10s throttle window
        viewModel.onTabSelected(LeaderboardTab.FRIENDS)
        testDispatcher.scheduler.advanceUntilIdle()
        coVerify(exactly = 1) { LeaderboardApiService.getFriendsLeaderboard("test_user_id", "time") }

        val mockFriendsResponse = LeaderboardResponse(
            date = "2024-01-01",
            leaderboard = listOf(
                LeaderboardEntry(1, "friend_id", "Friend", 100, false, totalDurationSeconds = 2400)
            ),
            myRank = 2,
            metric = "time",
            myDurationSeconds = 1200,
        )
        coEvery { LeaderboardApiService.getFriendsLeaderboard("test_user_id", "time") } returns Result.success(mockFriendsResponse)

        viewModel.refresh()
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(false, state.isLoadingFriends)
        assertEquals(1, state.friendsEntries.size)
        assertEquals("Friend", state.friendsEntries[0].name)
        assertEquals(2, state.friendsMyRank)
        assertEquals(1200, state.friendsMyDurationSeconds)
        assertEquals(null, state.errorFriends)
        coVerify(exactly = 2) { LeaderboardApiService.getFriendsLeaderboard("test_user_id", "time") }
    }

    @Test
    fun `switching metric fetches swipes leaderboard independently of time throttle`() = runTest {
        coEvery { LeaderboardApiService.getGlobalLeaderboard(any(), "time") } returns Result.success(
            LeaderboardResponse(date = "2024-01-01", leaderboard = emptyList(), myRank = null, metric = "time")
        )
        coEvery { LeaderboardApiService.getFriendsLeaderboard("test_user_id", "time") } returns Result.success(
            LeaderboardResponse(date = "2024-01-01", leaderboard = emptyList(), myRank = null, metric = "time")
        )
        coEvery { LeaderboardApiService.getGlobalLeaderboard("test_user_id", "swipes") } returns Result.success(
            LeaderboardResponse(
                date = "2024-01-01",
                leaderboard = listOf(LeaderboardEntry(1, "u2", "Swiper", 250, false)),
                myRank = null,
                metric = "swipes",
            )
        )
        coEvery { LeaderboardApiService.getFriendsLeaderboard("test_user_id", "swipes") } returns Result.success(
            LeaderboardResponse(date = "2024-01-01", leaderboard = emptyList(), myRank = null, metric = "swipes")
        )

        viewModel = LeaderboardViewModel(userSettings)
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onMetricSelected(LeaderboardMetric.SWIPES)
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(LeaderboardMetric.SWIPES, state.selectedMetric)
        assertEquals(1, state.globalEntries.size)
        assertEquals("Swiper", state.globalEntries[0].name)
        assertEquals(250, state.globalEntries[0].totalCount)
        coVerify(exactly = 1) { LeaderboardApiService.getGlobalLeaderboard("test_user_id", "swipes") }
        coVerify(exactly = 1) { LeaderboardApiService.getFriendsLeaderboard("test_user_id", "swipes") }
    }

    @Test
    fun `error during load updates error state and does not block retry`() = runTest {
        coEvery { LeaderboardApiService.getGlobalLeaderboard(any(), "time") } returns Result.failure(Exception("Network error"))
        coEvery { LeaderboardApiService.getFriendsLeaderboard(any(), "time") } returns Result.failure(Exception("Network error"))

        viewModel = LeaderboardViewModel(userSettings)
        testDispatcher.scheduler.advanceUntilIdle()

        val errorState = viewModel.uiState.value
        assertEquals(false, errorState.isLoadingGlobal)
        assertEquals(false, errorState.isLoadingFriends)
        assertEquals(LeaderboardViewModel.GLOBAL_ERROR_MESSAGE, errorState.errorGlobal)
        assertEquals(LeaderboardViewModel.FRIENDS_ERROR_MESSAGE, errorState.errorFriends)

        // Because failures don't stamp lastRefreshTime, selecting tab retries immediately
        coEvery { LeaderboardApiService.getGlobalLeaderboard(any(), "time") } returns Result.success(
            LeaderboardResponse(date = "2024-01-01", leaderboard = emptyList(), myRank = null, metric = "time")
        )
        viewModel.onTabSelected(LeaderboardTab.GLOBAL)
        testDispatcher.scheduler.advanceUntilIdle()

        val recovered = viewModel.uiState.value
        assertEquals(null, recovered.errorGlobal)
        coVerify(exactly = 2) { LeaderboardApiService.getGlobalLeaderboard("test_user_id", "time") }
    }
}
