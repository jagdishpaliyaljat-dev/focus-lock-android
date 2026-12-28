package com.focuslock.service.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PomodoroEngineTest {

    @Test
    fun transitionsStudyToBreakAndLogsCompletedMinutes() {
        val start = PomodoroEngine.startStudy(
            subject = "Physics",
            studyMinutes = 50,
            breakMinutes = 10,
            autoLoop = true,
            nowEpochMs = 1_000_000L
        )
        assertEquals(PomodoroPhase.STUDY, start.phase)
        val (stillStudy, notDone) = PomodoroEngine.advanceIfDue(start, 1_000_000L + 10 * 60_000L)
        assertEquals(PomodoroPhase.STUDY, stillStudy.phase)
        assertNull(notDone)

        val (breakPhase, loggedMin) = PomodoroEngine.advanceIfDue(start, 1_000_000L + 50 * 60_000L)
        assertEquals(PomodoroPhase.BREAK, breakPhase.phase)
        assertEquals(50, loggedMin)
        assertEquals(1, breakPhase.completedCycles)

        val (nextStudy, noMin) = PomodoroEngine.advanceIfDue(breakPhase, breakPhase.phaseEndsAtEpochMs)
        assertEquals(PomodoroPhase.STUDY, nextStudy.phase)
        assertNull(noMin)
    }

    @Test
    fun stopsAfterBreakWhenAutoLoopDisabled() {
        val start = PomodoroEngine.startStudy("Maths", 25, 5, autoLoop = false, nowEpochMs = 0L)
        val (brk, mins) = PomodoroEngine.advanceIfDue(start, 25 * 60_000L)
        assertEquals(25, mins)
        val (idle, noMins) = PomodoroEngine.advanceIfDue(brk, brk.phaseEndsAtEpochMs)
        assertEquals(PomodoroPhase.IDLE, idle.phase)
        assertNull(noMins)
    }
}
