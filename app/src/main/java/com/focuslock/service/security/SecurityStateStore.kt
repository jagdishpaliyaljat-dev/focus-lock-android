package com.focuslock.service.security

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

private val Context.securityDataStore by preferencesDataStore(name = "security_state")
private val KEY_EMERGENCY_UNLOCK_UNTIL = longPreferencesKey("emergency_unlock_until_elapsed")

@Singleton
class SecurityStateStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    suspend fun grantEmergencyUnlock(durationMs: Long = 15 * 60_000L) {
        val until = android.os.SystemClock.elapsedRealtime() + durationMs
        context.securityDataStore.edit { it[KEY_EMERGENCY_UNLOCK_UNTIL] = until }
    }

    suspend fun emergencyUnlockUntilElapsed(): Long {
        return context.securityDataStore.data.first()[KEY_EMERGENCY_UNLOCK_UNTIL] ?: 0L
    }

    suspend fun isEmergencyUnlockActive(): Boolean {
        return android.os.SystemClock.elapsedRealtime() < emergencyUnlockUntilElapsed()
    }

    suspend fun clearEmergencyUnlock() {
        context.securityDataStore.edit { it.remove(KEY_EMERGENCY_UNLOCK_UNTIL) }
    }
}
