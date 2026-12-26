package com.focuslock.presentation.viewmodel

import android.os.SystemClock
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
    val usedToday: Boolean = false,
    val reason: String = "",
    val challengePhrase: String = EmergencyUnlockViewModel.CHALLENGE_PHRASE,
    val typedChallenge: String = "",
    val secondsLeft: Int = EmergencyUnlockViewModel.WAIT_SECONDS,
    val started: Boolean = false,
    val confirmed: Boolean = false,
    val error: String? = null
) {
    val challengeMatches: Boolean
        get() = typedChallenge.trim().equals(challengePhrase, ignoreCase = false)
}

@HiltViewModel
class EmergencyUnlockViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val blockLogRepository: BlockLogRepository,
    private val securityStateStore: SecurityStateStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(EmergencyUiState())
    val uiState: StateFlow<EmergencyUiState> = _uiState.asStateFlow()

    @Volatile private var waitEndsAtElapsed: Long = 0L

    init {
        viewModelScope.launch {
            settingsRepository.resetEmergencyUnlockCountIfNewMonth()
            val settings = settingsRepository.getSettingsSync()
            val remaining = (MAX_PER_MONTH - settings.emergencyUnlocksUsedThisMonth).coerceAtLeast(0)
            val canToday = securityStateStore.canUseEmergencyUnlockToday()
            _uiState.value = _uiState.value.copy(
                remaining = remaining,
                usedToday = !canToday
            )
        }
    }

    fun updateReason(value: String) { _uiState.value = _uiState.value.copy(reason = value, error = null) }
    fun updateTypedChallenge(value: String) { _uiState.value = _uiState.value.copy(typedChallenge = value, error = null) }

    fun start() {
        val s = _uiState.value
        when {
            s.reason.trim().length < 10 -> {
                _uiState.value = s.copy(error = "Write a clear reason (at least 10 characters).")
                return
            }
            !s.challengeMatches -> {
                _uiState.value = s.copy(error = "Type the commitment phrase exactly to continue.")
                return
            }
            s.usedToday -> {
                _uiState.value = s.copy(error = "Daily emergency unlock limit reached (1/day).")
                return
            }
            s.remaining <= 0 -> {
                _uiState.value = s.copy(error = "Monthly emergency unlock limit reached ($MAX_PER_MONTH/$MAX_PER_MONTH).")
                return
            }
        }
        waitEndsAtElapsed = SystemClock.elapsedRealtime() + WAIT_SECONDS * 1000L
        _uiState.value = s.copy(started = true, error = null, secondsLeft = WAIT_SECONDS)
    }

    /** Computes remaining seconds from monotonic elapsedRealtime so wall-clock edits can't cheat it. */
    fun tick() {
        val s = _uiState.value
        if (!s.started || s.confirmed) return
        val left = ((waitEndsAtElapsed - SystemClock.elapsedRealtime() + 999L) / 1000L)
            .toInt()
            .coerceIn(0, WAIT_SECONDS)
        if (left != s.secondsLeft) {
            _uiState.value = s.copy(secondsLeft = left)
        }
    }

    fun confirm(onUnlocked: () -> Unit) {
        val s = _uiState.value
        val leftMs = waitEndsAtElapsed - SystemClock.elapsedRealtime()
        if (!s.started || leftMs > 0L || s.confirmed) return
        if (s.reason.isBlank() || !s.challengeMatches) {
            _uiState.value = s.copy(error = "Reason and exact commitment phrase are required.")
            return
        }
        viewModelScope.launch {
            if (!securityStateStore.canUseEmergencyUnlockToday()) {
                _uiState.value = s.copy(usedToday = true, error = "Daily emergency unlock limit reached (1/day).")
                return@launch
            }
            val settings = settingsRepository.getSettingsSync()
            val remaining = (MAX_PER_MONTH - settings.emergencyUnlocksUsedThisMonth).coerceAtLeast(0)
            if (remaining <= 0) {
                _uiState.value = s.copy(error = "Monthly emergency unlock limit reached ($MAX_PER_MONTH/$MAX_PER_MONTH).")
                return@launch
            }
            settingsRepository.incrementEmergencyUnlockCount()
            blockLogRepository.logBlock(
                BlockLog(
                    ruleId = null,
                    type = BlockType.EMERGENCY_UNLOCK,
                    targetPackage = null,
                    targetDomain = null,
                    wasEmergencyUnlock = true,
                    emergencyReason = s.reason.trim()
                )
            )
            securityStateStore.grantEmergencyUnlock(durationMs = 15 * 60_000L)
            _uiState.value = _uiState.value.copy(
                confirmed = true,
                usedToday = true,
                remaining = (remaining - 1).coerceAtLeast(0)
            )
            onUnlocked()
        }
    }

    companion object {
        const val MAX_PER_MONTH = 2
        const val WAIT_SECONDS = 600 // 10 minutes
        const val CHALLENGE_PHRASE = "I choose to break my focus commitment right now"
    }
}
