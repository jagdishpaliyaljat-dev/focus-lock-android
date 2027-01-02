package com.focuslock.service.security

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.focuslock.service.blocking.BrowserUrlBlocker
import com.focuslock.service.study.GrayscaleHelper
import com.focuslock.service.study.MockTestEngine
import com.focuslock.service.study.MockTestState
import com.focuslock.service.study.OfflineDownloadPolicy
import com.focuslock.service.study.OfflineDownloadState
import com.focuslock.service.study.PomodoroPhase
import com.focuslock.service.study.PomodoroState
import com.focuslock.service.study.TapTimerEngine
import com.focuslock.service.study.TapTimerPhase
import com.focuslock.service.study.TapTimerSegment
import com.focuslock.service.study.TapTimerSegmentType
import com.focuslock.service.study.TapTimerState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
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
private val KEY_DAILY_LAUNCH_LIMITS_JSON = stringPreferencesKey("daily_launch_limits_json")
private val KEY_QUICK_FOCUS_UNTIL_ELAPSED = longPreferencesKey("quick_focus_until_elapsed")
private val KEY_QUICK_FOCUS_MINUTES = intPreferencesKey("quick_focus_minutes")

private val KEY_YOUTUBE_STUDY_ONLY = booleanPreferencesKey("youtube_study_only_enabled")
private val KEY_STORE_LOCK_ENABLED = booleanPreferencesKey("store_lock_enabled")
private val KEY_VPN_BYPASS_GUARD_ENABLED = booleanPreferencesKey("vpn_bypass_guard_enabled")
private val KEY_AUTO_DND_ENABLED = booleanPreferencesKey("auto_dnd_enabled")
private val KEY_WEBSITE_ALLOWLIST_ENABLED = booleanPreferencesKey("website_allowlist_enabled")
private val KEY_ALLOWED_WEBSITES_JSON = stringPreferencesKey("allowed_websites_json")
private val KEY_BEDTIME_SHIELD_ENABLED = booleanPreferencesKey("bedtime_shield_enabled")
private val KEY_BEDTIME_START_MIN = intPreferencesKey("bedtime_start_minute")
private val KEY_BEDTIME_END_MIN = intPreferencesKey("bedtime_end_minute")
private val KEY_EXAM_LOCK_UNTIL_EPOCH = longPreferencesKey("exam_lock_until_epoch_ms")
private val KEY_POMODORO_STATE_JSON = stringPreferencesKey("pomodoro_state_json")
private val KEY_STUDY_SESSIONS_JSON = stringPreferencesKey("study_sessions_json")
private val KEY_OFFLINE_STATE_JSON = stringPreferencesKey("offline_download_state_json")
private val KEY_MOCK_TEST_STATE_JSON = stringPreferencesKey("mock_test_state_json")
private val KEY_TAP_TIMER_STATE_JSON = stringPreferencesKey("tap_timer_state_json")
private val KEY_BLOCKED_SETTINGS_FEATURES_JSON = stringPreferencesKey("blocked_settings_features_json")
private val KEY_SETTINGS_FEATURES_ONLY_FOCUS = booleanPreferencesKey("settings_features_only_during_focus")
private val KEY_GRAYSCALE_LOCK_UNTIL_EPOCH = longPreferencesKey("grayscale_lock_until_epoch_ms")
private val KEY_GRAYSCALE_SYSTEM_BY_APP = booleanPreferencesKey("grayscale_system_enabled_by_app")

private val KEY_LAUNCHER_PINNED_JSON = stringPreferencesKey("student_launcher_pinned_json")
private val KEY_LAUNCHER_HIDE_BLOCKED = booleanPreferencesKey("student_launcher_hide_blocked")
private val KEY_LAUNCHER_EXAM_NAME = stringPreferencesKey("student_launcher_exam_name")
private val KEY_LAUNCHER_EXAM_DATE_ISO = stringPreferencesKey("student_launcher_exam_date_iso")
private val KEY_LAUNCHER_DAILY_GOAL = stringPreferencesKey("student_launcher_daily_goal")
private val KEY_LAUNCHER_STYLE = stringPreferencesKey("student_launcher_style")
private val KEY_LAUNCHER_DARK_WALLPAPER = booleanPreferencesKey("student_launcher_dark_wallpaper")
private val KEY_LAUNCHER_MONOCHROME_ICONS = booleanPreferencesKey("student_launcher_monochrome_icons")

data class StudentLauncherPrefs(
    val pinnedPackages: List<String> = emptyList(),
    val hideBlockedInDrawer: Boolean = true,
    val examName: String = "",
    val examDateIso: String = "",
    val dailyStudyGoal: String = "",
    val launcherStyle: String = "IOS",
    val darkWallpaper: Boolean = false,
    val monochromeIcons: Boolean = true
)

@Serializable
data class StudySessionRecord(
    val subject: String,
    val minutes: Int,
    val endedAtEpochMs: Long
)

