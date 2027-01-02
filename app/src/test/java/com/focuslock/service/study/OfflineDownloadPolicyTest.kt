package com.focuslock.service.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineDownloadPolicyTest {

    @Test
    fun blocksAllInternetWhenEnabledAndNoAllowanceWindowOpen() {
        val now = 1_700_000_000_000L
        val state = OfflineDownloadState(zeroInternetEnabled = true, dailyAllowanceMinutes = 30)
        assertTrue(OfflineDownloadPolicy.shouldBlockAllInternet(state, mockTestForceOffline = false, nowEpochMs = now))
        assertFalse(OfflineDownloadPolicy.shouldBlockAllInternet(state.copy(zeroInternetEnabled = false), nowEpochMs = now))
    }

    @Test
    fun startAndStopAllowanceWindowBanksUnusedSeconds() {
        val t0 = 1_700_000_000_000L
        val day = "2027-01-02"
        val initial = OfflineDownloadState(
            zeroInternetEnabled = true,
            dailyAllowanceMinutes = 30,
            usedAllowanceDayKey = day
        )

        val opened = OfflineDownloadPolicy.startAllowanceWindow(initial, requestedMinutes = 10, todayKey = day, nowEpochMs = t0)
        assertNotNull(opened)
        assertTrue(OfflineDownloadPolicy.isAllowanceWindowActive(opened!!, t0 + 1_000L))
        assertFalse(OfflineDownloadPolicy.shouldBlockAllInternet(opened, mockTestForceOffline = false, nowEpochMs = t0 + 1_000L))

        // Close after 3 minutes -> 7 minutes of the 10m window should stay banked (27m left today).
        val closed = OfflineDownloadPolicy.stopAllowanceWindow(opened, todayKey = day, nowEpochMs = t0 + 180_000L)
        assertFalse(OfflineDownloadPolicy.isAllowanceWindowActive(closed, t0 + 180_000L))
        assertEquals(180, closed.usedAllowanceSecondsToday)
        assertEquals(27 * 60, OfflineDownloadPolicy.remainingDailyAllowanceSeconds(closed, day, t0 + 180_000L))
        assertTrue(OfflineDownloadPolicy.shouldBlockAllInternet(closed, mockTestForceOffline = false, nowEpochMs = t0 + 180_000L))
    }

    @Test
    fun mockTestForceOfflineStrictlyOverridesOpenDownloadWindow() {
        val t0 = 1_700_000_000_000L
        val day = "2027-01-02"
        val opened = OfflineDownloadPolicy.startAllowanceWindow(
            OfflineDownloadState(zeroInternetEnabled = true, dailyAllowanceMinutes = 30, usedAllowanceDayKey = day),
            requestedMinutes = 15,
            todayKey = day,
            nowEpochMs = t0
        )!!
        assertFalse(OfflineDownloadPolicy.shouldBlockAllInternet(opened, mockTestForceOffline = false, nowEpochMs = t0 + 5_000L))
        assertTrue(OfflineDownloadPolicy.shouldBlockAllInternet(opened, mockTestForceOffline = true, nowEpochMs = t0 + 5_000L))
    }

    @Test
    fun exhaustedDailyAllowanceReturnsNull() {
        val t0 = 1_700_000_000_000L
        val day = "2027-01-02"
        val spent = OfflineDownloadState(
            zeroInternetEnabled = true,
            dailyAllowanceMinutes = 15,
            usedAllowanceSecondsToday = 15 * 60,
            usedAllowanceDayKey = day
        )
        assertNull(OfflineDownloadPolicy.startAllowanceWindow(spent, requestedMinutes = 10, todayKey = day, nowEpochMs = t0))
    }

    @Test
    fun newCalendarDayResetsUsedAllowance() {
        val t0 = 1_700_000_000_000L
        val yesterday = OfflineDownloadState(
            zeroInternetEnabled = true,
            dailyAllowanceMinutes = 30,
            usedAllowanceSecondsToday = 30 * 60,
            usedAllowanceDayKey = "2027-01-01"
        )
        assertEquals(30 * 60, OfflineDownloadPolicy.remainingDailyAllowanceSeconds(yesterday, todayKey = "2027-01-02", nowEpochMs = t0))
    }

    @Test
    fun startAllowanceClampsGrantToRemainingDailyBudget() {
        val t0 = 1_700_000_000_000L
        val day = "2027-01-02"
        val almostSpent = OfflineDownloadState(
            zeroInternetEnabled = true,
            dailyAllowanceMinutes = 15,
            usedAllowanceSecondsToday = 12 * 60, // 3m left
            usedAllowanceDayKey = day
        )
        val granted = OfflineDownloadPolicy.startAllowanceWindow(almostSpent, requestedMinutes = 20, todayKey = day, nowEpochMs = t0)!!
        assertEquals(180, OfflineDownloadPolicy.allowanceWindowRemainingSeconds(granted, t0))
    }
}
