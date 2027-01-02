package com.focuslock.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuslock.data.repository.BlockLogRepository
import com.focuslock.data.repository.RuleRepository
import com.focuslock.data.repository.SettingsRepository
import com.focuslock.domain.model.Rule
import com.focuslock.domain.model.Settings
import com.focuslock.domain.model.StudyPresets
import com.focuslock.service.blocking.BlockingStateStore
import com.focuslock.service.security.SecurityStateStore
import com.focuslock.service.study.PomodoroEngine
import com.focuslock.service.study.PomodoroPhase
import com.focuslock.service.study.PomodoroState
import com.focuslock.service.study.TapTimerState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Calendar
import javax.inject.Inject

data class HomeUiState(
    val isLoading: Boolean = true,
    val activeRules: List<Rule> = emptyList(),
    val locationActiveIds: Set<String> = emptySet(),
    val settings: Settings = Settings(),
    val streakDays: Int = 0,
    val nextUnlockCountdown: String = "--:--",
    val isFocusActive: Boolean = false,
    val activeRuleCount: Int = 0,
    val quickFocusRemainingMin: Int = 0,
    val quickFocusMinutes: Int = 25,
    val pomodoroState: PomodoroState = PomodoroState(),
    val tapTimerState: TapTimerState = TapTimerState(),
    val examLockActive: Boolean = false,
    val bedtimeShieldEnabled: Boolean = false
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val ruleRepository: RuleRepository,
    settingsRepository: SettingsRepository,
    blockLogRepository: BlockLogRepository,
    private val blockingStateStore: BlockingStateStore,
    private val securityStateStore: SecurityStateStore
) : ViewModel() {

    private val liveStatusFlow = combine(
        blockingStateStore.activeRuleCount,
        blockingStateStore.locationActiveRuleIdsFlow,
        blockingStateStore.quickFocusRemainingMin,
        securityStateStore.focusModePrefsFlow,
        securityStateStore.tapTimerStateFlow
    ) { activeCount, locationIds, quickRemaining, prefs, tapTimer ->
        LiveStatus(activeCount, locationIds, quickRemaining, prefs, tapTimer)
    }

    private data class LiveStatus(
        val activeCount: Int,
        val locationIds: Set<String>,
        val quickRemaining: Int,
        val prefs: com.focuslock.service.security.FocusModePrefs,
        val tapTimer: TapTimerState
    )

    val uiState: StateFlow<HomeUiState> = combine(
        ruleRepository.getEnabledRules(),
        settingsRepository.getSettings(),
        blockLogRepository.getDailyCounts(30),
        liveStatusFlow
    ) { rules, settings, dailyCounts, liveStatus ->
        val nowEpoch = System.currentTimeMillis()
        val streak = computeStreak(dailyCounts.map { it.day })
        val pomoActive = liveStatus.prefs.isPomodoroStudyActive(nowEpoch)
        val examLock = liveStatus.prefs.isExamLockActive(nowEpoch)
        HomeUiState(
            isLoading = false,
            activeRules = rules,
            locationActiveIds = liveStatus.locationIds,
            settings = settings,
            streakDays = streak,
            nextUnlockCountdown = computeNextUnlockCountdown(settings),
            isFocusActive = liveStatus.activeCount > 0 || liveStatus.quickRemaining > 0 || pomoActive || examLock,
            activeRuleCount = liveStatus.activeCount,
            quickFocusRemainingMin = liveStatus.quickRemaining,
            quickFocusMinutes = liveStatus.prefs.quickFocusMinutes,
            pomodoroState = liveStatus.prefs.pomodoroState,
            tapTimerState = liveStatus.tapTimer,
            examLockActive = examLock,
            bedtimeShieldEnabled = liveStatus.prefs.bedtimeShieldEnabled
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeUiState()
    )

    fun toggleTapTimer() {
        viewModelScope.launch { securityStateStore.toggleTapTimer() }
    }

    fun startQuickFocus(minutes: Int) {
        viewModelScope.launch {
            securityStateStore.startQuickFocus(minutes)
            blockingStateStore.refresh()
        }
    }

    fun stopQuickFocus() {
        viewModelScope.launch {
            securityStateStore.stopQuickFocus()
            blockingStateStore.refresh()
        }
    }

    fun startPomodoro(subject: String, studyMinutes: Int, breakMinutes: Int) {
        viewModelScope.launch {
            val next = PomodoroEngine.startStudy(
                subject = subject,
                studyMinutes = studyMinutes,
                breakMinutes = breakMinutes
            )
            securityStateStore.updatePomodoroState(next)
            blockingStateStore.refresh()
        }
    }

    fun stopPomodoro() {
        viewModelScope.launch {
            val current = blockingStateStore.focusModePrefs.pomodoroState
            securityStateStore.updatePomodoroState(
                PomodoroState(
                    phase = PomodoroPhase.IDLE,
                    subject = current.subject,
                    studyMinutes = current.studyMinutes,
                    breakMinutes = current.breakMinutes
                )
            )
            blockingStateStore.refresh()
        }
    }

    fun activateExamHallPreset() {
        viewModelScope.launch {
            securityStateStore.setYoutubeStudyOnlyEnabled(true)
            securityStateStore.setStoreLockEnabled(true)
            securityStateStore.setVpnBypassGuardEnabled(true)
            val next = PomodoroEngine.startStudy("Mock Test", studyMinutes = 90, breakMinutes = 10)
            securityStateStore.updatePomodoroState(next)
            blockingStateStore.refresh()
        }
    }

    fun activateNightSleepPreset() {
        viewModelScope.launch {
            securityStateStore.setBedtimeShield(
                enabled = true,
                startMinute = SecurityStateStore.DEFAULT_BEDTIME_START_MIN,
                endMinute = SecurityStateStore.DEFAULT_BEDTIME_END_MIN
            )
            val existing = ruleRepository.getEnabledRulesSync().any { it.name == "Night Sleep Shield" }
            if (!existing) {
                ruleRepository.saveRule(StudyPresets.nightSleepShieldRule())
            }
            blockingStateStore.refresh()
        }
    }

    private fun computeNextUnlockCountdown(settings: Settings): String {
        if (settings.isInUnlockWindow()) return "Open now"
        val now = Calendar.getInstance()
        val currentMinute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val start = settings.unlockWindowStartMinuteOfDay
        val diffMinutes = if (currentMinute < start) start - currentMinute else (24 * 60 - currentMinute) + start
        val hours = diffMinutes / 60
        val minutes = diffMinutes % 60
        return String.format(java.util.Locale.US, "%02dh %02dm", hours, minutes)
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
