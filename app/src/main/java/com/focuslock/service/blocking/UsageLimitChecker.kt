package com.focuslock.service.blocking

import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.SystemClock
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Checks today's foreground usage time per app via UsageStatsManager with a 30s in-memory cache
 * so accessibility callbacks never hit system services on every window event.
 */
@Singleton
class UsageLimitChecker @Inject constructor(
    @ApplicationContext private val context: Context
) {
    @Volatile private var cachedAtElapsed = 0L
    @Volatile private var cachedUsageMs: Map<String, Long> = emptyMap()

    fun getUsedMinutesToday(packageName: String): Int {
        val ms = getUsageMap()[packageName] ?: 0L
        return (ms / 60_000L).toInt()
    }

    fun isLimitExceeded(packageName: String, limits: Map<String, Int>): Boolean {
        val capMinutes = limits[packageName] ?: return false
        if (capMinutes <= 0) return false
        val usedMs = getUsageMap()[packageName] ?: 0L
        return usedMs >= capMinutes * 60_000L
    }

    private fun getUsageMap(): Map<String, Long> {
        val nowElapsed = SystemClock.elapsedRealtime()
        if (nowElapsed - cachedAtElapsed < CACHE_TTL_MS && cachedUsageMs.isNotEmpty()) {
            return cachedUsageMs
        }
        val map = queryTodayUsage()
        cachedUsageMs = map
        cachedAtElapsed = nowElapsed
        return map
    }

    private fun queryTodayUsage(): Map<String, Long> {
        return runCatching {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                ?: return emptyMap()
            val startOfDay = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val stats = usm.queryUsageStats(
                UsageStatsManager.INTERVAL_DAILY,
                startOfDay,
                System.currentTimeMillis()
            ) ?: return emptyMap()

            val totals = mutableMapOf<String, Long>()
            for (entry in stats) {
                if (entry.totalTimeInForeground > 0L) {
                    totals[entry.packageName] =
                        (totals[entry.packageName] ?: 0L) + entry.totalTimeInForeground
                }
            }
            totals
        }.getOrDefault(emptyMap())
    }

    companion object {
        private const val CACHE_TTL_MS = 30_000L
    }
}
