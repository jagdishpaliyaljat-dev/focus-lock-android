package com.focuslock.service.blocking

import android.os.SystemClock
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tracks temporary 5-minute mindful-pause grace passes in memory so users who intentionally
 * choose to continue after the breathing countdown are not interrupted again right away.
 */
@Singleton
class MindfulPauseManager @Inject constructor() {

    private val graceUntilElapsed = ConcurrentHashMap<String, Long>()
    private val lastShownElapsed = ConcurrentHashMap<String, Long>()

    fun isGraceActive(packageName: String, nowElapsed: Long = SystemClock.elapsedRealtime()): Boolean {
        val until = graceUntilElapsed[packageName] ?: return false
        if (nowElapsed >= until) {
            graceUntilElapsed.remove(packageName)
            return false
        }
        return true
    }

    fun grantGracePass(packageName: String, durationMs: Long = DEFAULT_GRACE_MS) {
        graceUntilElapsed[packageName] = SystemClock.elapsedRealtime() + durationMs
    }

    fun shouldShowPause(packageName: String, nowElapsed: Long = SystemClock.elapsedRealtime()): Boolean {
        if (isGraceActive(packageName, nowElapsed)) return false
        val last = lastShownElapsed[packageName] ?: 0L
        if (nowElapsed - last < SHOW_COOLDOWN_MS) return false
        lastShownElapsed[packageName] = nowElapsed
        return true
    }

    companion object {
        const val DEFAULT_GRACE_MS = 5 * 60_000L
        private const val SHOW_COOLDOWN_MS = 2_500L
    }
}
