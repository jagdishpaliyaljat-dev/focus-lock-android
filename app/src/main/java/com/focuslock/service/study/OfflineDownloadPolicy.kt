package com.focuslock.service.study

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pure JVM state & policy for Zero-Internet offline study mode with a daily
 * timed Offline Download Allowance (e.g. 30 min/day to download lectures/PDFs).
 */
data class OfflineDownloadState(
    val zeroInternetEnabled: Boolean = false,
    val dailyAllowanceMinutes: Int = OfflineDownloadPolicy.DEFAULT_DAILY_ALLOWANCE_MIN,
    val usedAllowanceSecondsToday: Int = 0,
    val usedAllowanceDayKey: String = "",
    val allowanceActiveUntilEpochMs: Long = 0L,
    val allowanceStartedAtEpochMs: Long = 0L
)

object OfflineDownloadPolicy {
    const val DEFAULT_DAILY_ALLOWANCE_MIN = 30
    const val MIN_DAILY_ALLOWANCE_MIN = 5
    const val MAX_DAILY_ALLOWANCE_MIN = 120
    private const val CLOCK_SHIFT_GUARD_MS = 60_000L

    val DAILY_ALLOWANCE_OPTIONS: List<Int> = listOf(15, 30, 60)

    fun dayKey(nowEpochMs: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowEpochMs))

    /** Resets daily usage on a new calendar day and closes any expired allowance window. */
    fun normalize(
        state: OfflineDownloadState,
        todayKey: String = dayKey(),
        nowEpochMs: Long = System.currentTimeMillis()
    ): OfflineDownloadState {
        val safeDaily = state.dailyAllowanceMinutes.coerceIn(MIN_DAILY_ALLOWANCE_MIN, MAX_DAILY_ALLOWANCE_MIN)
        val dailyCapSeconds = safeDaily * 60

        val dayRolled = state.usedAllowanceDayKey != todayKey
        val baseUsedSeconds = if (dayRolled) 0 else state.usedAllowanceSecondsToday.coerceIn(0, dailyCapSeconds)
        val baseDayKey = todayKey

        if (state.allowanceActiveUntilEpochMs <= 0L) {
            return state.copy(
                dailyAllowanceMinutes = safeDaily,
                usedAllowanceSecondsToday = baseUsedSeconds,
                usedAllowanceDayKey = baseDayKey,
                allowanceActiveUntilEpochMs = 0L,
                allowanceStartedAtEpochMs = 0L
            )
        }

        val maxWindowMs = dailyCapSeconds * 1_000L + CLOCK_SHIFT_GUARD_MS
        val remainingMs = state.allowanceActiveUntilEpochMs - nowEpochMs
        if (remainingMs in 1L..maxWindowMs && !dayRolled) {
            return state.copy(
                dailyAllowanceMinutes = safeDaily,
                usedAllowanceSecondsToday = baseUsedSeconds,
                usedAllowanceDayKey = baseDayKey
            )
        }

        // Window expired, rolled past midnight, or clock jumped backward: settle elapsed seconds and close.
        val consumedSeconds = if (dayRolled) {
            0
        } else {
            val plannedEnd = state.allowanceActiveUntilEpochMs
            val start = state.allowanceStartedAtEpochMs.takeIf { it > 0L && it <= plannedEnd } ?: plannedEnd
            val effectiveEnd = minOf(nowEpochMs, plannedEnd).coerceAtLeast(start)
            ((effectiveEnd - start) / 1_000L).toInt().coerceAtLeast(0)
        }

        return state.copy(
            dailyAllowanceMinutes = safeDaily,
            usedAllowanceSecondsToday = (baseUsedSeconds + consumedSeconds).coerceIn(0, dailyCapSeconds),
            usedAllowanceDayKey = baseDayKey,
            allowanceActiveUntilEpochMs = 0L,
            allowanceStartedAtEpochMs = 0L
        )
    }

    fun isAllowanceWindowActive(
        state: OfflineDownloadState,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (state.allowanceActiveUntilEpochMs <= 0L) return false
        val dailyCapMs = state.dailyAllowanceMinutes.coerceIn(MIN_DAILY_ALLOWANCE_MIN, MAX_DAILY_ALLOWANCE_MIN) * 60_000L
        val remainingMs = state.allowanceActiveUntilEpochMs - nowEpochMs
        return remainingMs in 1L..(dailyCapMs + CLOCK_SHIFT_GUARD_MS)
    }

    fun allowanceWindowRemainingSeconds(
        state: OfflineDownloadState,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Int {
        if (!isAllowanceWindowActive(state, nowEpochMs)) return 0
        return ((state.allowanceActiveUntilEpochMs - nowEpochMs + 999L) / 1_000L).toInt().coerceAtLeast(0)
    }

    fun remainingDailyAllowanceSeconds(
        state: OfflineDownloadState,
        todayKey: String? = null,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Int {
        val resolvedDay = todayKey ?: dayKey(nowEpochMs)
        val normalized = normalize(state, resolvedDay, nowEpochMs)
        val dailyCapSeconds = normalized.dailyAllowanceMinutes * 60
        val baseRemaining = (dailyCapSeconds - normalized.usedAllowanceSecondsToday).coerceAtLeast(0)
        if (!isAllowanceWindowActive(normalized, nowEpochMs)) return baseRemaining
        val start = normalized.allowanceStartedAtEpochMs.takeIf { it > 0L } ?: return baseRemaining
        val elapsedActiveSec = ((nowEpochMs - start) / 1_000L).toInt().coerceAtLeast(0)
        return (baseRemaining - elapsedActiveSec).coerceAtLeast(0)
    }

    /**
     * Returns true when all internet traffic should be blackholed by the VPN tunnel.
     * During an active Mock Test with [mockTestForceOffline], download allowances are strictly blocked.
     */
    fun shouldBlockAllInternet(
        state: OfflineDownloadState,
        mockTestForceOffline: Boolean = false,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (mockTestForceOffline) return true
        if (!state.zeroInternetEnabled) return false
        return !isAllowanceWindowActive(state, nowEpochMs)
    }

    /**
     * Starts a timed offline download allowance window up to the remaining daily budget.
     * Returns null if today's allowance is completely exhausted.
     */
    fun startAllowanceWindow(
        state: OfflineDownloadState,
        requestedMinutes: Int,
        todayKey: String? = null,
        nowEpochMs: Long = System.currentTimeMillis()
    ): OfflineDownloadState? {
        val resolvedDay = todayKey ?: dayKey(nowEpochMs)
        val normalized = normalize(state, resolvedDay, nowEpochMs)
        val settled = if (isAllowanceWindowActive(normalized, nowEpochMs)) {
            stopAllowanceWindow(normalized, resolvedDay, nowEpochMs)
        } else {
            normalized
        }
        val remainingSec = remainingDailyAllowanceSeconds(settled, resolvedDay, nowEpochMs)
        if (remainingSec < 30) return null
        val requestedSec = requestedMinutes.coerceIn(1, MAX_DAILY_ALLOWANCE_MIN) * 60
        val grantSec = minOf(requestedSec, remainingSec)
        return settled.copy(
            allowanceStartedAtEpochMs = nowEpochMs,
            allowanceActiveUntilEpochMs = nowEpochMs + grantSec * 1_000L
        )
    }

    /** Stops the active download window early and banks unused seconds for later today. */
    fun stopAllowanceWindow(
        state: OfflineDownloadState,
        todayKey: String? = null,
        nowEpochMs: Long = System.currentTimeMillis()
    ): OfflineDownloadState {
        val resolvedDay = todayKey ?: dayKey(nowEpochMs)
        val normalized = normalize(state, resolvedDay, nowEpochMs)
        if (!isAllowanceWindowActive(normalized, nowEpochMs)) {
            return normalized.copy(allowanceStartedAtEpochMs = 0L, allowanceActiveUntilEpochMs = 0L)
        }
        val dailyCapSeconds = normalized.dailyAllowanceMinutes * 60
        val start = normalized.allowanceStartedAtEpochMs.takeIf { it > 0L } ?: nowEpochMs
        val elapsedSec = ((nowEpochMs - start).coerceAtLeast(0L) / 1_000L).toInt()
        return normalized.copy(
            usedAllowanceSecondsToday = (normalized.usedAllowanceSecondsToday + elapsedSec).coerceIn(0, dailyCapSeconds),
            allowanceStartedAtEpochMs = 0L,
            allowanceActiveUntilEpochMs = 0L
        )
    }

    fun formatMinutesSeconds(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val m = safe / 60
        val s = safe % 60
        return String.format(Locale.US, "%02d:%02d", m, s)
    }

    fun formatMinutesRounded(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        if (safe == 0) return "0m"
        val mins = (safe + 59) / 60
        return "${mins}m"
    }
}
