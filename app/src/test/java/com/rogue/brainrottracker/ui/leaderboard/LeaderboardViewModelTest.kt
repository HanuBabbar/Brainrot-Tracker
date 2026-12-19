package com.rogue.brainrottracker.ui.leaderboard

import com.rogue.brainrottracker.data.model.LeaderboardEntry
import com.rogue.brainrottracker.data.model.LeaderboardResponse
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
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkAll()
    }

    @Test
    fun `initialization loads global leaderboard`() = runTest {
        val mockResponse = LeaderboardResponse(
            date = "2024-01-01",
            leaderboard = listOf(LeaderboardEntry(1, "test_user_id", "Test User", 50, true)),
            myRank = 1
        )
        coEvery { LeaderboardApiService.getGlobalLeaderboard(any()) } returns Result.success(mockResponse)
        coEvery { LeaderboardApiService.getFriendsLeaderboard(any()) } returns Result.success(
            LeaderboardResponse("2024-01-01", emptyList(), null)
        )
        
        viewModel = LeaderboardViewModel(userSettings)
        
        // Advance dispatcher to execute the init block's coroutine
        testDispatcher.scheduler.advanceUntilIdle()
        
        val state = viewModel.uiState.value
        assertEquals(false, state.isLoadingGlobal)
        assertEquals(false, state.isLoadingFriends)
        assertEquals(1, state.globalEntries.size)
        assertEquals("Test User", state.globalEntries[0].name)
        assertEquals(1, state.globalMyRank)
        assertEquals("2024-01-01", state.date)
        assertEquals(null, state.errorGlobal)
        assertEquals(null, state.errorFriends)
    }

    @Test
    fun `refresh loads friends leaderboard and tab selection is throttled`() = runTest {
        coEvery { LeaderboardApiService.getGlobalLeaderboard(any()) } returns Result.success(
            LeaderboardResponse("2024-01-01", emptyList(), null)
        )
        coEvery { LeaderboardApiService.getFriendsLeaderboard("test_user_id") } returns Result.success(
            LeaderboardResponse("2024-01-01", emptyList(), null)
        )
        
        viewModel = LeaderboardViewModel(userSettings)
        testDispatcher.scheduler.advanceUntilIdle()

        // Selecting tab immediately after init stays within the 10s throttle window
        viewModel.onTabSelected(LeaderboardTab.FRIENDS)
        testDispatcher.scheduler.advanceUntilIdle()
        coVerify(exactly = 1) { LeaderboardApiService.getFriendsLeaderboard("test_user_id") }

        // Now mock updated friends API and force refresh
        val mockFriendsResponse = LeaderboardResponse(
            date = "2024-01-01",
            leaderboard = listOf(LeaderboardEntry(1, "friend_id", "Friend", 100, false)),
            myRank = 2
        )
        coEvery { LeaderboardApiService.getFriendsLeaderboard("test_user_id") } returns Result.success(mockFriendsResponse)

        viewModel.refresh()
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(false, state.isLoadingFriends)
        assertEquals(1, state.friendsEntries.size)
        assertEquals("Friend", state.friendsEntries[0].name)
        assertEquals(2, state.friendsMyRank)
        assertEquals(null, state.errorFriends)
        coVerify(exactly = 2) { LeaderboardApiService.getFriendsLeaderboard("test_user_id") }
    }

    @Test
    fun `error during load updates error state`() = runTest {
        coEvery { LeaderboardApiService.getGlobalLeaderboard(any()) } returns Result.failure(Exception("Network error"))
        coEvery { LeaderboardApiService.getFriendsLeaderboard(any()) } returns Result.failure(Exception("Network error"))
        
        viewModel = LeaderboardViewModel(userSettings)
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(false, state.isLoadingGlobal)
        assertEquals(false, state.isLoadingFriends)
        assertEquals(
            "Could not load global leaderboard. Please check your internet connection.",
            state.errorGlobal
        )
        assertEquals(
            "Could not load friends leaderboard. Please check your internet connection.",
            state.errorFriends
        )
    }
}
