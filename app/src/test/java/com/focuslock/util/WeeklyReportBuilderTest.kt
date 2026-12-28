package com.focuslock.util

import com.focuslock.service.security.StudySessionRecord
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeeklyReportBuilderTest {

    @Test
    fun summarizesRecentSessionsBySubjectAndIgnoresOldOnes() {
        val now = 20L * 24 * 60 * 60 * 1000
        val report = WeeklyReportBuilder.buildReport(
            streakDays = 5,
            blockedThisWeek = 42,
            studySessions = listOf(
                StudySessionRecord("Physics", 60, now - 60_000L),
                StudySessionRecord("Physics", 30, now - 120_000L),
                StudySessionRecord("Maths", 45, now - 24 * 60 * 60 * 1000L),
                StudySessionRecord("History", 120, now - 10L * 24 * 60 * 60 * 1000L)
            ),
            nowEpochMs = now
        )
        assertTrue(report.contains("2h 15m (3 sessions)"))
        assertTrue(report.contains("Current streak: 5 days"))
        assertTrue(report.contains("Distractions blocked (7d): 42"))
        assertTrue(report.contains("Physics: 1h 30m"))
        assertTrue(report.contains("Maths: 0h 45m"))
        assertFalse(report.contains("History"))
    }
}
