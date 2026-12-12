package com.focuslock.service.security

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.securityDataStore by preferencesDataStore(name = "security_state")
private val KEY_EMERGENCY_UNLOCK_UNTIL = longPreferencesKey("emergency_unlock_until_elapsed")

@Singleton
class SecurityStateStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    suspend fun grantEmergencyUnlock(durationMs: Long = MAX_EMERGENCY_UNLOCK_MS) {
        val until = android.os.SystemClock.elapsedRealtime() +
                durationMs.coerceIn(1L, MAX_EMERGENCY_UNLOCK_MS)
        context.securityDataStore.edit { it[KEY_EMERGENCY_UNLOCK_UNTIL] = until }
    }

    suspend fun emergencyUnlockUntilElapsed(): Long {
        return context.securityDataStore.data.first()[KEY_EMERGENCY_UNLOCK_UNTIL] ?: 0L
    }

    /** Observes only the bypass timestamp so blocking checks never hit the disk per event. */
    val emergencyUnlockUntilFlow: Flow<Long> = context.securityDataStore.data.map { prefs ->
        prefs[KEY_EMERGENCY_UNLOCK_UNTIL] ?: 0L
    }

    suspend fun isEmergencyUnlockActive(): Boolean {
        val remaining = emergencyUnlockUntilElapsed() - android.os.SystemClock.elapsedRealtime()
        // elapsedRealtime resets on reboot; a persisted pre-reboot timestamp would
        // otherwise look like a bypass lasting days. A real bypass is at most 15 min.
        return remaining in 1L..(MAX_EMERGENCY_UNLOCK_MS + 60_000L)
    }

    suspend fun clearEmergencyUnlock() {
        context.securityDataStore.edit { it.remove(KEY_EMERGENCY_UNLOCK_UNTIL) }
    }

    companion object {
        const val MAX_EMERGENCY_UNLOCK_MS = 15 * 60_000L
    }
}
