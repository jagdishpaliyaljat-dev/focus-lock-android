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
import com.focuslock.service.security.UninstallProtectionState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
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
            val current = uninstallProtection.value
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
                val current = uninstallProtection.value
                "Locked. Change uninstall schedule only during ${current.allowedScheduleLabel()}."
            }
            _uninstallMessage.value = msg
            _message.value = msg
        }
    }

    fun requestMonthlyUninstallUnlock(context: Context) {
        viewModelScope.launch {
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

    private fun actuallySetPin(pin: String) {
        viewModelScope.launch {
            if (pin.length < 4) { _message.value = "PIN must be at least 4 digits."; return@launch }
            settingsRepository.updatePinHash(PinHasher.hash(pin))
            _message.value = "Accountability PIN saved (hashed)."
        }
    }

    fun confirmPinChallenge(pin: String) {
        viewModelScope.launch {
            val current = settingsRepository.getSettingsSync()
            val hash = current.accountabilityPinHash
            if (hash == null || PinHasher.verify(pin, hash)) {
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
