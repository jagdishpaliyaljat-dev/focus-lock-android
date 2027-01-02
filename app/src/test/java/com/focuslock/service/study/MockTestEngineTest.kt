package com.focuslock.service.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MockTestEngineTest {

    @Test
    fun startAndTickTracksRemainingProgressAndExitAttempts() {
        val start = 1_700_000_000_000L
        val active = MockTestEngine.startMock(
            examLabel = "JEE Main",
            durationMinutes = 180,
            forceOffline = true,
            strictDnd = true,
            allowCalculator = false,
            nowEpochMs = start
        )
        assertTrue(MockTestEngine.isRunning(active, start))
        assertEquals(180 * 60, MockTestEngine.remainingSeconds(active, start))
        assertEquals(0f, MockTestEngine.progressFraction(active, start), 0.001f)

        val halfway = start + 90 * 60_000L
        assertEquals(90, MockTestEngine.elapsedMinutes(active, halfway))
        assertEquals(0.5f, MockTestEngine.progressFraction(active, halfway), 0.001f)
        assertEquals("01:30:00", MockTestEngine.formatCountdownHms(MockTestEngine.remainingSeconds(active, halfway)))
        assertEquals("1H 30M", MockTestEngine.formatCompactRemaining(MockTestEngine.remainingSeconds(active, halfway)))

        val attempted = MockTestEngine.recordExitAttempt(active)
        assertEquals(1, attempted.exitAttempts)
        assertEquals(Pair(attempted, null), MockTestEngine.completeIfDue(attempted, halfway))
    }

    @Test
    fun completeIfDueLogsFullDurationWhenPaperExpires() {
        val start = 1_700_000_000_000L
        val active = MockTestEngine.startMock("NEET UG", durationMinutes = 200, nowEpochMs = start)
        val after = start + 200 * 60_000L + 5_000L

        val (done, loggedMinutes) = MockTestEngine.completeIfDue(active, after)
        assertFalse(done.active)
        assertEquals(200, loggedMinutes)
        assertNull(MockTestEngine.completeIfDue(done, after).second)
    }

    @Test
    fun backwardClockShiftStopsRunningMockSafely() {
        val start = 1_700_000_000_000L
        val active = MockTestEngine.startMock("UPSC Prelims", durationMinutes = 120, nowEpochMs = start)
        // Simulate clock pushed back by 2 days -> must not lock the student out forever.
        val shiftedBack = start - 2 * 24 * 60 * 60_000L
        assertFalse(MockTestEngine.isRunning(active, shiftedBack))
    }

    @Test
    fun durationClampsWithinAllowedBounds() {
        val tooShort = MockTestEngine.startMock("Short", durationMinutes = 2)
        val tooLong = MockTestEngine.startMock("Marathon", durationMinutes = 999)
        assertEquals(MockTestEngine.MIN_DURATION_MIN, tooShort.durationMinutes)
        assertEquals(MockTestEngine.MAX_DURATION_MIN, tooLong.durationMinutes)
    }

    @Test
    fun zenModeEnforces2HoursNoBypassOfflineDndAndNoCalculator() {
        val now = 1_700_000_000_000L
        val zen = MockTestEngine.startZenMode2h(nowEpochMs = now)
        assertTrue(zen.active)
        assertTrue(zen.noBypass)
        assertTrue(zen.forceOffline)
        assertTrue(zen.strictDnd)
        assertFalse(zen.allowCalculator)
        assertEquals(120, zen.durationMinutes)
        assertEquals("Zen Mode", zen.examLabel)
        assertTrue(MockTestEngine.isRunning(zen, now))

        val (done, logged) = MockTestEngine.completeIfDue(zen, now + 120 * 60_000L + 1_000L)
        assertFalse(done.active)
        assertTrue(done.noBypass)
        assertEquals(120, logged)
    }
}
