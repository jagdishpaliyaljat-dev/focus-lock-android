package com.focuslock.service.study

/**
 * Pure JVM state machine for Pomodoro Study + Auto-Break cycles (e.g. 50m study / 10m break).
 * During the break phase, apps relax temporarily while short-form video feeds and adult shields
 * stay strictly enforced ("no-reel break").
 */
enum class PomodoroPhase { IDLE, STUDY, BREAK }

data class PomodoroState(
    val phase: PomodoroPhase = PomodoroPhase.IDLE,
    val subject: String = "Physics",
    val studyMinutes: Int = 50,
    val breakMinutes: Int = 10,
    val phaseEndsAtEpochMs: Long = 0L,
    val completedCycles: Int = 0,
    val autoLoop: Boolean = true
) {
    fun remainingSeconds(nowEpochMs: Long = System.currentTimeMillis()): Int {
        if (phase == PomodoroPhase.IDLE) return 0
        return ((phaseEndsAtEpochMs - nowEpochMs).coerceAtLeast(0L) / 1000L).toInt()
    }

    fun isPhaseExpired(nowEpochMs: Long = System.currentTimeMillis()): Boolean =
        phase != PomodoroPhase.IDLE && nowEpochMs >= phaseEndsAtEpochMs
}

object PomodoroEngine {

    fun startStudy(
        subject: String,
        studyMinutes: Int,
        breakMinutes: Int,
        autoLoop: Boolean = true,
        nowEpochMs: Long = System.currentTimeMillis()
    ): PomodoroState {
        val safeStudy = studyMinutes.coerceIn(5, 180)
        val safeBreak = breakMinutes.coerceIn(2, 30)
        return PomodoroState(
            phase = PomodoroPhase.STUDY,
            subject = subject.trim().ifBlank { "General Study" },
            studyMinutes = safeStudy,
            breakMinutes = safeBreak,
            phaseEndsAtEpochMs = nowEpochMs + safeStudy * 60_000L,
            completedCycles = 0,
            autoLoop = autoLoop
        )
    }

    /**
     * Advances phase when expired. Returns `(newState, completedStudyMinutesOrNull)`.
     */
    fun advanceIfDue(
        state: PomodoroState,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Pair<PomodoroState, Int?> {
        if (!state.isPhaseExpired(nowEpochMs)) return state to null
        return when (state.phase) {
            PomodoroPhase.STUDY -> {
                val breakState = state.copy(
                    phase = PomodoroPhase.BREAK,
                    phaseEndsAtEpochMs = nowEpochMs + state.breakMinutes * 60_000L,
                    completedCycles = state.completedCycles + 1
                )
                breakState to state.studyMinutes
            }
            PomodoroPhase.BREAK -> {
                if (state.autoLoop) {
                    val nextStudy = state.copy(
                        phase = PomodoroPhase.STUDY,
                        phaseEndsAtEpochMs = nowEpochMs + state.studyMinutes * 60_000L
                    )
                    nextStudy to null
                } else {
                    PomodoroState(
                        phase = PomodoroPhase.IDLE,
                        subject = state.subject,
                        studyMinutes = state.studyMinutes,
                        breakMinutes = state.breakMinutes,
                        completedCycles = state.completedCycles,
                        autoLoop = false
                    ) to null
                }
            }
            PomodoroPhase.IDLE -> state to null
        }
    }
}
