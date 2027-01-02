package com.focuslock.presentation.viewmodel

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuslock.data.repository.SettingsRepository
import com.focuslock.domain.model.Settings
import com.focuslock.receiver.DeviceAdminReceiver
import com.focuslock.service.blocking.BlockingStateStore
import com.focuslock.service.location.LocationStateRefresher
import com.focuslock.service.security.FocusModePrefs
import com.focuslock.service.security.PinHasher
import com.focuslock.service.security.PolicyGuard
import com.focuslock.service.security.SecurityStateStore
import com.focuslock.service.security.StudentLauncherPrefs
import com.focuslock.service.security.UninstallProtectionState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val blockingStateStore: BlockingStateStore,
    private val locationStateRefresher: LocationStateRefresher,
    private val securityStateStore: SecurityStateStore
) : ViewModel() {

    /** Live count of rules whose trigger and schedule are active. */
    val activeRuleCount = blockingStateStore.activeRuleCount

    /** Live remaining minutes in Quick Focus session (0 if inactive). */
    val quickFocusRemainingMin = blockingStateStore.quickFocusRemainingMin

    /** Live anti-distraction feature toggles & daily usage limits. */
    val focusModePrefs: StateFlow<FocusModePrefs> =
        securityStateStore.focusModePrefsFlow
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FocusModePrefs())

    /** Live Student Launcher settings (pinned apps, drawer hiding, exam countdown). */
    val studentLauncherPrefs: StateFlow<StudentLauncherPrefs> =
        securityStateStore.studentLauncherPrefsFlow
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StudentLauncherPrefs())

    fun setLauncherHideBlocked(hide: Boolean) {
        viewModelScope.launch {
            if (!hide) {
                val settings = settingsRepository.getSettingsSync()
                if (blockingStateStore.isStudyOrFocusActive() || !PolicyGuard.canModifySettings(settings)) {
                    _message.value = "Blocked apps stay hidden during active focus rules and outside your unlock window (${settings.getUnlockWindowDisplay()})."
                    return@launch
                }
            }
            securityStateStore.setLauncherHideBlocked(hide)
            _message.value = if (hide) "Distracting apps hidden in Student Launcher." else "Blocked apps shown as locked in Student Launcher."
        }
    }

    /** Live uninstall protection state (ON/OFF + once-per-month unlock quota). */
    val uninstallProtection: StateFlow<UninstallProtectionState> =
        securityStateStore.uninstallProtectionStateFlow
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UninstallProtectionState())

    fun setShortFormBlockerEnabled(enabled: Boolean) {
        viewModelScope.launch {
            securityStateStore.setShortFormBlockerEnabled(enabled)
            _message.value = if (enabled) "Reels & Shorts blocker enabled." else "Reels & Shorts blocker paused."
        }
    }

    fun setNotificationShieldEnabled(enabled: Boolean) {
        viewModelScope.launch {
            securityStateStore.setNotificationShieldEnabled(enabled)
            _message.value = if (enabled) "Notification Shield enabled." else "Notification Shield paused."
        }
    }

    fun setMindfulPauseEnabled(enabled: Boolean) {
        viewModelScope.launch {
            securityStateStore.setMindfulPauseEnabled(enabled)
            _message.value = if (enabled) "Mindful breathing pause enabled." else "Mindful breathing pause paused."
        }
    }

    fun setDailyLimit(packageName: String, minutesPerDay: Int?) {
        viewModelScope.launch {
            securityStateStore.setDailyLimit(packageName, minutesPerDay)
            _message.value = if (minutesPerDay == null || minutesPerDay <= 0) {
                "Daily limit removed."
            } else {
                "Daily limit set to ${minutesPerDay}m/day."
            }
        }
    }

    fun setDailyLaunchLimit(packageName: String, launchesPerDay: Int?) {
        viewModelScope.launch {
            securityStateStore.setDailyLaunchLimit(packageName, launchesPerDay)
            _message.value = if (launchesPerDay == null || launchesPerDay <= 0) {
                "Daily open limit removed."
            } else {
                "Daily open limit set to $launchesPerDay opens/day."
            }
        }
    }

    fun setYoutubeStudyOnlyEnabled(enabled: Boolean) {
        viewModelScope.launch {
            securityStateStore.setYoutubeStudyOnlyEnabled(enabled)
            _message.value = if (enabled) "YouTube Study-Only ON (Home feed & Comments hidden)." else "YouTube Study-Only OFF."
        }
    }

    fun setStoreLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            if (!enabled && focusModePrefs.value.isExamLockActive()) {
                _message.value = "Locked during Hard Exam Lock."
                return@launch
            }
            securityStateStore.setStoreLockEnabled(enabled)
            _message.value = if (enabled) "Play Store / Galaxy Store lock ON." else "Store install lock OFF."
        }
    }

    fun setVpnBypassGuardEnabled(enabled: Boolean) {
        viewModelScope.launch {
            if (!enabled && focusModePrefs.value.isExamLockActive()) {
                _message.value = "Locked during Hard Exam Lock."
                return@launch
            }
            securityStateStore.setVpnBypassGuardEnabled(enabled)
            _message.value = if (enabled) "VPN & Private DNS bypass shield ON." else "VPN bypass shield OFF."
        }
    }

    fun toggleBlockedSettingsFeature(featureId: String, blocked: Boolean) {
        viewModelScope.launch {
            if (!blocked && focusModePrefs.value.isExamLockActive()) {
                _message.value = "Locked during Hard Exam Lock."
                return@launch
            }
            securityStateStore.toggleBlockedSettingsFeature(featureId, blocked)
            val title = com.focuslock.service.security.BlockableSettingsFeature.BY_ID[featureId]?.title ?: "Setting"
            _message.value = if (blocked) "$title blocked in Mobile Settings." else "$title allowed in Mobile Settings."
        }
    }

    fun applySettingsAntiBypassPreset() {
        viewModelScope.launch {
            val current = focusModePrefs.value.blockedSettingsFeatures
            val merged = current + com.focuslock.service.security.BlockableSettingsFeature.ANTI_BYPASS_PRESET_IDS
            securityStateStore.setBlockedSettingsFeatures(merged)
            _message.value = "Anti-bypass Settings preset applied (${merged.size} blocked)."
        }
    }

    fun clearBlockedSettingsFeatures() {
        viewModelScope.launch {
            if (focusModePrefs.value.isExamLockActive()) {
                _message.value = "Locked during Hard Exam Lock."
                return@launch
            }
            securityStateStore.setBlockedSettingsFeatures(emptySet())
            _message.value = "All Mobile Settings feature blocks cleared."
        }
    }

    fun setSettingsFeaturesOnlyDuringFocus(onlyDuringFocus: Boolean) {
        viewModelScope.launch {
            if (onlyDuringFocus && focusModePrefs.value.isExamLockActive()) {
                _message.value = "Locked during Hard Exam Lock."
                return@launch
            }
            securityStateStore.setSettingsFeaturesOnlyDuringFocus(onlyDuringFocus)
            _message.value = if (onlyDuringFocus) {
                "Selected Settings features blocked only during active focus/study."
            } else {
                "Selected Settings features blocked always."
            }
        }
    }

    fun setAutoDndEnabled(enabled: Boolean) {
        viewModelScope.launch {
            securityStateStore.setAutoDndEnabled(enabled)
            _message.value = if (enabled) "Auto DND synced with Study & Focus sessions." else "Auto DND OFF."
        }
    }

    fun setWebsiteAllowlistEnabled(enabled: Boolean) {
        viewModelScope.launch {
            securityStateStore.setWebsiteAllowlistEnabled(enabled)
            _message.value = if (enabled) "Study Website Allowlist ON." else "Study Website Allowlist OFF."
        }
    }

    fun setAllowedWebsites(rawCsv: String) {
        viewModelScope.launch {
            val domains = rawCsv.split(",", "\n", " ").map { it.trim() }.filter { it.isNotBlank() }
            securityStateStore.setAllowedWebsites(domains)
            _message.value = "Allowed study websites updated (${domains.size})."
        }
    }

    fun setBedtimeShield(enabled: Boolean, startMinute: Int, endMinute: Int) {
        viewModelScope.launch {
            securityStateStore.setBedtimeShield(enabled, startMinute, endMinute)
            blockingStateStore.refresh()
            _message.value = if (enabled) {
                "Bedtime Shield ON (${SecurityStateStore.formatMinute(startMinute)}–${SecurityStateStore.formatMinute(endMinute)})."
            } else {
                "Bedtime Shield OFF."
            }
        }
    }

    fun startExamLock(days: Int) {
        viewModelScope.launch {
            val until = securityStateStore.startExamLock(days)
            blockingStateStore.refresh()
            val label = java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.ENGLISH).format(java.util.Date(until))
            _message.value = "Hard Exam Lock active until $label. Cannot be shortened or uninstalled."
        }
    }

    fun startQuickFocus(minutes: Int) {
        viewModelScope.launch {
            securityStateStore.startQuickFocus(minutes)
            blockingStateStore.refresh()
            _message.value = "Deep Focus started for $minutes minutes."
        }
    }

    fun stopQuickFocus() {
        viewModelScope.launch {
            securityStateStore.stopQuickFocus()
            blockingStateStore.refresh()
            _message.value = "Deep Focus session ended."
        }
    }

    fun enableUninstallProtection() {
        viewModelScope.launch {
            securityStateStore.setUninstallProtectionEnabled(true)
            val current = securityStateStore.uninstallProtectionStateFlow.first()
            val msg = "Uninstall lock ON. Allowed only on ${current.allowedScheduleLabel()}."
            _uninstallMessage.value = msg
            _message.value = msg
        }
    }

    fun updateUninstallSchedule(dayOfWeek: Int, startMinute: Int, endMinute: Int) {
        viewModelScope.launch {
            val ok = securityStateStore.updateUninstallSchedule(dayOfWeek, startMinute, endMinute)
            val msg = if (ok) {
                val label = SecurityStateStore.formatUninstallSchedule(dayOfWeek, startMinute, endMinute)
                "Uninstall window set to $label."
            } else {
                val current = securityStateStore.uninstallProtectionStateFlow.first()
                "Locked. Change uninstall schedule only during ${current.allowedScheduleLabel()}."
            }
            _uninstallMessage.value = msg
            _message.value = msg
        }
    }

    fun requestMonthlyUninstallUnlock(context: Context) {
        viewModelScope.launch {
            if (focusModePrefs.value.isExamLockActive()) {
                val msg = "Blocked by Hard Exam Lock until your exam lock date ends."
                _uninstallMessage.value = msg
                _message.value = msg
                return@launch
            }
            val msg = when (val result = securityStateStore.grantMonthlyUninstallUnlock()) {
                SecurityStateStore.UninstallUnlockResult.Granted -> {
                    runCatching {
                        val dpm = context.getSystemService(DevicePolicyManager::class.java)
                        val component = ComponentName(context, DeviceAdminReceiver::class.java)
                        if (dpm?.isAdminActive(component) == true) {
                            dpm.removeActiveAdmin(component)
                        }
                    }
                    "Uninstall unlocked for 15 minutes (1/1 used this month)."
                }
                is SecurityStateStore.UninstallUnlockResult.OutsideFixedWindow -> {
                    "Uninstall allowed only on ${result.scheduleLabel}. Next: ${result.nextWindowLabel}."
                }
                is SecurityStateStore.UninstallUnlockResult.MonthlyLimitReached -> {
                    "Monthly pass already used. Next available on ${result.nextDateLabel}."
                }
            }
            _uninstallMessage.value = msg
            _message.value = msg
        }
    }

    fun refreshProtectionState() {
        blockingStateStore.refresh()
        locationStateRefresher.requestRefresh(freshFix = true)
    }

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _unlockWindowMessage = MutableStateFlow<String?>(null)
    val unlockWindowMessage: StateFlow<String?> = _unlockWindowMessage.asStateFlow()

    private val _uninstallMessage = MutableStateFlow<String?>(null)
    val uninstallMessage: StateFlow<String?> = _uninstallMessage.asStateFlow()

    private val _pinChallengePending = MutableStateFlow<(suspend () -> Unit)?>(null)
    val pinChallengePending: StateFlow<(suspend () -> Unit)?> = _pinChallengePending.asStateFlow()

    init {
        viewModelScope.launch { settingsRepository.ensureDefaults() }
    }

    val settings: StateFlow<Settings> = settingsRepository.getSettings()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Settings())

    fun updateUnlockWindow(startMinute: Int, endMinute: Int) {
        viewModelScope.launch {
            if (focusModePrefs.value.isExamLockActive()) {
                val msg = "Unlock window cannot be changed during Hard Exam Lock."
                _unlockWindowMessage.value = msg
                _message.value = msg
                return@launch
            }
            val current = settingsRepository.getSettingsSync()
            val hasActiveRules = blockingStateStore.snapshotRules().isNotEmpty()
            val allowedNow = PolicyGuard.canModifySettings(current) || !hasActiveRules
            if (allowedNow) {
                settingsRepository.updateUnlockWindow(startMinute, endMinute)
                val label = current.copy(
                    unlockWindowStartMinuteOfDay = startMinute,
                    unlockWindowEndMinuteOfDay = endMinute
                ).getUnlockWindowDisplay()
                val msg = "Unlock window updated to $label."
                _unlockWindowMessage.value = msg
                _message.value = msg
                return@launch
            }
            if (current.accountabilityPinHash != null) {
                _pinChallengePending.value = {
                    settingsRepository.updateUnlockWindow(startMinute, endMinute)
                    val msg = "Unlock window updated."
                    _unlockWindowMessage.value = msg
                    _message.value = msg
                }
                val msg = "Enter accountability PIN at the top to change the window outside ${current.getUnlockWindowDisplay()}."
                _unlockWindowMessage.value = msg
                _message.value = msg
                return@launch
            }
            val msg = "Locked. Changes allowed during ${current.getUnlockWindowDisplay()}."
            _unlockWindowMessage.value = msg
            _message.value = msg
        }
    }

    private suspend fun checkCanChange(action: suspend () -> Unit) {
        val current = settingsRepository.getSettingsSync()
        val hasActiveRules = blockingStateStore.snapshotRules().isNotEmpty()
        if (PolicyGuard.canModifySettings(current) || !hasActiveRules) {
            action()
            return@checkCanChange
        }
        val hash = current.accountabilityPinHash
        if (hash != null) {
            _pinChallengePending.value = { action() }
            _message.value = "Changes outside unlock window require accountability PIN."
            return@checkCanChange
        }
        _message.value = "Changes allowed only during ${current.getUnlockWindowDisplay()}."
    }

    fun updateAdultShield(enabled: Boolean) {
        _message.value = "Adult Content Shield is always ON and cannot be disabled."
    }

    fun updateNotifications(enabled: Boolean) {
        viewModelScope.launch {
            checkCanChange {
                val current = settingsRepository.getSettingsSync()
                settingsRepository.updateSettings(current.copy(notificationsEnabled = enabled))
            }
        }
    }

    fun setPin(pin: String) {
        viewModelScope.launch {
            val current = settingsRepository.getSettingsSync()
            // Adding a PIN for the first time strengthens protection, so allow it anytime.
            if (current.accountabilityPinHash == null) {
                actuallySetPin(pin)
                return@launch
            }
            if (!PolicyGuard.canModifySettings(current)) {
                _pinChallengePending.value = { actuallySetPin(pin) }
                _message.value = "Enter current PIN at the top to update your PIN outside ${current.getUnlockWindowDisplay()}."
                return@launch
            }
            _pinChallengePending.value = { actuallySetPin(pin) }
            _message.value = "Enter current PIN to confirm change."
        }
    }

    private suspend fun actuallySetPin(pin: String) {
        if (pin.length < 4) {
            _message.value = "PIN must be at least 4 digits."
            return
        }
        val hashed = withContext(Dispatchers.Default) { PinHasher.hash(pin) }
        settingsRepository.updatePinHash(hashed)
        _message.value = "Accountability PIN saved (hashed)."
    }

    fun confirmPinChallenge(pin: String) {
        viewModelScope.launch {
            val current = settingsRepository.getSettingsSync()
            val hash = current.accountabilityPinHash
            val matches = hash == null || withContext(Dispatchers.Default) { PinHasher.verify(pin, hash) }
            if (matches) {
                val action = _pinChallengePending.value
                _pinChallengePending.value = null
                action?.invoke()
            } else {
                _message.value = "Incorrect PIN."
            }
        }
    }

    fun dismissPinChallenge() { _pinChallengePending.value = null }

    fun clearPin() {
        viewModelScope.launch {
            if (focusModePrefs.value.isExamLockActive()) {
                _message.value = "PIN cannot be cleared during Hard Exam Lock."
                return@launch
            }
            val current = settingsRepository.getSettingsSync()
            if (!PolicyGuard.canModifySettings(current)) {
                _message.value = "PIN can only be cleared during ${current.getUnlockWindowDisplay()}."
                return@launch
            }
            settingsRepository.updatePinHash(null)
            _message.value = "PIN cleared."
        }
    }

    fun clearMessage() { _message.value = null }
}
