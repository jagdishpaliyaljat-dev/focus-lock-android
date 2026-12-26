package com.focuslock.service.security

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

private val Context.securityDataStore by preferencesDataStore(name = "security_state")
private val KEY_EMERGENCY_UNLOCK_UNTIL = longPreferencesKey("emergency_unlock_until_elapsed")
private val KEY_EMERGENCY_LAST_DATE = stringPreferencesKey("emergency_unlock_last_date")
private val KEY_UNINSTALL_PROTECTION_ENABLED = booleanPreferencesKey("uninstall_protection_enabled")
private val KEY_UNINSTALL_UNLOCK_MONTH = stringPreferencesKey("uninstall_unlock_month")
private val KEY_UNINSTALL_UNLOCK_UNTIL_EPOCH = longPreferencesKey("uninstall_unlock_until_epoch_ms")

private val KEY_SHORT_FORM_BLOCKER = booleanPreferencesKey("short_form_blocker_enabled")
private val KEY_NOTIFICATION_SHIELD = booleanPreferencesKey("notification_shield_enabled")
private val KEY_MINDFUL_PAUSE_ENABLED = booleanPreferencesKey("mindful_pause_enabled")
private val KEY_MINDFUL_PAUSE_SECONDS = intPreferencesKey("mindful_pause_seconds")
private val KEY_DAILY_LIMITS_JSON = stringPreferencesKey("daily_limits_json")
private val KEY_QUICK_FOCUS_UNTIL_ELAPSED = longPreferencesKey("quick_focus_until_elapsed")
private val KEY_QUICK_FOCUS_MINUTES = intPreferencesKey("quick_focus_minutes")

data class FocusModePrefs(
    val shortFormBlockerEnabled: Boolean = true,
    val notificationShieldEnabled: Boolean = true,
    val mindfulPauseEnabled: Boolean = true,
    val mindfulPauseSeconds: Int = 10,
    val dailyLimits: Map<String, Int> = emptyMap(),
    val quickFocusUntilElapsed: Long = 0L,
    val quickFocusMinutes: Int = 25
) {
    fun isQuickFocusActive(nowElapsed: Long = android.os.SystemClock.elapsedRealtime()): Boolean {
        val remaining = quickFocusUntilElapsed - nowElapsed
        return remaining in 1L..SecurityStateStore.MAX_QUICK_FOCUS_MS
    }

    fun quickFocusMinutesRemaining(nowElapsed: Long = android.os.SystemClock.elapsedRealtime()): Int {
        val remaining = (quickFocusUntilElapsed - nowElapsed).coerceAtLeast(0L)
        if (remaining == 0L || remaining > SecurityStateStore.MAX_QUICK_FOCUS_MS) return 0
        return ((remaining + 59_999L) / 60_000L).toInt()
    }
}

data class UninstallProtectionState(
    val enabled: Boolean = false,
    val lastUnlockMonth: String = "",
    val unlockUntilEpochMs: Long = 0L
) {
    fun usedThisMonth(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        val currentMonth = SecurityStateStore.currentMonthKey(nowEpochMs)
        return lastUnlockMonth.isNotBlank() && lastUnlockMonth == currentMonth
    }

    fun canUseMonthlyUnlock(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        return SecurityStateStore.canUseMonthlyUninstallUnlock(
            lastUsedMonth = lastUnlockMonth,
            currentMonth = SecurityStateStore.currentMonthKey(nowEpochMs)
        )
    }

    fun isUnlockWindowActive(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        return SecurityStateStore.isUninstallUnlockWindowActive(
            untilEpochMs = unlockUntilEpochMs,
            nowEpochMs = nowEpochMs
        )
    }

    fun nextAvailableLabel(nowEpochMs: Long = System.currentTimeMillis()): String {
        return SecurityStateStore.nextMonthFirstDayLabel(nowEpochMs)
    }
}

