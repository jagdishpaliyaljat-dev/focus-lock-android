package com.focuslock.service.security

import android.content.Context
import android.os.SystemClock
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

private val Context.timeDataStore by preferencesDataStore(name = "trusted_time")
private val KEY_ANCHOR_WALL = longPreferencesKey("anchor_wall_ms")
private val KEY_ANCHOR_ELAPSED = longPreferencesKey("anchor_elapsed_ms")
private val KEY_LAST_WALL = longPreferencesKey("last_wall_ms")
private val KEY_LAST_ELAPSED = longPreferencesKey("last_elapsed_ms")
private val KEY_TAMPER_DETECTED = longPreferencesKey("time_tamper_detected_at")

@Singleton
class TrustedTimeManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    suspend fun anchorNow() {
        context.timeDataStore.edit {
            it[KEY_ANCHOR_WALL] = System.currentTimeMillis()
            it[KEY_ANCHOR_ELAPSED] = SystemClock.elapsedRealtime()
            it[KEY_LAST_WALL] = System.currentTimeMillis()
            it[KEY_LAST_ELAPSED] = SystemClock.elapsedRealtime()
        }
    }

    suspend fun checkForTamper(): Boolean {
        val prefs = context.timeDataStore.data.first()
        val lastWall = prefs[KEY_LAST_WALL] ?: return false.also { anchorNow() }
        val lastElapsed = prefs[KEY_LAST_ELAPSED] ?: return false.also { anchorNow() }

        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val wallDelta = nowWall - lastWall
        val elapsedDelta = nowElapsed - lastElapsed

        // If wall clock moved backward or jumped far more than elapsed time, flag tamper.
        val suspicious = isClockManipulated(wallDelta, elapsedDelta)

        context.timeDataStore.edit {
            it[KEY_LAST_WALL] = nowWall
            it[KEY_LAST_ELAPSED] = nowElapsed
            if (suspicious) it[KEY_TAMPER_DETECTED] = nowWall
        }
        return suspicious
    }

    suspend fun lastTamperAt(): Long {
        return context.timeDataStore.data.first()[KEY_TAMPER_DETECTED] ?: 0L
    }

    /**
     * Trusted "now" based on elapsedRealtime anchor when available.
     */
    suspend fun trustedNowMillis(): Long {
        val prefs = context.timeDataStore.data.first()
        val anchorWall = prefs[KEY_ANCHOR_WALL] ?: System.currentTimeMillis()
        val anchorElapsed = prefs[KEY_ANCHOR_ELAPSED] ?: SystemClock.elapsedRealtime()
        return anchorWall + (SystemClock.elapsedRealtime() - anchorElapsed)
    }

    fun isInUnlockWindow(startMinute: Int, endMinute: Int): Boolean {
        // Use wall clock for window-of-day; tamper detection flags manipulation.
        val now = Calendar.getInstance()
        val currentMinute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val start = startMinute.coerceIn(0, 1439)
        val end = endMinute.coerceIn(0, 1439)
        return if (start <= end) {
            currentMinute in start..end
        } else {
            currentMinute >= start || currentMinute <= end
        }
    }

    companion object {
        private const val MAX_ALLOWED_CLOCK_DRIFT_MS = 2 * 60_000L

        internal fun isClockManipulated(wallDeltaMs: Long, elapsedDeltaMs: Long): Boolean {
            return wallDeltaMs < -30_000L ||
                kotlin.math.abs(wallDeltaMs - elapsedDeltaMs) > MAX_ALLOWED_CLOCK_DRIFT_MS
        }
    }
}