@Serializable
private data class StoredPomodoroState(
    val phase: String = PomodoroPhase.IDLE.name,
    val subject: String = "Physics",
    val studyMinutes: Int = 50,
    val breakMinutes: Int = 10,
    val phaseEndsAtEpochMs: Long = 0L,
    val completedCycles: Int = 0,
    val autoLoop: Boolean = true
) {
    fun toDomain(): PomodoroState = PomodoroState(
        phase = runCatching { PomodoroPhase.valueOf(phase) }.getOrDefault(PomodoroPhase.IDLE),
        subject = subject,
        studyMinutes = studyMinutes.coerceIn(5, 180),
        breakMinutes = breakMinutes.coerceIn(2, 30),
        phaseEndsAtEpochMs = phaseEndsAtEpochMs,
        completedCycles = completedCycles.coerceAtLeast(0),
        autoLoop = autoLoop
    )

    companion object {
        fun fromDomain(state: PomodoroState): StoredPomodoroState = StoredPomodoroState(
            phase = state.phase.name,
            subject = state.subject,
            studyMinutes = state.studyMinutes,
            breakMinutes = state.breakMinutes,
            phaseEndsAtEpochMs = state.phaseEndsAtEpochMs,
            completedCycles = state.completedCycles,
            autoLoop = state.autoLoop
        )
    }
}

@Serializable
private data class StoredOfflineDownloadState(
    val zeroInternetEnabled: Boolean = false,
    val dailyAllowanceMinutes: Int = OfflineDownloadPolicy.DEFAULT_DAILY_ALLOWANCE_MIN,
    val usedAllowanceSecondsToday: Int = 0,
    val usedAllowanceDayKey: String = "",
    val allowanceActiveUntilEpochMs: Long = 0L,
    val allowanceStartedAtEpochMs: Long = 0L
) {
    fun toDomain(): OfflineDownloadState = OfflineDownloadState(
        zeroInternetEnabled = zeroInternetEnabled,
        dailyAllowanceMinutes = dailyAllowanceMinutes.coerceIn(
            OfflineDownloadPolicy.MIN_DAILY_ALLOWANCE_MIN,
            OfflineDownloadPolicy.MAX_DAILY_ALLOWANCE_MIN
        ),
        usedAllowanceSecondsToday = usedAllowanceSecondsToday.coerceAtLeast(0),
        usedAllowanceDayKey = usedAllowanceDayKey,
        allowanceActiveUntilEpochMs = allowanceActiveUntilEpochMs,
        allowanceStartedAtEpochMs = allowanceStartedAtEpochMs
    )

    companion object {
        fun fromDomain(state: OfflineDownloadState): StoredOfflineDownloadState = StoredOfflineDownloadState(
            zeroInternetEnabled = state.zeroInternetEnabled,
            dailyAllowanceMinutes = state.dailyAllowanceMinutes,
            usedAllowanceSecondsToday = state.usedAllowanceSecondsToday,
            usedAllowanceDayKey = state.usedAllowanceDayKey,
            allowanceActiveUntilEpochMs = state.allowanceActiveUntilEpochMs,
            allowanceStartedAtEpochMs = state.allowanceStartedAtEpochMs
        )
    }
}

@Serializable
private data class StoredMockTestState(
    val active: Boolean = false,
    val examLabel: String = "JEE Main",
    val durationMinutes: Int = 180,
    val startedAtEpochMs: Long = 0L,
    val endsAtEpochMs: Long = 0L,
    val forceOffline: Boolean = true,
    val strictDnd: Boolean = true,
    val allowCalculator: Boolean = false,
    val noBypass: Boolean = false,
    val exitAttempts: Int = 0
) {
    fun toDomain(): MockTestState = MockTestState(
        active = active,
        examLabel = examLabel,
        durationMinutes = durationMinutes.coerceIn(
            MockTestEngine.MIN_DURATION_MIN,
            MockTestEngine.MAX_DURATION_MIN
        ),
        startedAtEpochMs = startedAtEpochMs,
        endsAtEpochMs = endsAtEpochMs,
        forceOffline = forceOffline,
        strictDnd = strictDnd,
        allowCalculator = allowCalculator,
        noBypass = noBypass,
        exitAttempts = exitAttempts.coerceAtLeast(0)
    )

    companion object {
        fun fromDomain(state: MockTestState): StoredMockTestState = StoredMockTestState(
            active = state.active,
            examLabel = state.examLabel,
            durationMinutes = state.durationMinutes,
            startedAtEpochMs = state.startedAtEpochMs,
            endsAtEpochMs = state.endsAtEpochMs,
            forceOffline = state.forceOffline,
            strictDnd = state.strictDnd,
            allowCalculator = state.allowCalculator,
            noBypass = state.noBypass,
            exitAttempts = state.exitAttempts
        )
    }
}

@Serializable
private data class StoredTapTimerSegment(
    val id: String,
    val type: String = TapTimerSegmentType.SESSION.name,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val label: String = ""
) {
    fun toDomain(): TapTimerSegment = TapTimerSegment(
        id = id,
        type = runCatching { TapTimerSegmentType.valueOf(type) }.getOrDefault(TapTimerSegmentType.SESSION),
        startEpochMs = startEpochMs,
        endEpochMs = endEpochMs,
        label = label
    )

    companion object {
        fun fromDomain(segment: TapTimerSegment): StoredTapTimerSegment = StoredTapTimerSegment(
            id = segment.id,
            type = segment.type.name,
            startEpochMs = segment.startEpochMs,
            endEpochMs = segment.endEpochMs,
            label = segment.label
        )
    }
}

@Serializable
private data class StoredTapTimerState(
    val phase: String = TapTimerPhase.IDLE.name,
    val activeStartEpochMs: Long = 0L,
    val lastStoppedEpochMs: Long = 0L,
    val segments: List<StoredTapTimerSegment> = emptyList()
) {
    fun toDomain(): TapTimerState = TapTimerState(
        phase = runCatching { TapTimerPhase.valueOf(phase) }.getOrDefault(TapTimerPhase.IDLE),
        activeStartEpochMs = activeStartEpochMs,
        lastStoppedEpochMs = lastStoppedEpochMs,
        segments = segments.map { it.toDomain() }
    )

    companion object {
        fun fromDomain(state: TapTimerState): StoredTapTimerState = StoredTapTimerState(
            phase = state.phase.name,
            activeStartEpochMs = state.activeStartEpochMs,
            lastStoppedEpochMs = state.lastStoppedEpochMs,
            segments = state.segments.map { StoredTapTimerSegment.fromDomain(it) }
        )
    }
}

