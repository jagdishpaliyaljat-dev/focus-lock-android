package com.focuslock.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuslock.data.repository.BlockLogRepository
import com.focuslock.data.repository.SettingsRepository
import com.focuslock.domain.model.BlockLog
import com.focuslock.domain.model.BlockType
import com.focuslock.service.security.SecurityStateStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class EmergencyUiState(
    val remaining: Int = 2,
    val reason: String = "",
    val secondsLeft: Int = 600,
    val started: Boolean = false,
    val confirmed: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class EmergencyUnlockViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val blockLogRepository: BlockLogRepository,
    private val securityStateStore: SecurityStateStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(EmergencyUiState())
    val uiState: StateFlow<EmergencyUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepository.resetEmergencyUnlockCountIfNewMonth()
            val settings = settingsRepository.getSettingsSync()
            val remaining = (2 - settings.emergencyUnlocksUsedThisMonth).coerceAtLeast(0)
            _uiState.value = _uiState.value.copy(remaining = remaining)
        }
    }

    fun updateReason(value: String) { _uiState.value = _uiState.value.copy(reason = value) }

    fun start() {
        val s = _uiState.value
        if (s.reason.isBlank()) { _uiState.value = s.copy(error = "Reason is required."); return }
        if (s.remaining <= 0) { _uiState.value = s.copy(error = "Monthly emergency unlock limit reached (2/2)."); return }
        _uiState.value = s.copy(started = true, error = null, secondsLeft = 600)
    }

    fun tick() {
        val s = _uiState.value
        if (s.started && s.secondsLeft > 0) _uiState.value = s.copy(secondsLeft = s.secondsLeft - 1)
    }

    fun confirm(onUnlocked: () -> Unit) {
        val s = _uiState.value
        if (!s.started || s.secondsLeft > 0 || s.confirmed) return
        if (s.reason.isBlank()) { _uiState.value = s.copy(error = "Reason is required."); return }
        viewModelScope.launch {
            val settings = settingsRepository.getSettingsSync()
            val remaining = (2 - settings.emergencyUnlocksUsedThisMonth).coerceAtLeast(0)
            if (remaining <= 0) {
                _uiState.value = s.copy(error = "Monthly emergency unlock limit reached (2/2).")
                return@launch
            }
            settingsRepository.incrementEmergencyUnlockCount()
            blockLogRepository.logBlock(
                BlockLog(
                    ruleId = null,
                    type = BlockType.APP_LAUNCH, // generic; could add EMERGENCY_UNLOCK type
                    targetPackage = null,
                    targetDomain = null,
                    wasEmergencyUnlock = true,
                    emergencyReason = s.reason.trim()
                )
            )
            // Grant a temporary 15-minute bypass window (trusted elapsedRealtime clock).
            securityStateStore.grantEmergencyUnlock(durationMs = 15 * 60_000L)
            _uiState.value = _uiState.value.copy(confirmed = true, remaining = (remaining - 1).coerceAtLeast(0))
            onUnlocked()
        }
    }
}
