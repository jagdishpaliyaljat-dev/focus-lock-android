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
private val KEY_UNINSTALL_ALLOWED_DAY = intPreferencesKey("uninstall_allowed_day_of_week")
private val KEY_UNINSTALL_WINDOW_START_MIN = intPreferencesKey("uninstall_window_start_min")
private val KEY_UNINSTALL_WINDOW_END_MIN = intPreferencesKey("uninstall_window_end_min")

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
    val unlockUntilEpochMs: Long = 0L,
    val allowedDayOfWeek: Int = Calendar.SUNDAY,
    val windowStartMinute: Int = SecurityStateStore.DEFAULT_UNINSTALL_START_MIN,
    val windowEndMinute: Int = SecurityStateStore.DEFAULT_UNINSTALL_END_MIN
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

    fun isInFixedDayAndTime(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        return SecurityStateStore.isInAllowedUninstallWindow(
            allowedDayOfWeek = allowedDayOfWeek,
            startMinute = windowStartMinute,
            endMinute = windowEndMinute,
            nowEpochMs = nowEpochMs
        )
    }

    fun canRequestUninstallNow(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        return isInFixedDayAndTime(nowEpochMs) && canUseMonthlyUnlock(nowEpochMs)
    }

    fun canEditWindowNow(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        return !enabled || isInFixedDayAndTime(nowEpochMs)
    }

    fun isUnlockWindowActive(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        return SecurityStateStore.isUninstallUnlockWindowActive(
            untilEpochMs = unlockUntilEpochMs,
            nowEpochMs = nowEpochMs
        )
    }

    fun allowedScheduleLabel(): String {
        return SecurityStateStore.formatUninstallSchedule(allowedDayOfWeek, windowStartMinute, windowEndMinute)
    }

    fun nextWindowLabel(nowEpochMs: Long = System.currentTimeMillis()): String {
        return SecurityStateStore.nextAllowedWindowLabel(allowedDayOfWeek, windowStartMinute, nowEpochMs)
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
        // Emergency unlock bypass is permanently disabled by product configuration.
        clearEmergencyUnlock()
    }

    suspend fun canUseEmergencyUnlockToday(nowEpochMs: Long = System.currentTimeMillis()): Boolean = false

    suspend fun emergencyUnlockUntilElapsed(): Long = 0L

    /** Always emits 0L — emergency unlock bypass has been removed. */
    val emergencyUnlockUntilFlow: Flow<Long> = context.securityDataStore.data.map { 0L }

    suspend fun isEmergencyUnlockActive(): Boolean = false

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
            unlockUntilEpochMs = prefs[KEY_UNINSTALL_UNLOCK_UNTIL_EPOCH] ?: 0L,
            allowedDayOfWeek = (prefs[KEY_UNINSTALL_ALLOWED_DAY] ?: Calendar.SUNDAY)
                .takeIf { it in Calendar.SUNDAY..Calendar.SATURDAY } ?: Calendar.SUNDAY,
            windowStartMinute = (prefs[KEY_UNINSTALL_WINDOW_START_MIN] ?: DEFAULT_UNINSTALL_START_MIN).coerceIn(0, 1439),
            windowEndMinute = (prefs[KEY_UNINSTALL_WINDOW_END_MIN] ?: DEFAULT_UNINSTALL_END_MIN).coerceIn(0, 1439)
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
     * Updates the fixed weekly day & time window allowed for uninstalling.
     * Blocked if uninstall protection is ON and we are currently outside the existing window
     * (prevents switching the day to "today" to bypass protection).
     */
    suspend fun updateUninstallSchedule(
        dayOfWeek: Int,
        startMinute: Int,
        endMinute: Int,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Boolean {
        val safeDay = dayOfWeek.takeIf { it in Calendar.SUNDAY..Calendar.SATURDAY } ?: Calendar.SUNDAY
        val safeStart = startMinute.coerceIn(0, 1439)
        val safeEnd = endMinute.coerceIn(0, 1439)
        var updated = false
        context.securityDataStore.edit { prefs ->
            val enabled = prefs[KEY_UNINSTALL_PROTECTION_ENABLED] ?: false
            val currentDay = (prefs[KEY_UNINSTALL_ALLOWED_DAY] ?: Calendar.SUNDAY)
                .takeIf { it in Calendar.SUNDAY..Calendar.SATURDAY } ?: Calendar.SUNDAY
            val currentStart = (prefs[KEY_UNINSTALL_WINDOW_START_MIN] ?: DEFAULT_UNINSTALL_START_MIN).coerceIn(0, 1439)
            val currentEnd = (prefs[KEY_UNINSTALL_WINDOW_END_MIN] ?: DEFAULT_UNINSTALL_END_MIN).coerceIn(0, 1439)
            val canEdit = !enabled || isInAllowedUninstallWindow(currentDay, currentStart, currentEnd, nowEpochMs)
            if (canEdit) {
                prefs[KEY_UNINSTALL_ALLOWED_DAY] = safeDay
                prefs[KEY_UNINSTALL_WINDOW_START_MIN] = safeStart
                prefs[KEY_UNINSTALL_WINDOW_END_MIN] = safeEnd
                updated = true
            }
        }
        return updated
    }

    sealed class UninstallUnlockResult {
        data object Granted : UninstallUnlockResult()
        data class OutsideFixedWindow(val scheduleLabel: String, val nextWindowLabel: String) : UninstallUnlockResult()
        data class MonthlyLimitReached(val nextDateLabel: String) : UninstallUnlockResult()
    }

    /**
     * Grants a 15-minute uninstall window ONLY when:
     * 1. Today matches the user's fixed weekly day AND current time is inside the fixed window.
     * 2. The once-per-month pass has not been used yet.
     */
    suspend fun grantMonthlyUninstallUnlock(nowEpochMs: Long = System.currentTimeMillis()): UninstallUnlockResult {
        val currentMonth = currentMonthKey(nowEpochMs)
        var outcome: UninstallUnlockResult = UninstallUnlockResult.MonthlyLimitReached(nextMonthFirstDayLabel(nowEpochMs))
        context.securityDataStore.edit { prefs ->
            val allowedDay = (prefs[KEY_UNINSTALL_ALLOWED_DAY] ?: Calendar.SUNDAY)
                .takeIf { it in Calendar.SUNDAY..Calendar.SATURDAY } ?: Calendar.SUNDAY
            val startMin = (prefs[KEY_UNINSTALL_WINDOW_START_MIN] ?: DEFAULT_UNINSTALL_START_MIN).coerceIn(0, 1439)
            val endMin = (prefs[KEY_UNINSTALL_WINDOW_END_MIN] ?: DEFAULT_UNINSTALL_END_MIN).coerceIn(0, 1439)

            if (!isInAllowedUninstallWindow(allowedDay, startMin, endMin, nowEpochMs)) {
                outcome = UninstallUnlockResult.OutsideFixedWindow(
                    scheduleLabel = formatUninstallSchedule(allowedDay, startMin, endMin),
                    nextWindowLabel = nextAllowedWindowLabel(allowedDay, startMin, nowEpochMs)
                )
                return@edit
            }

            val lastMonth = prefs[KEY_UNINSTALL_UNLOCK_MONTH] ?: ""
            if (canUseMonthlyUninstallUnlock(lastMonth, currentMonth)) {
                prefs[KEY_UNINSTALL_UNLOCK_MONTH] = currentMonth
                prefs[KEY_UNINSTALL_UNLOCK_UNTIL_EPOCH] = nowEpochMs + UNINSTALL_UNLOCK_WINDOW_MS
                outcome = UninstallUnlockResult.Granted
            } else {
                outcome = UninstallUnlockResult.MonthlyLimitReached(nextMonthFirstDayLabel(nowEpochMs))
            }
        }
        return outcome
    }

    companion object {
        const val MAX_EMERGENCY_UNLOCK_MS = 15 * 60_000L
        const val UNINSTALL_UNLOCK_WINDOW_MS = 15 * 60_000L
        const val MAX_QUICK_FOCUS_MS = 180 * 60_000L + 60_000L
        const val DEFAULT_UNINSTALL_START_MIN = 20 * 60 // 20:00
        const val DEFAULT_UNINSTALL_END_MIN = 20 * 60 + 30 // 20:30

        val ORDERED_DAYS: List<Int> = listOf(
            Calendar.MONDAY,
            Calendar.TUESDAY,
            Calendar.WEDNESDAY,
            Calendar.THURSDAY,
            Calendar.FRIDAY,
            Calendar.SATURDAY,
            Calendar.SUNDAY
        )

        fun dayShortLabel(dayOfWeek: Int): String = when (dayOfWeek) {
            Calendar.MONDAY -> "Mon"
            Calendar.TUESDAY -> "Tue"
            Calendar.WEDNESDAY -> "Wed"
            Calendar.THURSDAY -> "Thu"
            Calendar.FRIDAY -> "Fri"
            Calendar.SATURDAY -> "Sat"
            else -> "Sun"
        }

        fun dayFullLabel(dayOfWeek: Int): String = when (dayOfWeek) {
            Calendar.MONDAY -> "Monday"
            Calendar.TUESDAY -> "Tuesday"
            Calendar.WEDNESDAY -> "Wednesday"
            Calendar.THURSDAY -> "Thursday"
            Calendar.FRIDAY -> "Friday"
            Calendar.SATURDAY -> "Saturday"
            else -> "Sunday"
        }

        fun formatMinute(minuteOfDay: Int): String {
            val clamped = minuteOfDay.coerceIn(0, 1439)
            return String.format(Locale.US, "%02d:%02d", clamped / 60, clamped % 60)
        }

        fun formatUninstallSchedule(dayOfWeek: Int, startMinute: Int, endMinute: Int): String {
            val suffix = if (startMinute > endMinute) " (+1d)" else ""
            return "${dayFullLabel(dayOfWeek)} · ${formatMinute(startMinute)}–${formatMinute(endMinute)}$suffix"
        }

        /**
         * Pure check supporting both same-day (e.g. Sun 20:00–20:30) and overnight
         * (e.g. Sun 23:30–00:30) fixed weekly uninstall windows.
         */
        fun isInAllowedUninstallWindow(
            allowedDayOfWeek: Int,
            startMinute: Int,
            endMinute: Int,
            nowEpochMs: Long = System.currentTimeMillis()
        ): Boolean {
            val cal = Calendar.getInstance().apply { timeInMillis = nowEpochMs }
            val today = cal.get(Calendar.DAY_OF_WEEK)
            val minute = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
            val start = startMinute.coerceIn(0, 1439)
            val end = endMinute.coerceIn(0, 1439)
            return if (start <= end) {
                today == allowedDayOfWeek && minute in start..end
            } else {
                val nextDay = if (allowedDayOfWeek == Calendar.SATURDAY) Calendar.SUNDAY else allowedDayOfWeek + 1
                (today == allowedDayOfWeek && minute >= start) || (today == nextDay && minute <= end)
            }
        }

        fun nextAllowedWindowLabel(
            allowedDayOfWeek: Int,
            startMinute: Int,
            nowEpochMs: Long = System.currentTimeMillis()
        ): String {
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowEpochMs
                set(Calendar.HOUR_OF_DAY, startMinute.coerceIn(0, 1439) / 60)
                set(Calendar.MINUTE, startMinute.coerceIn(0, 1439) % 60)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val currentDay = cal.get(Calendar.DAY_OF_WEEK)
            var daysAhead = (allowedDayOfWeek - currentDay + 7) % 7
            if (daysAhead == 0 && cal.timeInMillis <= nowEpochMs) {
                daysAhead = 7
            }
            cal.add(Calendar.DAY_OF_YEAR, daysAhead)
            val datePart = SimpleDateFormat("EEE, d MMM", Locale.ENGLISH).format(Date(cal.timeInMillis))
            return "$datePart · ${formatMinute(startMinute)}"
        }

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
