package com.rogue.brainrottracker.data.repository

import com.rogue.brainrottracker.data.local.SessionDao
import com.rogue.brainrottracker.data.local.SessionEntity
import com.rogue.brainrottracker.data.local.UsageDao
import com.rogue.brainrottracker.data.preferences.TrackingMode
import com.rogue.brainrottracker.data.preferences.UserSettings
import com.rogue.brainrottracker.util.DateUtils
import com.rogue.brainrottracker.util.NotificationHelper
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.spyk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class UsageRepositoryTest {

    private lateinit var usageDao: UsageDao
    private lateinit var sessionDao: SessionDao
    private lateinit var userSettings: UserSettings
    private lateinit var notificationHelper: NotificationHelper
    private lateinit var repository: UsageRepository

    @Before
    fun setup() {
        usageDao = mockk(relaxed = true)
        sessionDao = mockk(relaxed = true)
        userSettings = mockk(relaxed = true)
        notificationHelper = mockk(relaxed = true)

        every { userSettings.dailyLimit } returns flowOf(100)
        every { userSettings.lastNotifiedDate } returns flowOf("2000-01-01")
        every { userSettings.vibrationEnabled } returns flowOf(false)
        every { userSettings.strictModeEnabled } returns flowOf(false)
        every { userSettings.userId } returns flowOf(null)

        repository = spyk(UsageRepository(usageDao, userSettings, notificationHelper, sessionDao))
        coEvery { repository.updateWidgets() } returns Unit
    }

    @Test
    fun `incrementUsage delegates to atomic incrementSwipeCount`() = runTest {
        val platform = "Instagram"
        val date = DateUtils.todayIsoDate()
        coEvery { usageDao.getTotalCountForDateSync(date) } returns 1

        val result = repository.incrementUsage(platform)

        coVerify(exactly = 1) { usageDao.incrementSwipeCount(date, platform) }
        assertFalse(result.shouldBlock)
        assertTrue(result.totalCountToday == 1)
    }

    @Test
    fun `checkLimitAndNotify triggers notification when limit reached`() = runTest {
        val platform = "Instagram"
        val date = DateUtils.todayIsoDate()

        every { userSettings.dailyLimit } returns flowOf(10)
        coEvery { usageDao.getTotalCountForDateSync(date) } returns 10

        repository.incrementUsage(platform)

        coVerify { notificationHelper.sendLimitReachedNotification(10, false) }
        coVerify { userSettings.setLastNotifiedDate(date) }
    }

    @Test
    fun `saveUsageStatsSnapshot replaces durations and usage stats sessions idempotently`() = runTest {
        val date = DateUtils.todayIsoDate()
        val (dayStart, dayEnd) = DateUtils.localDayBoundsMs(date)
        val durations = mapOf("Instagram" to 120_000L, "YouTube" to 60_000L)
        val sessions = listOf(
            SessionEntity(
                platform = "Instagram",
                startTime = dayStart + 1_000L,
                endTime = dayStart + 121_000L,
                swipeCount = 0,
                source = "USAGE_STATS",
                durationMs = 0L,
            )
        )

        repository.saveUsageStatsSnapshot(date, durations, sessions)

        coVerify(exactly = 1) { usageDao.upsertDuration(date, "Instagram", 120_000L, "USAGE_STATS") }
        coVerify(exactly = 1) { usageDao.upsertDuration(date, "YouTube", 60_000L, "USAGE_STATS") }
        coVerify(exactly = 1) {
            sessionDao.replaceUsageStatsSessionsForRange(
                dayStart,
                dayEnd,
                match { it.size == 1 && it[0].durationMs == 120_000L && it[0].source == "USAGE_STATS" }
            )
        }
    }

    @Test
    fun `trackSwipeForSession starts new session on backward clock jump`() = runTest {
        val futureTime = System.currentTimeMillis() + 60_000L
        coEvery { sessionDao.getActiveAccessibilitySession() } returns SessionEntity(
            id = 7,
            platform = "Instagram",
            startTime = futureTime - 5_000L,
            endTime = futureTime,
            swipeCount = 3,
            source = "ACCESSIBILITY",
            durationMs = 5_000L,
        )

        val startedNew = repository.trackSwipeForSession("Instagram")

        assertTrue(startedNew)
        coVerify(exactly = 1) {
            sessionDao.insertSession(match { it.platform == "Instagram" && it.swipeCount == 1 && it.source == "ACCESSIBILITY" })
        }
    }

    @Test
    fun `resolveEffectiveMode never returns USAGE_STATS when accessibility is enabled`() {
        assertEquals(
            TrackingMode.HYBRID,
            UserSettings.resolveEffectiveMode(
                preferred = TrackingMode.USAGE_STATS,
                usageAccessGranted = true,
                accessibilityEnabled = true,
                hasLegacyState = false,
            )
        )
        assertEquals(
            TrackingMode.ACCESSIBILITY_ONLY,
            UserSettings.resolveEffectiveMode(
                preferred = TrackingMode.USAGE_STATS,
                usageAccessGranted = false,
                accessibilityEnabled = true,
                hasLegacyState = false,
            )
        )
        assertEquals(
            TrackingMode.HYBRID,
            UserSettings.resolveEffectiveMode(
                preferred = TrackingMode.ACCESSIBILITY_ONLY,
                usageAccessGranted = true,
                accessibilityEnabled = true,
                hasLegacyState = false,
            )
        )
        assertEquals(
            TrackingMode.USAGE_STATS,
            UserSettings.resolveEffectiveMode(
                preferred = TrackingMode.USAGE_STATS,
                usageAccessGranted = true,
                accessibilityEnabled = false,
                hasLegacyState = false,
            )
        )
    }
}
