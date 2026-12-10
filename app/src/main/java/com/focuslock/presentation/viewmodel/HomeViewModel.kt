package com.focuslock.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuslock.data.repository.BlockLogRepository
import com.focuslock.data.repository.RuleRepository
import com.focuslock.data.repository.SettingsRepository
import com.focuslock.domain.model.Rule
import com.focuslock.domain.model.Settings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.util.Calendar
import javax.inject.Inject

data class HomeUiState(
    val isLoading: Boolean = true,
    val activeRules: List<Rule> = emptyList(),
    val settings: Settings = Settings(),
    val streakDays: Int = 0,
    val nextUnlockCountdown: String = "--:--",
    val isFocusActive: Boolean = false
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    ruleRepository: RuleRepository,
    settingsRepository: SettingsRepository,
    blockLogRepository: BlockLogRepository
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = combine(
        ruleRepository.getEnabledRules(),
        settingsRepository.getSettings(),
        blockLogRepository.getDailyCounts(30)
    ) { rules, settings, dailyCounts ->
        val activeNow = rules.filter { it.schedule.isActiveNow() }
        val streak = computeStreak(dailyCounts.map { it.day })
        HomeUiState(
            isLoading = false,
            activeRules = rules,
            settings = settings,
            streakDays = streak,
            nextUnlockCountdown = computeNextUnlockCountdown(settings),
            isFocusActive = activeNow.isNotEmpty()
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeUiState()
    )

    private fun computeNextUnlockCountdown(settings: Settings): String {
        val now = Calendar.getInstance()
        val currentMinute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val start = settings.unlockWindowStartMinuteOfDay
        val diffMinutes = if (currentMinute <= start) start - currentMinute else (24 * 60 - currentMinute) + start
        val hours = diffMinutes / 60
        val minutes = diffMinutes % 60
        return String.format("%02dh %02dm", hours, minutes)
    }

    private fun computeStreak(daysWithData: List<String>): Int {
        if (daysWithData.isEmpty()) return 0
        val set = daysWithData.toSet()
        var streak = 0
        var cursor = LocalDate.now()
        if (!set.contains(cursor.toString())) cursor = cursor.minusDays(1)
        while (set.contains(cursor.toString())) { streak++; cursor = cursor.minusDays(1) }
        return streak
    }
}
