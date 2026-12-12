package com.focuslock.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuslock.data.repository.SettingsRepository
import com.focuslock.domain.model.Settings
import com.focuslock.service.blocking.BlockingStateStore
import com.focuslock.service.location.LocationStateRefresher
import com.focuslock.service.security.PinHasher
import com.focuslock.service.security.PolicyGuard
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
    private val locationStateRefresher: LocationStateRefresher
) : ViewModel() {

    /** Live count of rules whose location trigger and schedule are active. */
    val activeRuleCount = blockingStateStore.activeRuleCount

    fun refreshProtectionState() {
        blockingStateStore.refresh()
        locationStateRefresher.requestRefresh(freshFix = true)
    }

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _pinChallengePending = MutableStateFlow<(suspend () -> Unit)?>(null)
    val pinChallengePending: StateFlow<(suspend () -> Unit)?> = _pinChallengePending.asStateFlow()

    init {
        viewModelScope.launch { settingsRepository.ensureDefaults() }
    }

    val settings: StateFlow<Settings> = settingsRepository.getSettings()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Settings())

    fun updateUnlockWindow(startMinute: Int, endMinute: Int) {
        viewModelScope.launch {
            checkCanChange {
                settingsRepository.updateUnlockWindow(startMinute, endMinute)
                _message.value = "Unlock window updated."
            }
        }
    }

    private suspend fun checkCanChange(action: suspend () -> Unit) {
        val current = settingsRepository.getSettingsSync()
        if (PolicyGuard.canModifySettings(current)) {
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
        // Spec: Adult shield is always ON.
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
            if (!PolicyGuard.canModifySettings(current)) {
                _message.value = "PIN can only be changed during ${current.getUnlockWindowDisplay()}."
                return@launch
            }
            if (current.accountabilityPinHash != null) {
                _pinChallengePending.value = { actuallySetPin(pin) }
                _message.value = "Enter current PIN to confirm change."
                return@launch
            }
            actuallySetPin(pin)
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
                _message.value = "PIN can only be changed during ${current.getUnlockWindowDisplay()}."
                return@launch
            }
            settingsRepository.updatePinHash(null)
            _message.value = "PIN cleared."
        }
    }

    fun clearMessage() { _message.value = null }
}
