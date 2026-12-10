package com.focuslock.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuslock.data.repository.BlockLogRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject

data class InsightsUiState(
    val isLoading: Boolean = true,
    val blockedToday: Int = 0,
    val blockedThisWeek: Int = 0,
    val streakDays: Int = 0,
    val timeSavedMinutes: Int = 0,
    val dailyCounts: List<Pair<String, Int>> = emptyList(), // day -> count
    val pomodoroRunning: Boolean = false,
    val pomodoroSecondsLeft: Int = 25 * 60,
    val pomodoroMode: String = "Focus"
)

@HiltViewModel
class InsightsViewModel @Inject constructor(
    private val blockLogRepository: BlockLogRepository
) : ViewModel() {

    private val pomodoroRunning = MutableStateFlow(false)
    private val pomodoroSecondsLeft = MutableStateFlow(25 * 60)
    private val pomodoroMode = MutableStateFlow("Focus")

    val uiState: StateFlow<InsightsUiState> = combine(
        blockLogRepository.getDailyCounts(30),
        pomodoroRunning,
        pomodoroSecondsLeft,
        pomodoroMode
    ) { counts, running, seconds, mode ->
        val today = LocalDate.now().toString()
        val todayCount = counts.firstOrNull { it.day == today }?.count ?: 0
        val weekCount = counts.takeLast(7).sumOf { it.count }
        val streak = computeStreak(counts.map { it.day })
        val total = counts.sumOf { it.count }
        InsightsUiState(
            isLoading = false,
            blockedToday = todayCount,
            blockedThisWeek = weekCount,
            streakDays = streak,
            timeSavedMinutes = total * 3, // estimate: 3 min saved per blocked attempt
            dailyCounts = counts.map { it.day to it.count }.takeLast(14),
            pomodoroRunning = running,
            pomodoroSecondsLeft = seconds,
            pomodoroMode = mode
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), InsightsUiState())

    private fun computeStreak(daysWithData: List<String>): Int {
        if (daysWithData.isEmpty()) return 0
        val set = daysWithData.toSet()
        var streak = 0
        var cursor = LocalDate.now()
        // allow today to be missing if yesterday exists
        if (!set.contains(cursor.toString())) {
            cursor = cursor.minusDays(1)
        }
        while (set.contains(cursor.toString())) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    fun togglePomodoro() { pomodoroRunning.value = !pomodoroRunning.value }

    fun resetPomodoro() {
        pomodoroRunning.value = false
        pomodoroMode.value = "Focus"
        pomodoroSecondsLeft.value = 25 * 60
    }

    fun tickPomodoro() {
        if (!pomodoroRunning.value) return
        val next = pomodoroSecondsLeft.value - 1
        if (next <= 0) {
            pomodoroRunning.value = false
            if (pomodoroMode.value == "Focus") {
                pomodoroMode.value = "Break"
                pomodoroSecondsLeft.value = 5 * 60
            } else {
                pomodoroMode.value = "Focus"
                pomodoroSecondsLeft.value = 25 * 60
            }
        } else {
            pomodoroSecondsLeft.value = next
        }
    }
}
