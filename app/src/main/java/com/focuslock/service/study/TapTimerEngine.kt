package com.focuslock.service.study

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

enum class TapTimerPhase { IDLE, RUNNING, GAP }

enum class TapTimerSegmentType { SESSION, GAP }

/** Single recorded chronological block — either an active focus SESSION or a GAP between sessions. */
data class TapTimerSegment(
    val id: String,
    val type: TapTimerSegmentType,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val label: String = ""
) {
    val durationSeconds: Long
        get() = ((endEpochMs - startEpochMs) / 1_000L).coerceAtLeast(0L)
}

/** Persistent state for the One-Tap ("Tap-Tap") Timer & full chronological timeline. */
data class TapTimerState(
    val phase: TapTimerPhase = TapTimerPhase.IDLE,
    val activeStartEpochMs: Long = 0L,
    val lastStoppedEpochMs: Long = 0L,
    val segments: List<TapTimerSegment> = emptyList()
)

/** Per-day aggregated summary for the Timeline viewer (supports midnight-split segments). */
data class TapTimerDaySummary(
    val date: LocalDate,
    val segments: List<TapTimerSegment>,
    val totalSessionSec: Long,
    val totalGapSec: Long,
    val sessionCount: Int,
    val gapCount: Int,
    val longestSessionSec: Long,
    val longestGapSec: Long
)

/**
 * Pure JVM state machine for the One-Tap Timer & automatic Gap counter:
 * - IDLE    + Tap -> RUNNING (starts session immediately)
 * - RUNNING + Tap -> GAP     (closes & saves SESSION, immediately begins counting GAP)
 * - GAP     + Tap -> RUNNING (closes & saves GAP, immediately begins next SESSION)
 * - End Day       -> IDLE    (closes any running SESSION; discards live overnight gap)
 */
object TapTimerEngine {
    const val MAX_SAVED_SEGMENTS = 1_000
    const val DOUBLE_TAP_DEBOUNCE_MS = 500L

    private val timeFormatter12 = DateTimeFormatter.ofPattern("h:mm a", Locale.US)

    /**
     * Toggles the timer on a single tap.
     * Returns `(nextState, closedSegmentOrNull)`.
     */
    fun onTap(
        state: TapTimerState,
        nowEpochMs: Long = System.currentTimeMillis(),
        idGenerator: () -> String = { UUID.randomUUID().toString() }
    ): Pair<TapTimerState, TapTimerSegment?> {
        return when (state.phase) {
            TapTimerPhase.IDLE -> {
                state.copy(
                    phase = TapTimerPhase.RUNNING,
                    activeStartEpochMs = nowEpochMs,
                    lastStoppedEpochMs = 0L
                ) to null
            }
            TapTimerPhase.RUNNING -> {
                val start = state.activeStartEpochMs
                if (start > 0L && nowEpochMs >= start && nowEpochMs - start < DOUBLE_TAP_DEBOUNCE_MS) {
                    return state to null
                }
                val closed = if (start > 0L && nowEpochMs > start) {
                    TapTimerSegment(
                        id = idGenerator(),
                        type = TapTimerSegmentType.SESSION,
                        startEpochMs = start,
                        endEpochMs = nowEpochMs
                    )
                } else {
                    null
                }
                val nextSegments = appendCapped(state.segments, closed)
                state.copy(
                    phase = TapTimerPhase.GAP,
                    activeStartEpochMs = 0L,
                    lastStoppedEpochMs = nowEpochMs,
                    segments = nextSegments
                ) to closed
            }
            TapTimerPhase.GAP -> {
                val gapStart = state.lastStoppedEpochMs
                if (gapStart > 0L && nowEpochMs >= gapStart && nowEpochMs - gapStart < DOUBLE_TAP_DEBOUNCE_MS) {
                    return state to null
                }
                val closedGap = if (gapStart > 0L && nowEpochMs > gapStart) {
                    TapTimerSegment(
                        id = idGenerator(),
                        type = TapTimerSegmentType.GAP,
                        startEpochMs = gapStart,
                        endEpochMs = nowEpochMs
                    )
                } else {
                    null
                }
                val nextSegments = appendCapped(state.segments, closedGap)
                state.copy(
                    phase = TapTimerPhase.RUNNING,
                    activeStartEpochMs = nowEpochMs,
                    lastStoppedEpochMs = 0L,
                    segments = nextSegments
                ) to closedGap
            }
        }
    }

    /**
     * Ends tracking for the day:
     * - If RUNNING: closes and saves the active SESSION, then returns to IDLE.
     * - If GAP: stops the live gap counter without polluting history with overnight sleep.
     */
    fun endDay(
        state: TapTimerState,
        nowEpochMs: Long = System.currentTimeMillis(),
        idGenerator: () -> String = { UUID.randomUUID().toString() }
    ): Pair<TapTimerState, TapTimerSegment?> {
        return when (state.phase) {
            TapTimerPhase.IDLE -> state to null
            TapTimerPhase.RUNNING -> {
                val start = state.activeStartEpochMs
                val closed = if (start > 0L && nowEpochMs > start) {
                    TapTimerSegment(
                        id = idGenerator(),
                        type = TapTimerSegmentType.SESSION,
                        startEpochMs = start,
                        endEpochMs = nowEpochMs
                    )
                } else {
                    null
                }
                state.copy(
                    phase = TapTimerPhase.IDLE,
                    activeStartEpochMs = 0L,
                    lastStoppedEpochMs = 0L,
                    segments = appendCapped(state.segments, closed)
                ) to closed
            }
            TapTimerPhase.GAP -> {
                state.copy(
                    phase = TapTimerPhase.IDLE,
                    activeStartEpochMs = 0L,
                    lastStoppedEpochMs = 0L
                ) to null
            }
        }
    }

