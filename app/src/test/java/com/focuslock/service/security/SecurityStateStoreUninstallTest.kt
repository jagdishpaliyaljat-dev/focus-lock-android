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
}
