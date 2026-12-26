package com.focuslock.service.security

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.util.Calendar

class SecurityStateStoreUninstallTest {

    @Test
    fun canUseMonthlyUnlock_whenNeverUsed_returnsTrue() {
        assertThat(SecurityStateStore.canUseMonthlyUninstallUnlock("", "2026-12")).isTrue()
    }

    @Test
    fun canUseMonthlyUnlock_whenUsedSameMonth_returnsFalse() {
        assertThat(SecurityStateStore.canUseMonthlyUninstallUnlock("2026-12", "2026-12")).isFalse()
    }

    @Test
    fun canUseMonthlyUnlock_whenUsedPreviousMonth_returnsTrue() {
        assertThat(SecurityStateStore.canUseMonthlyUninstallUnlock("2026-11", "2026-12")).isTrue()
    }

    @Test
    fun isUninstallUnlockWindowActive_respectsWindowAndClockTampering() {
        val now = 1_700_000_000_000L
        val validUntil = now + SecurityStateStore.UNINSTALL_UNLOCK_WINDOW_MS
        val expiredUntil = now - 1_000L
        val tamperedUntil = now + SecurityStateStore.UNINSTALL_UNLOCK_WINDOW_MS + 10 * 60_000L

        assertThat(SecurityStateStore.isUninstallUnlockWindowActive(validUntil, now)).isTrue()
        assertThat(SecurityStateStore.isUninstallUnlockWindowActive(expiredUntil, now)).isFalse()
        assertThat(SecurityStateStore.isUninstallUnlockWindowActive(tamperedUntil, now)).isFalse()
    }

    @Test
    fun nextMonthFirstDayLabel_rollsOverYearCleanly() {
        val dec2026 = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 21, 11, 30, 0)
        }.timeInMillis

        assertThat(SecurityStateStore.currentMonthKey(dec2026)).isEqualTo("2026-12")
        assertThat(SecurityStateStore.nextMonthFirstDayLabel(dec2026)).isEqualTo("1 Jan 2027")
    }

    @Test
    fun isInAllowedUninstallWindow_matchesOnlyFixedDayAndTime() {
        // Sunday, Dec 27 2026 at 20:15
        val sun2015 = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 27, 20, 15, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        // Sunday, Dec 27 2026 at 21:00 (outside window)
        val sun2100 = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 27, 21, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        // Monday, Dec 28 2026 at 20:15 (wrong day)
        val mon2015 = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 28, 20, 15, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        assertThat(SecurityStateStore.isInAllowedUninstallWindow(Calendar.SUNDAY, 20 * 60, 20 * 60 + 30, sun2015)).isTrue()
        assertThat(SecurityStateStore.isInAllowedUninstallWindow(Calendar.SUNDAY, 20 * 60, 20 * 60 + 30, sun2100)).isFalse()
        assertThat(SecurityStateStore.isInAllowedUninstallWindow(Calendar.SUNDAY, 20 * 60, 20 * 60 + 30, mon2015)).isFalse()
        assertThat(SecurityStateStore.isInAllowedUninstallWindow(Calendar.MONDAY, 20 * 60, 20 * 60 + 30, mon2015)).isTrue()
    }

    @Test
    fun isInAllowedUninstallWindow_supportsOvernightWindow() {
        // Sunday 23:45 and Monday 00:15 should match Sunday 23:30–00:30
        val sun2345 = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 27, 23, 45, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val mon0015 = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 28, 0, 15, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val mon0045 = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 28, 0, 45, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        assertThat(SecurityStateStore.isInAllowedUninstallWindow(Calendar.SUNDAY, 23 * 60 + 30, 30, sun2345)).isTrue()
        assertThat(SecurityStateStore.isInAllowedUninstallWindow(Calendar.SUNDAY, 23 * 60 + 30, 30, mon0015)).isTrue()
        assertThat(SecurityStateStore.isInAllowedUninstallWindow(Calendar.SUNDAY, 23 * 60 + 30, 30, mon0045)).isFalse()
    }

    @Test
    fun nextAllowedWindowLabel_pointsToNextUpcomingFixedDay() {
        // Saturday, Dec 26 2026 at 12:00 -> next Sunday is Dec 27 at 20:00
        val satNoon = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 26, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        assertThat(SecurityStateStore.nextAllowedWindowLabel(Calendar.SUNDAY, 20 * 60, satNoon))
            .isEqualTo("Sun, 27 Dec · 20:00")
        assertThat(SecurityStateStore.formatUninstallSchedule(Calendar.MONDAY, 20 * 60, 20 * 60 + 30))
            .isEqualTo("Monday · 20:00–20:30")
    }
}