    fun deleteSegment(state: TapTimerState, segmentId: String): TapTimerState =
        state.copy(segments = state.segments.filterNot { it.id == segmentId })

    fun clearHistory(state: TapTimerState): TapTimerState =
        state.copy(segments = emptyList())

    /** Live elapsed seconds for either the active RUNNING session or the active GAP counter. */
    fun liveElapsedSeconds(
        state: TapTimerState,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Long {
        val anchor = when (state.phase) {
            TapTimerPhase.RUNNING -> state.activeStartEpochMs
            TapTimerPhase.GAP -> state.lastStoppedEpochMs
            TapTimerPhase.IDLE -> return 0L
        }
        if (anchor <= 0L) return 0L
        return ((nowEpochMs - anchor) / 1_000L).coerceAtLeast(0L)
    }

    /**
     * Groups saved segments by calendar day (newest day first), splitting any segment
     * that crosses midnight so each day's Focus and Gap totals stay exact.
     */
    fun groupSegmentsByDay(
        segments: List<TapTimerSegment>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<TapTimerDaySummary> {
        if (segments.isEmpty()) return emptyList()
        val byDate = LinkedHashMap<LocalDate, MutableList<TapTimerSegment>>()

        for (seg in segments) {
            if (seg.endEpochMs <= seg.startEpochMs) continue
            var cursorStart = seg.startEpochMs
            val finalEnd = seg.endEpochMs

            while (cursorStart < finalEnd) {
                val startDate = Instant.ofEpochMilli(cursorStart).atZone(zoneId).toLocalDate()
                val nextMidnightMs = startDate.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
                val chunkEnd = minOf(finalEnd, nextMidnightMs)
                if (chunkEnd > cursorStart) {
                    val piece = if (cursorStart == seg.startEpochMs && chunkEnd == seg.endEpochMs) {
                        seg
                    } else {
                        seg.copy(startEpochMs = cursorStart, endEpochMs = chunkEnd)
                    }
                    byDate.getOrPut(startDate) { mutableListOf() }.add(piece)
                }
                cursorStart = if (chunkEnd > cursorStart) chunkEnd else finalEnd
            }
        }

        return byDate.entries
            .sortedByDescending { it.key }
            .map { (date, list) ->
                val sorted = list.sortedByDescending { it.startEpochMs }
                var totalSession = 0L
                var totalGap = 0L
                var sessionCount = 0
                var gapCount = 0
                var longestSession = 0L
                var longestGap = 0L
                for (item in sorted) {
                    val dur = item.durationSeconds
                    if (item.type == TapTimerSegmentType.SESSION) {
                        totalSession += dur
                        sessionCount++
                        if (dur > longestSession) longestSession = dur
                    } else {
                        totalGap += dur
                        gapCount++
                        if (dur > longestGap) longestGap = dur
                    }
                }
                TapTimerDaySummary(
                    date = date,
                    segments = sorted,
                    totalSessionSec = totalSession,
                    totalGapSec = totalGap,
                    sessionCount = sessionCount,
                    gapCount = gapCount,
                    longestSessionSec = longestSession,
                    longestGapSec = longestGap
                )
            }
    }

    fun formatClockHms(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val h = safe / 3600L
        val m = (safe % 3600L) / 60L
        val s = safe % 60L
        return if (h > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%02d:%02d", m, s)
        }
    }

    fun formatDuration(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val h = safe / 3600L
        val m = (safe % 3600L) / 60L
        val s = safe % 60L
        return when {
            h > 0L && m > 0L -> "${h}h ${m}m"
            h > 0L -> "${h}h"
            m > 0L && s > 0L -> "${m}m ${s}s"
            m > 0L -> "${m}m"
            else -> "${s}s"
        }
    }

    fun formatTimeRange(
        startEpochMs: Long,
        endEpochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val start = Instant.ofEpochMilli(startEpochMs).atZone(zoneId).format(timeFormatter12)
        val end = Instant.ofEpochMilli(endEpochMs).atZone(zoneId).format(timeFormatter12)
        return "$start – $end"
    }

    private fun appendCapped(
        existing: List<TapTimerSegment>,
        newSegment: TapTimerSegment?
    ): List<TapTimerSegment> {
        if (newSegment == null) return existing
        val updated = existing + newSegment
        return if (updated.size > MAX_SAVED_SEGMENTS) updated.takeLast(MAX_SAVED_SEGMENTS) else updated
    }
}