@Singleton
class SecurityStateStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun grantEmergencyUnlock(durationMs: Long = MAX_EMERGENCY_UNLOCK_MS) {
        val until = android.os.SystemClock.elapsedRealtime() +
                durationMs.coerceIn(1L, MAX_EMERGENCY_UNLOCK_MS)
        val today = currentDayKey()
        context.securityDataStore.edit {
            it[KEY_EMERGENCY_UNLOCK_UNTIL] = until
            it[KEY_EMERGENCY_LAST_DATE] = today
        }
    }

    suspend fun canUseEmergencyUnlockToday(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        val last = context.securityDataStore.data.first()[KEY_EMERGENCY_LAST_DATE] ?: ""
        return last != currentDayKey(nowEpochMs)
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

    val focusModePrefsFlow: Flow<FocusModePrefs> = context.securityDataStore.data.map { prefs ->
        val rawLimits = prefs[KEY_DAILY_LIMITS_JSON]
        val limits = if (rawLimits.isNullOrBlank()) {
            emptyMap()
        } else {
            runCatching { json.decodeFromString<Map<String, Int>>(rawLimits) }.getOrDefault(emptyMap())
        }
        FocusModePrefs(
            shortFormBlockerEnabled = prefs[KEY_SHORT_FORM_BLOCKER] ?: true,
            notificationShieldEnabled = prefs[KEY_NOTIFICATION_SHIELD] ?: true,
            mindfulPauseEnabled = prefs[KEY_MINDFUL_PAUSE_ENABLED] ?: true,
            mindfulPauseSeconds = (prefs[KEY_MINDFUL_PAUSE_SECONDS] ?: 10).coerceIn(5, 30),
            dailyLimits = limits,
            quickFocusUntilElapsed = prefs[KEY_QUICK_FOCUS_UNTIL_ELAPSED] ?: 0L,
            quickFocusMinutes = (prefs[KEY_QUICK_FOCUS_MINUTES] ?: 25).coerceIn(5, 180)
        )
    }

    suspend fun setShortFormBlockerEnabled(enabled: Boolean) {
        context.securityDataStore.edit { it[KEY_SHORT_FORM_BLOCKER] = enabled }
    }

    suspend fun setNotificationShieldEnabled(enabled: Boolean) {
        context.securityDataStore.edit { it[KEY_NOTIFICATION_SHIELD] = enabled }
    }

    suspend fun setMindfulPauseEnabled(enabled: Boolean) {
        context.securityDataStore.edit { it[KEY_MINDFUL_PAUSE_ENABLED] = enabled }
    }

    suspend fun setDailyLimit(packageName: String, minutesPerDay: Int?) {
        context.securityDataStore.edit { prefs ->
            val current = prefs[KEY_DAILY_LIMITS_JSON]
                ?.let { runCatching { json.decodeFromString<Map<String, Int>>(it) }.getOrNull() }
                ?.toMutableMap()
                ?: mutableMapOf()
            if (minutesPerDay == null || minutesPerDay <= 0) {
                current.remove(packageName)
            } else {
                current[packageName] = minutesPerDay.coerceIn(1, 720)
            }
            prefs[KEY_DAILY_LIMITS_JSON] = json.encodeToString(current)
        }
    }

    suspend fun startQuickFocus(minutes: Int) {
        val clamped = minutes.coerceIn(5, 180)
        val until = android.os.SystemClock.elapsedRealtime() + clamped * 60_000L
        context.securityDataStore.edit {
            it[KEY_QUICK_FOCUS_MINUTES] = clamped
            it[KEY_QUICK_FOCUS_UNTIL_ELAPSED] = until
        }
    }

    suspend fun stopQuickFocus() {
        context.securityDataStore.edit { it.remove(KEY_QUICK_FOCUS_UNTIL_ELAPSED) }
    }

    val uninstallProtectionStateFlow: Flow<UninstallProtectionState> = context.securityDataStore.data.map { prefs ->
        UninstallProtectionState(
            enabled = prefs[KEY_UNINSTALL_PROTECTION_ENABLED] ?: false,
            lastUnlockMonth = prefs[KEY_UNINSTALL_UNLOCK_MONTH] ?: "",
            unlockUntilEpochMs = prefs[KEY_UNINSTALL_UNLOCK_UNTIL_EPOCH] ?: 0L
        )
    }

    suspend fun setUninstallProtectionEnabled(enabled: Boolean) {
        context.securityDataStore.edit { prefs ->
            prefs[KEY_UNINSTALL_PROTECTION_ENABLED] = enabled
            if (enabled) {
                prefs.remove(KEY_UNINSTALL_UNLOCK_UNTIL_EPOCH)
            }
        }
    }

    /**
     * Grants a one-time-per-month 15-minute window allowing the user to disable Device Admin
     * and uninstall Focus Lock. Returns false if the monthly pass was already used.
     */
    suspend fun grantMonthlyUninstallUnlock(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        val currentMonth = currentMonthKey(nowEpochMs)
        var granted = false
        context.securityDataStore.edit { prefs ->
            val lastMonth = prefs[KEY_UNINSTALL_UNLOCK_MONTH] ?: ""
            if (canUseMonthlyUninstallUnlock(lastMonth, currentMonth)) {
                prefs[KEY_UNINSTALL_UNLOCK_MONTH] = currentMonth
                prefs[KEY_UNINSTALL_UNLOCK_UNTIL_EPOCH] = nowEpochMs + UNINSTALL_UNLOCK_WINDOW_MS
                granted = true
            }
        }
        return granted
    }

    companion object {
        const val MAX_EMERGENCY_UNLOCK_MS = 15 * 60_000L
        const val UNINSTALL_UNLOCK_WINDOW_MS = 15 * 60_000L
        const val MAX_QUICK_FOCUS_MS = 180 * 60_000L + 60_000L

        fun currentMonthKey(nowEpochMs: Long = System.currentTimeMillis()): String {
            val cal = Calendar.getInstance().apply { timeInMillis = nowEpochMs }
            val year = cal.get(Calendar.YEAR)
            val month = cal.get(Calendar.MONTH) + 1
            return String.format(Locale.US, "%04d-%02d", year, month)
        }

        fun currentDayKey(nowEpochMs: Long = System.currentTimeMillis()): String {
            return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowEpochMs))
        }

        fun canUseMonthlyUninstallUnlock(lastUsedMonth: String, currentMonth: String): Boolean {
            if (lastUsedMonth.isBlank()) return true
            return lastUsedMonth != currentMonth
        }

        fun isUninstallUnlockWindowActive(untilEpochMs: Long, nowEpochMs: Long): Boolean {
            val remaining = untilEpochMs - nowEpochMs
            // Guard against manual backward clock shifts turning a 15-min pass into weeks.
            return remaining in 1L..(UNINSTALL_UNLOCK_WINDOW_MS + 60_000L)
        }

        fun nextMonthFirstDayLabel(nowEpochMs: Long = System.currentTimeMillis()): String {
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowEpochMs
                set(Calendar.DAY_OF_MONTH, 1)
                add(Calendar.MONTH, 1)
            }
            return SimpleDateFormat("d MMM yyyy", Locale.ENGLISH).format(Date(cal.timeInMillis))
        }
    }
}
