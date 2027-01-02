package com.focuslock.presentation.ui.launcher

import com.focuslock.domain.model.AppInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Pure JVM tests for the minimal text-only Student Launcher logic:
 * exam countdown, clock formatting, default study pin selection,
 * drawer filtering/hiding of distracting apps, and Study Room allowlist Home mode.
 */
class StudentLauncherHelperTest {

    private val sampleApps = listOf(
        AppInfo("com.instagram.android", "Instagram", false),
        AppInfo("com.google.android.apps.docs", "Google Docs", false),
        AppInfo("com.google.android.keep", "Keep Notes", false),
        AppInfo("com.google.android.calculator", "Calculator", true),
        AppInfo("com.google.android.dialer", "Phone", true),
        AppInfo("com.zhiliaoapp.musically", "TikTok", false),
        AppInfo("com.google.android.calendar", "Calendar", true),
        AppInfo("com.adobe.reader", "Adobe Acrobat PDF", false)
    )

    @Test
    fun formatClockSupports12And24HourModes() {
        assertEquals("00:05", StudentLauncherHelper.formatClock(0, 5, is24Hour = true))
        assertEquals("14:30", StudentLauncherHelper.formatClock(14, 30, is24Hour = true))
        assertEquals("12:05", StudentLauncherHelper.formatClock(0, 5, is24Hour = false))
        assertEquals("12:30", StudentLauncherHelper.formatClock(12, 30, is24Hour = false))
        assertEquals("2:30", StudentLauncherHelper.formatClock(14, 30, is24Hour = false))
    }

    @Test
    fun examCountdownFormatsFutureTodayTomorrowPastAndInvalidDates() {
        val today = LocalDate.of(2027, 1, 1)
        assertNull(StudentLauncherHelper.computeDaysUntilExam("", today))
        assertNull(StudentLauncherHelper.computeDaysUntilExam("not-a-date", today))
        assertEquals(10L, StudentLauncherHelper.computeDaysUntilExam("2027-01-11", today))

        assertEquals("JEE Main · 10 days left", StudentLauncherHelper.formatExamCountdown("JEE Main", "2027-01-11", today))
        assertEquals("NEET · Tomorrow", StudentLauncherHelper.formatExamCountdown("NEET", "2027-01-02", today))
        assertEquals("Finals · Today", StudentLauncherHelper.formatExamCountdown("Finals", "2027-01-01", today))
        assertEquals("Quiz · Completed", StudentLauncherHelper.formatExamCountdown("Quiz", "2026-12-30", today))
    }

    @Test
    fun defaultPinsChooseCalmStudyAndEssentialApps() {
        val defaults = StudentLauncherHelper.pickDefaultPinnedPackages(sampleApps)
        assertTrue(defaults.isNotEmpty())
        assertTrue(defaults.size <= StudentLauncherHelper.MAX_PINNED_APPS)
        assertTrue("com.instagram.android" !in defaults)
        assertTrue("com.zhiliaoapp.musically" !in defaults)
        assertTrue("com.google.android.keep" in defaults)
        assertTrue("com.google.android.calculator" in defaults)
    }

    @Test
    fun drawerHidesBlockedDistractingAppsWhenEnabled() {
        val blocked = setOf("com.instagram.android", "com.zhiliaoapp.musically", "com.google.android.dialer")
        val essentials = setOf("com.google.android.dialer")

        val (items, hiddenCount) = StudentLauncherHelper.buildDrawerItems(
            apps = sampleApps,
            pinnedPackages = setOf("com.google.android.keep"),
            query = "",
            isBlockedCheck = { it in blocked },
            isEssentialCheck = { it in essentials },
            hideBlocked = true
        )

        assertEquals(2, hiddenCount)
        assertTrue(items.none { it.packageName == "com.instagram.android" })
        assertTrue(items.none { it.packageName == "com.zhiliaoapp.musically" })
        // Essential Phone must stay visible and unblocked.
        val phone = items.first { it.packageName == "com.google.android.dialer" }
        assertTrue(!phone.isBlocked && phone.isEssential)
        // Sorted alphabetically.
        assertEquals(items.map { it.label.lowercase() }.sorted(), items.map { it.label.lowercase() })
    }

    @Test
    fun drawerShowsBlockedAppsMutedWhenHideDisabled() {
        val blocked = setOf("com.instagram.android")
        val (items, hiddenCount) = StudentLauncherHelper.buildDrawerItems(
            apps = sampleApps,
            pinnedPackages = emptySet(),
            query = "insta",
            isBlockedCheck = { it in blocked },
            isEssentialCheck = { false },
            hideBlocked = false
        )

        assertEquals(0, hiddenCount)
        assertEquals(1, items.size)
        assertTrue(items.first().isBlocked)
    }

    @Test
    fun homeModeAutoFiltersToAllowedAppsDuringAllowlistStudyRoom() {
        val allowed = setOf("com.google.android.apps.docs", "com.google.android.keep")
        val essentials = setOf("com.google.android.dialer")

        val homeItems = StudentLauncherHelper.buildHomeItems(
            apps = sampleApps,
            pinnedPackages = listOf("com.instagram.android", "com.google.android.keep"),
            allowlistActive = true,
            isBlockedCheck = { it !in allowed && it !in essentials },
            isEssentialCheck = { it in essentials }
        )

        val pkgs = homeItems.map { it.packageName }
        assertTrue("com.instagram.android" !in pkgs)
        assertTrue("com.google.android.keep" in pkgs)
        assertTrue("com.google.android.apps.docs" in pkgs)
        assertTrue("com.google.android.dialer" in pkgs)
        // Pinned study app appears first.
        assertEquals("com.google.android.keep", homeItems.first().packageName)
    }
}
