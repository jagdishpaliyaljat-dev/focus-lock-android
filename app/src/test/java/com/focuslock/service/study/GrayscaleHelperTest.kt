package com.focuslock.service.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GrayscaleHelperTest {

    @Test
    fun activatesTwoHourLockAndRefusesChangeWhileLocked() {
        val t0 = 1_700_000_000_000L
        assertFalse(GrayscaleHelper.isLocked(0L, t0))

        val until = GrayscaleHelper.nextLockUntil(0L, t0)
        assertEquals(t0 + GrayscaleHelper.GRAYSCALE_LOCK_DURATION_MS, until)
        assertTrue(GrayscaleHelper.isLocked(until, t0))
        assertTrue(GrayscaleHelper.isLocked(until, t0 + 3_600_000L))

        // Re-tapping mid-lock must NOT shorten, cancel, or extend the locked window.
        val retryAt = t0 + 15 * 60_000L
        assertEquals(until, GrayscaleHelper.nextLockUntil(until, retryAt))

        // Once 2h completes, lock expires and a new double-tap can start a fresh 2h lock.
        assertFalse(GrayscaleHelper.isLocked(until, until))
        val next = GrayscaleHelper.nextLockUntil(until, until)
        assertEquals(until + GrayscaleHelper.GRAYSCALE_LOCK_DURATION_MS, next)
    }

    @Test
    fun remainingSecondsAndFormattingAreAccurate() {
        val t0 = 1_700_000_000_000L
        val until = t0 + GrayscaleHelper.GRAYSCALE_LOCK_DURATION_MS

        assertEquals(7200L, GrayscaleHelper.remainingSeconds(until, t0))
        assertEquals("2h", GrayscaleHelper.formatRemaining(7200L))
        assertEquals("1h 45m", GrayscaleHelper.formatRemaining(6300L))
        assertEquals("12m", GrayscaleHelper.formatRemaining(720L))
        assertEquals("45s", GrayscaleHelper.formatRemaining(45L))
        assertEquals(0L, GrayscaleHelper.remainingSeconds(until, until + 5_000L))
    }

    @Test
    fun detectsColorCorrectionSettingsWithoutOverBlockingAccessibilityList() {
        assertTrue(
            GrayscaleHelper.isColorCorrectionSettingsScreen(
                className = "com.android.settings.accessibility.ToggleDaltonizerPreferenceFragment",
                visibleTexts = listOf("Color correction")
            )
        )
        assertTrue(
            GrayscaleHelper.isColorCorrectionSettingsScreen(
                className = "com.android.settings.SubSettings",
                visibleTexts = listOf("Color correction", "Use color correction", "Correction mode", "Grayscale")
            )
        )
        // Main Accessibility overview mentioning "Color correction — Off" should NOT be blocked.
        assertFalse(
            GrayscaleHelper.isColorCorrectionSettingsScreen(
                className = "com.android.settings.accessibility.AccessibilitySettings",
                visibleTexts = listOf("Accessibility", "TalkBack", "Color correction", "Off", "Font size")
            )
        )
        // Unrelated display page should NOT be blocked.
        assertFalse(
            GrayscaleHelper.isColorCorrectionSettingsScreen(
                className = "com.android.settings.DisplaySettings",
                visibleTexts = listOf("Display", "Brightness", "Dark theme")
            )
        )
    }
}
