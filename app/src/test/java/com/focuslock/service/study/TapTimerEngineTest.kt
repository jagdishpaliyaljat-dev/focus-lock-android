package com.focuslock.service.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class TapTimerEngineTest {

    @Test
    fun fullTapSequenceRecordsSessionsAndGapsAccurately() {
        var seq = 0
        val idGen = { "seg_${++seq}" }
        val t0 = 1_700_000_000_000L

        // 1. IDLE -> Tap starts Session 1
        val (s1, closed1) = TapTimerEngine.onTap(TapTimerState(), nowEpochMs = t0, idGenerator = idGen)
        assertEquals(TapTimerPhase.RUNNING, s1.phase)
        assertEquals(t0, s1.activeStartEpochMs)
        assertNull(closed1)
        assertEquals(45L, TapTimerEngine.liveElapsedSeconds(s1, t0 + 45_000L))

        // 2. RUNNING -> Tap after 10m closes Session 1 and starts live Gap counter
        val t1 = t0 + 10 * 60_000L
        val (s2, closed2) = TapTimerEngine.onTap(s1, nowEpochMs = t1, idGenerator = idGen)
        assertEquals(TapTimerPhase.GAP, s2.phase)
        assertNotNull(closed2)
        assertEquals(TapTimerSegmentType.SESSION, closed2!!.type)
        assertEquals(600L, closed2.durationSeconds)
        assertEquals(120L, TapTimerEngine.liveElapsedSeconds(s2, t1 + 120_000L))

        // 3. GAP -> Tap after 5m closes Gap 1 and immediately starts Session 2
        val t2 = t1 + 5 * 60_000L
        val (s3, closed3) = TapTimerEngine.onTap(s2, nowEpochMs = t2, idGenerator = idGen)
        assertEquals(TapTimerPhase.RUNNING, s3.phase)
        assertNotNull(closed3)
        assertEquals(TapTimerSegmentType.GAP, closed3!!.type)
        assertEquals(300L, closed3.durationSeconds)
        assertEquals(2, s3.segments.size)
        assertEquals(t2, s3.activeStartEpochMs)
    }

    @Test
    fun rapidDoubleTapIsDebounced() {
        val t0 = 1_700_000_000_000L
        val (running, _) = TapTimerEngine.onTap(TapTimerState(), nowEpochMs = t0)
        val (stillRunning, closed) = TapTimerEngine.onTap(running, nowEpochMs = t0 + 200L)
        assertEquals(TapTimerPhase.RUNNING, stillRunning.phase)
        assertNull(closed)
        assertTrue(stillRunning.segments.isEmpty())
    }

    @Test
    fun endDaySavesActiveSessionAndDiscardsOpenOvernightGap() {
        val t0 = 1_700_000_000_000L
        val (running, _) = TapTimerEngine.onTap(TapTimerState(), nowEpochMs = t0)
        val (endedFromRun, savedSession) = TapTimerEngine.endDay(running, nowEpochMs = t0 + 180_000L)
        assertEquals(TapTimerPhase.IDLE, endedFromRun.phase)
        assertNotNull(savedSession)
        assertEquals(TapTimerSegmentType.SESSION, savedSession!!.type)
        assertEquals(180L, savedSession.durationSeconds)

        // End Day during GAP should return to IDLE without appending a gap segment.
        val (inGap, _) = TapTimerEngine.onTap(running, nowEpochMs = t0 + 60_000L)
        val sizeBefore = inGap.segments.size
        val (endedFromGap, closedGap) = TapTimerEngine.endDay(inGap, nowEpochMs = t0 + 300_000L)
        assertEquals(TapTimerPhase.IDLE, endedFromGap.phase)
        assertNull(closedGap)
        assertEquals(sizeBefore, endedFromGap.segments.size)
    }

    @Test
    fun groupSegmentsByDaySplitsMidnightCrossingSegments() {
        val zone = ZoneId.of("Asia/Kolkata")
        val day1 = LocalDate.of(2027, 1, 1)
        val day2 = LocalDate.of(2027, 1, 2)
        val start = day1.atTime(23, 40).atZone(zone).toInstant().toEpochMilli()
        val end = day2.atTime(0, 30).atZone(zone).toInstant().toEpochMilli()

        val groups = TapTimerEngine.groupSegmentsByDay(
            listOf(TapTimerSegment("s1", TapTimerSegmentType.SESSION, start, end)),
            zoneId = zone
        )
        assertEquals(2, groups.size)
        // Newest day first
        assertEquals(day2, groups[0].date)
        assertEquals(30 * 60L, groups[0].totalSessionSec)
        assertEquals(day1, groups[1].date)
        assertEquals(20 * 60L, groups[1].totalSessionSec)
    }

    @Test
    fun backwardClockShiftNeverProducesNegativeElapsed() {
        val t0 = 1_700_000_000_000L
        val (running, _) = TapTimerEngine.onTap(TapTimerState(), nowEpochMs = t0)
        assertEquals(0L, TapTimerEngine.liveElapsedSeconds(running, t0 - 60_000L))
    }

    @Test
    fun formattersReturnCleanReadableText() {
        assertEquals("00:45", TapTimerEngine.formatClockHms(45))
        assertEquals("12:05", TapTimerEngine.formatClockHms(725))
        assertEquals("1:05:09", TapTimerEngine.formatClockHms(3909))
        assertEquals("45s", TapTimerEngine.formatDuration(45))
        assertEquals("12m 8s", TapTimerEngine.formatDuration(728))
        assertEquals("1h 24m", TapTimerEngine.formatDuration(5040))
    }
}
