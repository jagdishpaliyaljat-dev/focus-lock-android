package com.focuslock.service.blocking

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tracks per-app daily foreground launch counts persisted in SharedPreferences
 * (automatically rolled over each calendar day) to curb compulsive phone checking.
 */
@Singleton
class AppLaunchTracker @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    private val lock = Any()

    fun getTodayCount(packageName: String, nowEpochMs: Long = System.currentTimeMillis()): Int {
        synchronized(lock) {
            ensureTodayLocked(nowEpochMs)
            return prefs.getInt(keyFor(packageName), 0)
        }
    }

    /**
     * Checks whether opening [packageName] exceeds [limits]. If allowed, increments the count.
     * Returns `true` when blocked (quota already reached), `false` when allowed.
     */
    fun recordAndCheckExceeded(
        packageName: String,
        limits: Map<String, Int>,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Boolean {
        val cap = limits[packageName] ?: return false
        if (cap <= 0) return false
        synchronized(lock) {
            ensureTodayLocked(nowEpochMs)
            val current = prefs.getInt(keyFor(packageName), 0)
            if (current >= cap) return true
            prefs.edit().putInt(keyFor(packageName), current + 1).apply()
            return false
        }
    }

    fun getAllTodayCounts(nowEpochMs: Long = System.currentTimeMillis()): Map<String, Int> {
        synchronized(lock) {
            ensureTodayLocked(nowEpochMs)
            return prefs.all
                .filterKeys { it.startsWith(COUNT_PREFIX) }
                .mapKeys { it.key.removePrefix(COUNT_PREFIX) }
                .mapValues { (it.value as? Int) ?: 0 }
        }
    }

    private fun ensureTodayLocked(nowEpochMs: Long) {
        val today = dayKey(nowEpochMs)
        val savedDay = prefs.getString(KEY_DAY, null)
        if (savedDay != today) {
            prefs.edit().clear().putString(KEY_DAY, today).apply()
        }
    }

    private fun keyFor(packageName: String): String = "$COUNT_PREFIX$packageName"

    companion object {
        private const val PREFS_NAME = "app_launch_counts"
        private const val KEY_DAY = "day_key"
        private const val COUNT_PREFIX = "cnt:"

        internal fun dayKey(epochMs: Long): String {
            val cal = java.util.Calendar.getInstance().apply { timeInMillis = epochMs }
            val y = cal.get(java.util.Calendar.YEAR)
            val m = cal.get(java.util.Calendar.MONTH) + 1
            val d = cal.get(java.util.Calendar.DAY_OF_MONTH)
            return String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
        }

        internal fun isQuotaReached(currentCount: Int, limit: Int): Boolean =
            limit > 0 && currentCount >= limit
    }
}