data class FocusModePrefs(
    val shortFormBlockerEnabled: Boolean = true,
    val notificationShieldEnabled: Boolean = true,
    val mindfulPauseEnabled: Boolean = true,
    val mindfulPauseSeconds: Int = 10,
    val dailyLimits: Map<String, Int> = emptyMap(),
    val dailyLaunchLimits: Map<String, Int> = emptyMap(),
    val quickFocusUntilElapsed: Long = 0L,
    val quickFocusMinutes: Int = 25,
    val youtubeStudyOnlyEnabled: Boolean = false,
    val storeLockEnabled: Boolean = true,
    val vpnBypassGuardEnabled: Boolean = true,
    val autoDndEnabled: Boolean = false,
    val websiteAllowlistEnabled: Boolean = false,
    val allowedWebsites: Set<String> = BrowserUrlBlocker.DEFAULT_STUDY_ALLOWLIST,
    val bedtimeShieldEnabled: Boolean = false,
    val bedtimeStartMinute: Int = SecurityStateStore.DEFAULT_BEDTIME_START_MIN,
    val bedtimeEndMinute: Int = SecurityStateStore.DEFAULT_BEDTIME_END_MIN,
    val examLockUntilEpochMs: Long = 0L,
    val pomodoroState: PomodoroState = PomodoroState(),
    val offlineState: OfflineDownloadState = OfflineDownloadState(),
    val mockTestState: MockTestState = MockTestState(),
    val blockedSettingsFeatures: Set<String> = emptySet(),
    val settingsFeaturesOnlyDuringFocus: Boolean = false,
    val grayscaleLockUntilEpochMs: Long = 0L,
    val grayscaleSystemEnabledByApp: Boolean = false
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

    fun isExamLockActive(nowEpochMs: Long = System.currentTimeMillis()): Boolean =
        PolicyGuard.isExamLockActive(examLockUntilEpochMs, nowEpochMs)

    fun isBedtimeActive(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        if (!bedtimeShieldEnabled) return false
        val cal = Calendar.getInstance().apply { timeInMillis = nowEpochMs }
        val minute = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return PolicyGuard.isBedtimeActive(minute, bedtimeStartMinute, bedtimeEndMinute)
    }

    fun isPomodoroStudyActive(nowEpochMs: Long = System.currentTimeMillis()): Boolean =
        pomodoroState.phase == PomodoroPhase.STUDY && nowEpochMs < pomodoroState.phaseEndsAtEpochMs

    fun isPomodoroBreakActive(nowEpochMs: Long = System.currentTimeMillis()): Boolean =
        pomodoroState.phase == PomodoroPhase.BREAK && nowEpochMs < pomodoroState.phaseEndsAtEpochMs

    fun isMockTestActive(nowEpochMs: Long = System.currentTimeMillis()): Boolean =
        MockTestEngine.isRunning(mockTestState, nowEpochMs)

    fun isZenModeActive(nowEpochMs: Long = System.currentTimeMillis()): Boolean =
        isMockTestActive(nowEpochMs) && mockTestState.noBypass

    fun isGrayscaleLocked(nowEpochMs: Long = System.currentTimeMillis()): Boolean =
        GrayscaleHelper.isLocked(grayscaleLockUntilEpochMs, nowEpochMs)

    fun isZeroInternetBlockingNow(nowEpochMs: Long = System.currentTimeMillis()): Boolean =
        OfflineDownloadPolicy.shouldBlockAllInternet(
            state = offlineState,
            mockTestForceOffline = isMockTestActive(nowEpochMs) && mockTestState.forceOffline,
            nowEpochMs = nowEpochMs
        )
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
    val emergencyUnlockUntilFlow: Flow<Long> = context.securityDataStore.data.map { 0L }.distinctUntilChanged()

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
        val rawLaunchLimits = prefs[KEY_DAILY_LAUNCH_LIMITS_JSON]
        val launchLimits = if (rawLaunchLimits.isNullOrBlank()) {
            emptyMap()
        } else {
            runCatching { json.decodeFromString<Map<String, Int>>(rawLaunchLimits) }.getOrDefault(emptyMap())
        }
        val rawAllowlist = prefs[KEY_ALLOWED_WEBSITES_JSON]
        val allowlist = if (rawAllowlist.isNullOrBlank()) {
            BrowserUrlBlocker.DEFAULT_STUDY_ALLOWLIST
        } else {
            runCatching { json.decodeFromString<Set<String>>(rawAllowlist) }
                .getOrDefault(BrowserUrlBlocker.DEFAULT_STUDY_ALLOWLIST)
        }
        val rawPomo = prefs[KEY_POMODORO_STATE_JSON]
        val pomoState = if (rawPomo.isNullOrBlank()) {
            PomodoroState()
        } else {
            runCatching { json.decodeFromString<StoredPomodoroState>(rawPomo).toDomain() }
                .getOrDefault(PomodoroState())
        }
        val rawOffline = prefs[KEY_OFFLINE_STATE_JSON]
        val offlineState = if (rawOffline.isNullOrBlank()) {
            OfflineDownloadState()
        } else {
            runCatching { json.decodeFromString<StoredOfflineDownloadState>(rawOffline).toDomain() }
                .getOrDefault(OfflineDownloadState())
        }
        val rawMock = prefs[KEY_MOCK_TEST_STATE_JSON]
        val mockTestState = if (rawMock.isNullOrBlank()) {
            MockTestState()
        } else {
            runCatching { json.decodeFromString<StoredMockTestState>(rawMock).toDomain() }
                .getOrDefault(MockTestState())
        }
        val rawSettingsFeatures = prefs[KEY_BLOCKED_SETTINGS_FEATURES_JSON]
        val blockedSettingsFeatures = if (rawSettingsFeatures.isNullOrBlank()) {
            emptySet()
        } else {
            runCatching { json.decodeFromString<Set<String>>(rawSettingsFeatures) }
                .getOrDefault(emptySet())
                .filter { it in BlockableSettingsFeature.BY_ID }
                .toSet()
        }
        FocusModePrefs(
            shortFormBlockerEnabled = prefs[KEY_SHORT_FORM_BLOCKER] ?: true,
            notificationShieldEnabled = prefs[KEY_NOTIFICATION_SHIELD] ?: true,
            mindfulPauseEnabled = prefs[KEY_MINDFUL_PAUSE_ENABLED] ?: true,
            mindfulPauseSeconds = (prefs[KEY_MINDFUL_PAUSE_SECONDS] ?: 10).coerceIn(5, 30),
            dailyLimits = limits,
            dailyLaunchLimits = launchLimits,
            quickFocusUntilElapsed = prefs[KEY_QUICK_FOCUS_UNTIL_ELAPSED] ?: 0L,
            quickFocusMinutes = (prefs[KEY_QUICK_FOCUS_MINUTES] ?: 25).coerceIn(5, 180),
            youtubeStudyOnlyEnabled = prefs[KEY_YOUTUBE_STUDY_ONLY] ?: false,
            storeLockEnabled = prefs[KEY_STORE_LOCK_ENABLED] ?: true,
            vpnBypassGuardEnabled = prefs[KEY_VPN_BYPASS_GUARD_ENABLED] ?: true,
            autoDndEnabled = prefs[KEY_AUTO_DND_ENABLED] ?: false,
            websiteAllowlistEnabled = prefs[KEY_WEBSITE_ALLOWLIST_ENABLED] ?: false,
            allowedWebsites = allowlist,
            bedtimeShieldEnabled = prefs[KEY_BEDTIME_SHIELD_ENABLED] ?: false,
            bedtimeStartMinute = (prefs[KEY_BEDTIME_START_MIN] ?: DEFAULT_BEDTIME_START_MIN).coerceIn(0, 1439),
            bedtimeEndMinute = (prefs[KEY_BEDTIME_END_MIN] ?: DEFAULT_BEDTIME_END_MIN).coerceIn(0, 1439),
            examLockUntilEpochMs = prefs[KEY_EXAM_LOCK_UNTIL_EPOCH] ?: 0L,
            pomodoroState = pomoState,
            offlineState = offlineState,
            mockTestState = mockTestState,
            blockedSettingsFeatures = blockedSettingsFeatures,
            settingsFeaturesOnlyDuringFocus = prefs[KEY_SETTINGS_FEATURES_ONLY_FOCUS] ?: false,
            grayscaleLockUntilEpochMs = prefs[KEY_GRAYSCALE_LOCK_UNTIL_EPOCH] ?: 0L,
            grayscaleSystemEnabledByApp = prefs[KEY_GRAYSCALE_SYSTEM_BY_APP] ?: false
        )
    }.distinctUntilChanged()

    suspend fun toggleBlockedSettingsFeature(featureId: String, blocked: Boolean) {
        if (featureId !in BlockableSettingsFeature.BY_ID) return
        context.securityDataStore.edit { prefs ->
            val current = prefs[KEY_BLOCKED_SETTINGS_FEATURES_JSON]
                ?.let { runCatching { json.decodeFromString<Set<String>>(it) }.getOrNull() }
                ?.toMutableSet()
                ?: mutableSetOf()
            if (blocked) current.add(featureId) else current.remove(featureId)
            val clean = current.filter { it in BlockableSettingsFeature.BY_ID }.toSet()
            prefs[KEY_BLOCKED_SETTINGS_FEATURES_JSON] = json.encodeToString(clean)
        }
    }

    suspend fun setBlockedSettingsFeatures(featureIds: Set<String>) {
        val clean = featureIds.filter { it in BlockableSettingsFeature.BY_ID }.toSet()
        context.securityDataStore.edit { prefs ->
            prefs[KEY_BLOCKED_SETTINGS_FEATURES_JSON] = json.encodeToString(clean)
        }
    }

    suspend fun setSettingsFeaturesOnlyDuringFocus(onlyDuringFocus: Boolean) {
        context.securityDataStore.edit { prefs ->
            prefs[KEY_SETTINGS_FEATURES_ONLY_FOCUS] = onlyDuringFocus
        }
    }

    /**
     * Activates a strict 2-hour Grayscale lock.
     * If already locked, refuses any change and returns the existing expiration timestamp.
     */
    suspend fun activateGrayscaleLock2h(
        nowEpochMs: Long = System.currentTimeMillis()
    ): Pair<Long, Boolean> {
        var resultUntil = 0L
        var alreadyLocked = false
        context.securityDataStore.edit { prefs ->
            val current = prefs[KEY_GRAYSCALE_LOCK_UNTIL_EPOCH] ?: 0L
            alreadyLocked = GrayscaleHelper.isLocked(current, nowEpochMs)
            resultUntil = GrayscaleHelper.nextLockUntil(current, nowEpochMs)
            if (!alreadyLocked) {
                prefs[KEY_GRAYSCALE_LOCK_UNTIL_EPOCH] = resultUntil
            }
        }
        return resultUntil to alreadyLocked
    }

    suspend fun setGrayscaleSystemEnabledByApp(enabledByApp: Boolean) {
        context.securityDataStore.edit { prefs ->
            prefs[KEY_GRAYSCALE_SYSTEM_BY_APP] = enabledByApp
        }
    }

    /**
     * Clears an expired 2-hour Grayscale lock.
     * Returns true ONLY if the app had turned on system-wide grayscale and should now restore it.
     */
    suspend fun clearExpiredGrayscaleLock(
        nowEpochMs: Long = System.currentTimeMillis()
    ): Boolean {
        var shouldRestoreSystem = false
        context.securityDataStore.edit { prefs ->
            val until = prefs[KEY_GRAYSCALE_LOCK_UNTIL_EPOCH] ?: 0L
            if (until > 0L && !GrayscaleHelper.isLocked(until, nowEpochMs)) {
                shouldRestoreSystem = prefs[KEY_GRAYSCALE_SYSTEM_BY_APP] ?: false
                prefs.remove(KEY_GRAYSCALE_LOCK_UNTIL_EPOCH)
                prefs[KEY_GRAYSCALE_SYSTEM_BY_APP] = false
            }
        }
        return shouldRestoreSystem
    }

    val studySessionsFlow: Flow<List<StudySessionRecord>> = context.securityDataStore.data.map { prefs ->
        val raw = prefs[KEY_STUDY_SESSIONS_JSON]
        if (raw.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching { json.decodeFromString<List<StudySessionRecord>>(raw) }.getOrDefault(emptyList())
        }
    }.distinctUntilChanged()

    val tapTimerStateFlow: Flow<TapTimerState> = context.securityDataStore.data.map { prefs ->
        decodeTapTimerState(prefs[KEY_TAP_TIMER_STATE_JSON])
    }.distinctUntilChanged()

    suspend fun toggleTapTimer(nowEpochMs: Long = System.currentTimeMillis()): TapTimerSegment? {
        var closedSegment: TapTimerSegment? = null
        context.securityDataStore.edit { prefs ->
            val current = decodeTapTimerState(prefs[KEY_TAP_TIMER_STATE_JSON])
            val (next, closed) = TapTimerEngine.onTap(current, nowEpochMs = nowEpochMs)
            closedSegment = closed
            if (next != current) {
                prefs[KEY_TAP_TIMER_STATE_JSON] = json.encodeToString(StoredTapTimerState.fromDomain(next))
            }
        }
        val completed = closedSegment
        if (completed != null && completed.type == TapTimerSegmentType.SESSION) {
            val mins = (completed.durationSeconds / 60L).toInt()
            if (mins >= 1) {
                recordStudySession("Tap Timer", mins, completed.endEpochMs)
            }
        }
        return completed
    }

    suspend fun endTapTimerDay(nowEpochMs: Long = System.currentTimeMillis()): TapTimerSegment? {
        var closedSegment: TapTimerSegment? = null
        context.securityDataStore.edit { prefs ->
            val current = decodeTapTimerState(prefs[KEY_TAP_TIMER_STATE_JSON])
            val (next, closed) = TapTimerEngine.endDay(current, nowEpochMs = nowEpochMs)
            closedSegment = closed
            if (next != current) {
                prefs[KEY_TAP_TIMER_STATE_JSON] = json.encodeToString(StoredTapTimerState.fromDomain(next))
            }
        }
        val completed = closedSegment
        if (completed != null && completed.type == TapTimerSegmentType.SESSION) {
            val mins = (completed.durationSeconds / 60L).toInt()
            if (mins >= 1) {
                recordStudySession("Tap Timer", mins, completed.endEpochMs)
            }
        }
        return completed
    }

    suspend fun deleteTapTimerSegment(segmentId: String) {
        context.securityDataStore.edit { prefs ->
            val current = decodeTapTimerState(prefs[KEY_TAP_TIMER_STATE_JSON])
            val next = TapTimerEngine.deleteSegment(current, segmentId)
            if (next != current) {
                prefs[KEY_TAP_TIMER_STATE_JSON] = json.encodeToString(StoredTapTimerState.fromDomain(next))
            }
        }
    }

    suspend fun clearTapTimerHistory() {
        context.securityDataStore.edit { prefs ->
            val current = decodeTapTimerState(prefs[KEY_TAP_TIMER_STATE_JSON])
            val next = TapTimerEngine.clearHistory(current)
            prefs[KEY_TAP_TIMER_STATE_JSON] = json.encodeToString(StoredTapTimerState.fromDomain(next))
        }
    }

    private fun decodeTapTimerState(raw: String?): TapTimerState {
        if (raw.isNullOrBlank()) return TapTimerState()
        return runCatching { json.decodeFromString<StoredTapTimerState>(raw).toDomain() }
            .getOrDefault(TapTimerState())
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

    suspend fun setYoutubeStudyOnlyEnabled(enabled: Boolean) {
        context.securityDataStore.edit { it[KEY_YOUTUBE_STUDY_ONLY] = enabled }
    }

    suspend fun setStoreLockEnabled(enabled: Boolean) {
        context.securityDataStore.edit { it[KEY_STORE_LOCK_ENABLED] = enabled }
    }

    suspend fun setVpnBypassGuardEnabled(enabled: Boolean) {
        context.securityDataStore.edit { it[KEY_VPN_BYPASS_GUARD_ENABLED] = enabled }
    }

    suspend fun setAutoDndEnabled(enabled: Boolean) {
        context.securityDataStore.edit { it[KEY_AUTO_DND_ENABLED] = enabled }
    }

    suspend fun setWebsiteAllowlistEnabled(enabled: Boolean) {
        context.securityDataStore.edit { it[KEY_WEBSITE_ALLOWLIST_ENABLED] = enabled }
    }

    suspend fun setAllowedWebsites(domains: Collection<String>) {
        val normalized = domains.map {
            it.trim().lowercase()
                .removePrefix("http://")
                .removePrefix("https://")
                .substringBefore("/")
                .substringBefore("?")
                .substringBefore("#")
                .substringAfterLast("@")
                .substringBefore(":")
                .removePrefix("www.")
                .removeSuffix(".")
        }.filter { it.isNotBlank() && it.contains(".") && !it.contains(" ") }.toSet()
        context.securityDataStore.edit {
            it[KEY_ALLOWED_WEBSITES_JSON] = json.encodeToString(normalized)
        }
    }

    suspend fun setBedtimeShield(enabled: Boolean, startMinute: Int, endMinute: Int) {
        context.securityDataStore.edit {
            it[KEY_BEDTIME_SHIELD_ENABLED] = enabled
            it[KEY_BEDTIME_START_MIN] = startMinute.coerceIn(0, 1439)
            it[KEY_BEDTIME_END_MIN] = endMinute.coerceIn(0, 1439)
        }
    }

    /**
     * Strictly extendable Hard Exam Lock: if already locked further in the future,
     * never shortens the lock date.
     */
    suspend fun startExamLock(days: Int, nowEpochMs: Long = System.currentTimeMillis()): Long {
        val safeDays = days.coerceIn(1, 60)
        val requestedUntil = nowEpochMs + safeDays * 24L * 60 * 60 * 1000
        var finalUntil = requestedUntil
        context.securityDataStore.edit { prefs ->
            val current = prefs[KEY_EXAM_LOCK_UNTIL_EPOCH] ?: 0L
            finalUntil = if (PolicyGuard.isExamLockActive(current, nowEpochMs)) {
                maxOf(current, requestedUntil)
            } else {
                requestedUntil
            }
            prefs[KEY_EXAM_LOCK_UNTIL_EPOCH] = finalUntil
            prefs[KEY_UNINSTALL_PROTECTION_ENABLED] = true
            prefs.remove(KEY_UNINSTALL_UNLOCK_UNTIL_EPOCH)
        }
        return finalUntil
    }

    suspend fun updatePomodoroState(state: PomodoroState) {
        val dto = StoredPomodoroState.fromDomain(state)
        context.securityDataStore.edit {
            it[KEY_POMODORO_STATE_JSON] = json.encodeToString(dto)
        }
    }

    suspend fun setZeroInternetEnabled(enabled: Boolean, nowEpochMs: Long = System.currentTimeMillis()) {
        context.securityDataStore.edit { prefs ->
            val current = decodeOfflineState(prefs[KEY_OFFLINE_STATE_JSON])
            val normalized = OfflineDownloadPolicy.normalize(current, OfflineDownloadPolicy.dayKey(nowEpochMs), nowEpochMs)
            val settled = if (!enabled && OfflineDownloadPolicy.isAllowanceWindowActive(normalized, nowEpochMs)) {
                OfflineDownloadPolicy.stopAllowanceWindow(normalized, OfflineDownloadPolicy.dayKey(nowEpochMs), nowEpochMs)
            } else {
                normalized
            }
            val next = settled.copy(zeroInternetEnabled = enabled)
            prefs[KEY_OFFLINE_STATE_JSON] = json.encodeToString(StoredOfflineDownloadState.fromDomain(next))
        }
    }

    suspend fun setOfflineDailyAllowanceMinutes(minutes: Int, nowEpochMs: Long = System.currentTimeMillis()) {
        val safe = minutes.coerceIn(
            OfflineDownloadPolicy.MIN_DAILY_ALLOWANCE_MIN,
            OfflineDownloadPolicy.MAX_DAILY_ALLOWANCE_MIN
        )
        context.securityDataStore.edit { prefs ->
            val current = decodeOfflineState(prefs[KEY_OFFLINE_STATE_JSON])
            val normalized = OfflineDownloadPolicy.normalize(current, OfflineDownloadPolicy.dayKey(nowEpochMs), nowEpochMs)
            val next = normalized.copy(dailyAllowanceMinutes = safe)
            prefs[KEY_OFFLINE_STATE_JSON] = json.encodeToString(StoredOfflineDownloadState.fromDomain(next))
        }
    }

    suspend fun startOfflineDownloadWindow(requestedMinutes: Int, nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        var started = false
        context.securityDataStore.edit { prefs ->
            val current = decodeOfflineState(prefs[KEY_OFFLINE_STATE_JSON])
            val next = OfflineDownloadPolicy.startAllowanceWindow(
                state = current,
                requestedMinutes = requestedMinutes,
                todayKey = OfflineDownloadPolicy.dayKey(nowEpochMs),
                nowEpochMs = nowEpochMs
            )
            if (next != null) {
                prefs[KEY_OFFLINE_STATE_JSON] = json.encodeToString(StoredOfflineDownloadState.fromDomain(next))
                started = true
            }
        }
        return started
    }

    suspend fun stopOfflineDownloadWindow(nowEpochMs: Long = System.currentTimeMillis()) {
        context.securityDataStore.edit { prefs ->
            val current = decodeOfflineState(prefs[KEY_OFFLINE_STATE_JSON])
            val next = OfflineDownloadPolicy.stopAllowanceWindow(
                state = current,
                todayKey = OfflineDownloadPolicy.dayKey(nowEpochMs),
                nowEpochMs = nowEpochMs
            )
            prefs[KEY_OFFLINE_STATE_JSON] = json.encodeToString(StoredOfflineDownloadState.fromDomain(next))
        }
    }

    suspend fun syncOfflineStateIfDue(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        var changed = false
        context.securityDataStore.edit { prefs ->
            val current = decodeOfflineState(prefs[KEY_OFFLINE_STATE_JSON])
            val next = OfflineDownloadPolicy.normalize(current, OfflineDownloadPolicy.dayKey(nowEpochMs), nowEpochMs)
            if (next != current) {
                prefs[KEY_OFFLINE_STATE_JSON] = json.encodeToString(StoredOfflineDownloadState.fromDomain(next))
                changed = true
            }
        }
        return changed
    }

    suspend fun startMockTest(
        examLabel: String,
        durationMinutes: Int,
        forceOffline: Boolean = true,
        strictDnd: Boolean = true,
        allowCalculator: Boolean = false,
        noBypass: Boolean = false,
        nowEpochMs: Long = System.currentTimeMillis()
    ): MockTestState {
        val started = MockTestEngine.startMock(
            examLabel = examLabel,
            durationMinutes = durationMinutes,
            forceOffline = forceOffline,
            strictDnd = strictDnd,
            allowCalculator = allowCalculator,
            noBypass = noBypass,
            nowEpochMs = nowEpochMs
        )
        context.securityDataStore.edit { prefs ->
            prefs[KEY_MOCK_TEST_STATE_JSON] = json.encodeToString(StoredMockTestState.fromDomain(started))
        }
        return started
    }

    suspend fun startZenMode2h(nowEpochMs: Long = System.currentTimeMillis()): MockTestState =
        startMockTest(
            examLabel = MockTestEngine.ZEN_MODE_LABEL,
            durationMinutes = MockTestEngine.ZEN_MODE_DURATION_MIN,
            forceOffline = true,
            strictDnd = true,
            allowCalculator = false,
            noBypass = true,
            nowEpochMs = nowEpochMs
        )

    suspend fun recordMockExitAttempt() {
        context.securityDataStore.edit { prefs ->
            val current = decodeMockTestState(prefs[KEY_MOCK_TEST_STATE_JSON])
            val next = MockTestEngine.recordExitAttempt(current)
            if (next != current) {
                prefs[KEY_MOCK_TEST_STATE_JSON] = json.encodeToString(StoredMockTestState.fromDomain(next))
            }
        }
    }

    suspend fun finishMockTest(recordMinutes: Boolean = true, nowEpochMs: Long = System.currentTimeMillis()): Int {
        var recordedMinutes = 0
        var examLabel = "Mock Test"
        var wasNoBypass = false
        var blockedEarlyExit = false
        context.securityDataStore.edit { prefs ->
            val current = decodeMockTestState(prefs[KEY_MOCK_TEST_STATE_JSON])
            // Strict Zen Mode refuses early finish until the full 2 hours expire.
            if (current.noBypass && MockTestEngine.isRunning(current, nowEpochMs)) {
                blockedEarlyExit = true
                return@edit
            }
            examLabel = current.examLabel
            wasNoBypass = current.noBypass
            if (recordMinutes && current.active) {
                recordedMinutes = MockTestEngine.elapsedMinutes(current, nowEpochMs)
            }
            val cleared = MockTestState(
                active = false,
                examLabel = current.examLabel,
                durationMinutes = current.durationMinutes,
                forceOffline = current.forceOffline,
                strictDnd = current.strictDnd,
                allowCalculator = current.allowCalculator,
                noBypass = current.noBypass,
                exitAttempts = current.exitAttempts
            )
            prefs[KEY_MOCK_TEST_STATE_JSON] = json.encodeToString(StoredMockTestState.fromDomain(cleared))
        }
        if (blockedEarlyExit) return -1
        if (recordMinutes && recordedMinutes >= 1) {
            val sessionName = if (wasNoBypass) MockTestEngine.ZEN_MODE_LABEL else "Mock Test · $examLabel"
            recordStudySession(sessionName, recordedMinutes, nowEpochMs)
        }
        return recordedMinutes
    }

    suspend fun completeMockTestIfDue(nowEpochMs: Long = System.currentTimeMillis()): Pair<Boolean, Int?> {
        var completed = false
        var mins: Int? = null
        var examLabel = "Mock Test"
        var wasNoBypass = false
        context.securityDataStore.edit { prefs ->
            val current = decodeMockTestState(prefs[KEY_MOCK_TEST_STATE_JSON])
            examLabel = current.examLabel
            wasNoBypass = current.noBypass
            val (next, doneMins) = MockTestEngine.completeIfDue(current, nowEpochMs)
            if (next != current) {
                prefs[KEY_MOCK_TEST_STATE_JSON] = json.encodeToString(StoredMockTestState.fromDomain(next))
                completed = true
                mins = doneMins
            }
        }
        val doneMins = mins
        if (completed && doneMins != null && doneMins >= 1) {
            val sessionName = if (wasNoBypass) MockTestEngine.ZEN_MODE_LABEL else "Mock Test · $examLabel"
            recordStudySession(sessionName, doneMins, nowEpochMs)
        }
        return completed to mins
    }

    private fun decodeOfflineState(raw: String?): OfflineDownloadState {
        if (raw.isNullOrBlank()) return OfflineDownloadState()
        return runCatching { json.decodeFromString<StoredOfflineDownloadState>(raw).toDomain() }
            .getOrDefault(OfflineDownloadState())
    }

    private fun decodeMockTestState(raw: String?): MockTestState {
        if (raw.isNullOrBlank()) return MockTestState()
        return runCatching { json.decodeFromString<StoredMockTestState>(raw).toDomain() }
            .getOrDefault(MockTestState())
    }

    suspend fun recordStudySession(
        subject: String,
        minutes: Int,
        endedAtEpochMs: Long = System.currentTimeMillis()
    ) {
        val safeMinutes = minutes.coerceIn(1, 360)
        val safeSubject = subject.trim().ifBlank { "General Study" }
        context.securityDataStore.edit { prefs ->
            val current = prefs[KEY_STUDY_SESSIONS_JSON]
                ?.let { runCatching { json.decodeFromString<List<StudySessionRecord>>(it) }.getOrNull() }
                ?.toMutableList()
                ?: mutableListOf()
            current.add(StudySessionRecord(safeSubject, safeMinutes, endedAtEpochMs))
            val trimmed = if (current.size > 200) current.takeLast(200) else current
            prefs[KEY_STUDY_SESSIONS_JSON] = json.encodeToString(trimmed)
        }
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

    suspend fun setDailyLaunchLimit(packageName: String, launchesPerDay: Int?) {
        context.securityDataStore.edit { prefs ->
            val current = prefs[KEY_DAILY_LAUNCH_LIMITS_JSON]
                ?.let { runCatching { json.decodeFromString<Map<String, Int>>(it) }.getOrNull() }
                ?.toMutableMap()
                ?: mutableMapOf()
            if (launchesPerDay == null || launchesPerDay <= 0) {
                current.remove(packageName)
            } else {
                current[packageName] = launchesPerDay.coerceIn(1, 100)
            }
            prefs[KEY_DAILY_LAUNCH_LIMITS_JSON] = json.encodeToString(current)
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

    val studentLauncherPrefsFlow: Flow<StudentLauncherPrefs> = context.securityDataStore.data.map { prefs ->
        val rawPins = prefs[KEY_LAUNCHER_PINNED_JSON]
        val pins = if (rawPins.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching { json.decodeFromString<List<String>>(rawPins) }.getOrDefault(emptyList())
        }
        StudentLauncherPrefs(
            pinnedPackages = pins,
            hideBlockedInDrawer = prefs[KEY_LAUNCHER_HIDE_BLOCKED] ?: true,
            examName = prefs[KEY_LAUNCHER_EXAM_NAME].orEmpty(),
            examDateIso = prefs[KEY_LAUNCHER_EXAM_DATE_ISO].orEmpty(),
            dailyStudyGoal = prefs[KEY_LAUNCHER_DAILY_GOAL].orEmpty(),
            launcherStyle = prefs[KEY_LAUNCHER_STYLE] ?: "IOS",
            darkWallpaper = prefs[KEY_LAUNCHER_DARK_WALLPAPER] ?: false,
            monochromeIcons = prefs[KEY_LAUNCHER_MONOCHROME_ICONS] ?: true
        )
    }

    suspend fun setLauncherPinnedPackages(packages: List<String>) {
        val clean = packages.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(8)
        context.securityDataStore.edit { prefs ->
            prefs[KEY_LAUNCHER_PINNED_JSON] = json.encodeToString(clean)
        }
    }

    suspend fun setLauncherHideBlocked(hide: Boolean) {
        context.securityDataStore.edit { it[KEY_LAUNCHER_HIDE_BLOCKED] = hide }
    }

    suspend fun setLauncherStyle(style: String) {
        val normalized = if (style == "TEXT_MINIMAL") "TEXT_MINIMAL" else "IOS"
        context.securityDataStore.edit { it[KEY_LAUNCHER_STYLE] = normalized }
    }

    suspend fun setLauncherDarkWallpaper(dark: Boolean) {
        context.securityDataStore.edit { it[KEY_LAUNCHER_DARK_WALLPAPER] = dark }
    }

    suspend fun setLauncherMonochromeIcons(monochrome: Boolean) {
        val now = System.currentTimeMillis()
        context.securityDataStore.edit { prefs ->
            val lockUntil = prefs[KEY_GRAYSCALE_LOCK_UNTIL_EPOCH] ?: 0L
            if (GrayscaleHelper.isLocked(lockUntil, now) && !monochrome) {
                return@edit
            }
            prefs[KEY_LAUNCHER_MONOCHROME_ICONS] = monochrome
        }
    }

    suspend fun setLauncherExamGoal(examName: String, examDateIso: String) {
        context.securityDataStore.edit {
            it[KEY_LAUNCHER_EXAM_NAME] = examName.trim().take(40)
            it[KEY_LAUNCHER_EXAM_DATE_ISO] = examDateIso.trim().take(16)
        }
    }

    suspend fun setLauncherDailyGoal(goal: String) {
        context.securityDataStore.edit {
            it[KEY_LAUNCHER_DAILY_GOAL] = goal.trim().take(80)
        }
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
    }.distinctUntilChanged()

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
        const val DEFAULT_BEDTIME_START_MIN = 22 * 60 + 30 // 22:30
        const val DEFAULT_BEDTIME_END_MIN = 6 * 60 + 30 // 06:30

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
