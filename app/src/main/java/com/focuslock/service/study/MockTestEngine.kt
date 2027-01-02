package com.focuslock.service.study

import java.util.Locale

/** Preset exam formats for one-tap Mock Test / Exam Hall Mode setup. */
data class MockTestPreset(
    val id: String,
    val label: String,
    val durationMinutes: Int,
    val subtitle: String
)

/** Persistent state for an active timed Mock Test / Exam Hall or no-bypass Zen Mode session. */
data class MockTestState(
    val active: Boolean = false,
    val examLabel: String = "JEE Main",
    val durationMinutes: Int = 180,
    val startedAtEpochMs: Long = 0L,
    val endsAtEpochMs: Long = 0L,
    val forceOffline: Boolean = true,
    val strictDnd: Boolean = true,
    val allowCalculator: Boolean = false,
    val noBypass: Boolean = false,
    val exitAttempts: Int = 0
)

/**
 * Pure JVM state machine for Mock Test / Exam Hall Mode and strict no-bypass Zen Mode.
 * Locks down all non-essential apps, enforces optional Zero-Internet (ignoring download
 * allowances), and tracks elapsed time and early-exit attempts for honest self-review.
 */
object MockTestEngine {
    const val MIN_DURATION_MIN = 15
    const val MAX_DURATION_MIN = 240
    const val ZEN_MODE_DURATION_MIN = 120
    const val ZEN_MODE_LABEL = "Zen Mode"
    private const val CLOCK_SHIFT_GUARD_MS = 60_000L

    val PRESETS: List<MockTestPreset> = listOf(
        MockTestPreset("jee", "JEE Main", 180, "3h"),
        MockTestPreset("neet", "NEET UG", 200, "3h 20m"),
        MockTestPreset("upsc", "UPSC Prelims", 120, "2h"),
        MockTestPreset("quick", "Quick Mock", 60, "1h")
    )

    fun startZenMode2h(nowEpochMs: Long = System.currentTimeMillis()): MockTestState =
        startMock(
            examLabel = ZEN_MODE_LABEL,
            durationMinutes = ZEN_MODE_DURATION_MIN,
            forceOffline = true,
            strictDnd = true,
            allowCalculator = false,
            noBypass = true,
            nowEpochMs = nowEpochMs
        )

    fun startMock(
        examLabel: String,
        durationMinutes: Int,
        forceOffline: Boolean = true,
        strictDnd: Boolean = true,
        allowCalculator: Boolean = false,
        noBypass: Boolean = false,
        nowEpochMs: Long = System.currentTimeMillis()
    ): MockTestState {
        val safeDuration = durationMinutes.coerceIn(MIN_DURATION_MIN, MAX_DURATION_MIN)
        val safeLabel = examLabel.trim().ifBlank { "Mock Test" }.take(40)
        return MockTestState(
            active = true,
            examLabel = safeLabel,
            durationMinutes = safeDuration,
            startedAtEpochMs = nowEpochMs,
            endsAtEpochMs = nowEpochMs + safeDuration * 60_000L,
            forceOffline = forceOffline,
            strictDnd = strictDnd,
            allowCalculator = if (noBypass) false else allowCalculator,
            noBypass = noBypass,
            exitAttempts = 0
        )
    }

    fun isRunning(
        state: MockTestState,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (!state.active || state.endsAtEpochMs <= 0L) return false
        val maxWindowMs = MAX_DURATION_MIN * 60_000L + CLOCK_SHIFT_GUARD_MS
        val remaining = state.endsAtEpochMs - nowEpochMs
        return remaining in 1L..maxWindowMs
    }

    fun remainingSeconds(
        state: MockTestState,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Int {
        if (!isRunning(state, nowEpochMs)) return 0
        return ((state.endsAtEpochMs - nowEpochMs + 999L) / 1_000L).toInt().coerceAtLeast(0)
    }

    fun elapsedMinutes(
        state: MockTestState,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Int {
        if (!state.active || state.startedAtEpochMs <= 0L) return 0
        val effectiveEnd = minOf(nowEpochMs, state.endsAtEpochMs).coerceAtLeast(state.startedAtEpochMs)
        return ((effectiveEnd - state.startedAtEpochMs) / 60_000L).toInt()
            .coerceIn(0, state.durationMinutes.coerceIn(MIN_DURATION_MIN, MAX_DURATION_MIN))
    }

    fun progressFraction(
        state: MockTestState,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Float {
        if (!state.active || state.durationMinutes <= 0 || state.endsAtEpochMs <= state.startedAtEpochMs) return 0f
        val totalMs = (state.endsAtEpochMs - state.startedAtEpochMs).toFloat()
        val elapsedMs = (nowEpochMs - state.startedAtEpochMs).toFloat().coerceIn(0f, totalMs)
        return (elapsedMs / totalMs).coerceIn(0f, 1f)
    }

    fun recordExitAttempt(state: MockTestState): MockTestState {
        if (!state.active) return state
        return state.copy(exitAttempts = state.exitAttempts + 1)
    }

    /**
     * Completes the session if its timer expired (or clock shifted anomalously).
     * Returns `(nextState, completedStudyMinutesOrNull)`.
     */
    fun completeIfDue(
        state: MockTestState,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Pair<MockTestState, Int?> {
        if (!state.active) return state to null
        if (isRunning(state, nowEpochMs)) return state to null
        val mins = elapsedMinutes(state, nowEpochMs).takeIf { it >= 1 }
        return MockTestState(
            active = false,
            examLabel = state.examLabel,
            durationMinutes = state.durationMinutes,
            forceOffline = state.forceOffline,
            strictDnd = state.strictDnd,
            allowCalculator = state.allowCalculator,
            noBypass = state.noBypass,
            exitAttempts = state.exitAttempts
        ) to mins
    }

    fun formatCountdownHms(remainingSeconds: Int): String {
        val safe = remainingSeconds.coerceAtLeast(0)
        val hours = safe / 3600
        val mins = (safe % 3600) / 60
        val secs = safe % 60
        return String.format(Locale.US, "%02d:%02d:%02d", hours, mins, secs)
    }

    fun formatCompactRemaining(remainingSeconds: Int): String {
        val safe = remainingSeconds.coerceAtLeast(0)
        val minsTotal = (safe + 59) / 60
        val h = minsTotal / 60
        val m = minsTotal % 60
        return when {
            h > 0 && m > 0 -> "${h}H ${m}M"
            h > 0 -> "${h}H"
            else -> "${minsTotal.coerceAtLeast(1)}M"
        }
    }
}
