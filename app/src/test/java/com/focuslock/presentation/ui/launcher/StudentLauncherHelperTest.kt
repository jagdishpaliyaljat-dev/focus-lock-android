package com.focuslock.presentation.ui.launcher

import com.focuslock.domain.model.AppInfo
import com.focuslock.service.security.StudySessionRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/**
 * Pure JVM tests for the minimal text-only Student Launcher logic:
 * dynamic location/time hiding & exact pin restoration, drawer search-hit reporting,
 * exam countdown, clock formatting, and aspirant study/Pomodoro formatters.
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
    fun studyAndPomodoroFormattersProduceCleanText() {
        assertEquals("0m", StudentLauncherHelper.formatStudyTotal(0))
        assertEquals("45m", StudentLauncherHelper.formatStudyTotal(45))
        assertEquals("2h", StudentLauncherHelper.formatStudyTotal(120))
        assertEquals("3h 20m", StudentLauncherHelper.formatStudyTotal(200))

        assertEquals("50:00", StudentLauncherHelper.formatPomodoroCountdown(3000))
        assertEquals("09:05", StudentLauncherHelper.formatPomodoroCountdown(545))
        assertEquals("00:00", StudentLauncherHelper.formatPomodoroCountdown(-10))
    }

    @Test
    fun sumTodayStudyMinutesCountsOnlyTodaysSessions() {
        val zone = ZoneId.of("Asia/Kolkata")
        val today = LocalDate.of(2027, 1, 2)
        val todayMs = today.atTime(9, 30).atZone(zone).toInstant().toEpochMilli()
        val yesterdayMs = today.minusDays(1).atTime(22, 0).atZone(zone).toInstant().toEpochMilli()

        val records = listOf(
            StudySessionRecord("Physics", 50, todayMs),
            StudySessionRecord("Maths", 45, todayMs + 3_600_000L),
            StudySessionRecord("Revision", 60, yesterdayMs)
        )
        assertEquals(95, StudentLauncherHelper.sumTodayStudyMinutes(records, today = today, zoneId = zone))
    }

    @Test
    fun summarizeTodayBySubjectGroupsAndSortsDescending() {
        val zone = ZoneId.of("Asia/Kolkata")
        val today = LocalDate.of(2027, 1, 2)
        val todayMs = today.atTime(9, 30).atZone(zone).toInstant().toEpochMilli()
        val yesterdayMs = today.minusDays(1).atTime(22, 0).atZone(zone).toInstant().toEpochMilli()

        val records = listOf(
            StudySessionRecord("Physics", 40, todayMs),
            StudySessionRecord("Maths", 90, todayMs + 1_000L),
            StudySessionRecord("Physics", 35, todayMs + 2_000L),
            StudySessionRecord("Chemistry", 60, yesterdayMs)
        )
        val summary = StudentLauncherHelper.summarizeTodayBySubject(records, today = today, zoneId = zone)
        assertEquals(listOf("Maths" to 90, "Physics" to 75), summary)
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
    fun homeHidesBlockedPinnedAppsAndRestoresExactOrderOnUnlock() {
        val pins = listOf(
            "com.google.android.keep",
            "com.instagram.android",
            "com.google.android.calculator"
        )
        val blockedAtLibrary = setOf("com.instagram.android")

        // Inside Library: Instagram disappears completely while Keep Notes & Calculator stay.
        val insideHome = StudentLauncherHelper.buildHomeItems(
            apps = sampleApps,
            pinnedPackages = pins,
            allowlistActive = false,
            isBlockedCheck = { it in blockedAtLibrary },
            isEssentialCheck = { it == "com.google.android.dialer" },
            hideBlocked = true
        )
        assertEquals(
            listOf("com.google.android.keep", "com.google.android.calculator"),
            insideHome.map { it.packageName }
        )

        // Left Library / schedule ended: Instagram returns in its exact original index (slot 1)!
        val outsideHome = StudentLauncherHelper.buildHomeItems(
            apps = sampleApps,
            pinnedPackages = pins,
            allowlistActive = false,
            isBlockedCheck = { false },
            isEssentialCheck = { it == "com.google.android.dialer" },
            hideBlocked = true
        )
        assertEquals(pins, outsideHome.map { it.packageName })
    }

    @Test
    fun drawerHidesBlockedDistractingAppsAndReportsHiddenSearchMatch() {
        val blocked = setOf("com.instagram.android", "com.zhiliaoapp.musically", "com.google.android.dialer")
        val essentials = setOf("com.google.android.dialer")

        val allResult = StudentLauncherHelper.buildDrawerItems(
            apps = sampleApps,
            pinnedPackages = setOf("com.google.android.keep"),
            query = "",
            isBlockedCheck = { it in blocked },
            isEssentialCheck = { it in essentials },
            hideBlocked = true
        )
        assertEquals(2, allResult.totalHiddenCount)
        assertFalse(allResult.queryMatchedHidden)
        assertTrue(allResult.items.none { it.packageName == "com.instagram.android" })
        assertTrue(allResult.items.none { it.packageName == "com.zhiliaoapp.musically" })
        // Essential Phone must stay visible and unblocked.
        val phone = allResult.items.first { it.packageName == "com.google.android.dialer" }
        assertTrue(!phone.isBlocked && phone.isEssential)

        // Searching for a hidden blocked app returns empty list + queryMatchedHidden = true.
        val searchResult = StudentLauncherHelper.buildDrawerItems(
            apps = sampleApps,
            pinnedPackages = emptySet(),
            query = "insta",
            isBlockedCheck = { it in blocked },
            isEssentialCheck = { it in essentials },
            hideBlocked = true
        )
        assertTrue(searchResult.items.isEmpty())
        assertTrue(searchResult.queryMatchedHidden)
    }

    @Test
    fun drawerShowsBlockedAppsMutedWhenHideDisabled() {
        val blocked = setOf("com.instagram.android")
        val result = StudentLauncherHelper.buildDrawerItems(
            apps = sampleApps,
            pinnedPackages = emptySet(),
            query = "insta",
            isBlockedCheck = { it in blocked },
            isEssentialCheck = { false },
            hideBlocked = false
        )

        assertEquals(0, result.totalHiddenCount)
        assertFalse(result.queryMatchedHidden)
        assertEquals(1, result.items.size)
        assertTrue(result.items.first().isBlocked)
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

    @Test
    fun launcherStyleNormalizesAndReturnsCorrectGridCapacity() {
        assertEquals(StudentLauncherHelper.STYLE_IOS, StudentLauncherHelper.normalizeLauncherStyle(""))
        assertEquals(StudentLauncherHelper.STYLE_IOS, StudentLauncherHelper.normalizeLauncherStyle("UNKNOWN"))
        assertEquals(StudentLauncherHelper.STYLE_IOS, StudentLauncherHelper.normalizeLauncherStyle("IOS"))
        assertEquals(StudentLauncherHelper.STYLE_TEXT_MINIMAL, StudentLauncherHelper.normalizeLauncherStyle("TEXT_MINIMAL"))

        assertEquals(8, StudentLauncherHelper.maxHomeAppsForStyle("IOS"))
        assertEquals(6, StudentLauncherHelper.maxHomeAppsForStyle("TEXT_MINIMAL"))
    }
}
