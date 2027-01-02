package com.focuslock.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuslock.data.repository.BlockLogRepository
import com.focuslock.domain.model.BlockType
import com.focuslock.service.security.SecurityStateStore
import com.focuslock.service.security.StudySessionRecord
import com.focuslock.service.study.TapTimerState
import com.focuslock.util.WeeklyReportBuilder
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

data class TargetStat(val label: String, val count: Int, val packageName: String? = null)
data class TypeStat(val type: BlockType, val label: String, val count: Int)
data class HourStat(val hour: Int, val label: String, val count: Int)
data class RecentBlockUi(
    val id: String,
    val title: String,
    val subtitle: String,
    val typeLabel: String,
    val timestamp: Long
)

data class InsightsUiState(
    val isLoading: Boolean = true,
    val selectedRangeDays: Int = 7,
    val blockedToday: Int = 0,
    val blockedThisWeek: Int = 0,
    val blockedThisMonth: Int = 0,
    val blockedPrevWeek: Int = 0,
    val totalBlocked: Int = 0,
    val streakDays: Int = 0,
    val bestStreakDays: Int = 0,
    val activeDays: Int = 0,
    val timeSavedMinutes: Int = 0,
    val avgPerDay: Int = 0,
    val bestDayCount: Int = 0,
    val bestDayLabel: String = "—",
    val peakHourLabel: String = "—",
    val mostBlockedLabel: String = "—",
    val dailyCounts: List<Pair<String, Int>> = emptyList(), // day label -> count
    val topApps: List<TargetStat> = emptyList(),
    val topDomains: List<TargetStat> = emptyList(),
    val typeBreakdown: List<TypeStat> = emptyList(),
    val hourlyCounts: List<HourStat> = emptyList(),
    val recentBlocks: List<RecentBlockUi> = emptyList(),
    val studyMinutesWeek: Int = 0,
    val studyBySubject: List<Pair<String, Int>> = emptyList(),
    val studySessions: List<StudySessionRecord> = emptyList(),
    val tapTimerState: TapTimerState = TapTimerState(),
    val pomodoroRunning: Boolean = false,
    val pomodoroSecondsLeft: Int = 25 * 60,
    val pomodoroMode: String = "Focus"
)

@HiltViewModel
class InsightsViewModel @Inject constructor(
    private val blockLogRepository: BlockLogRepository,
    private val securityStateStore: SecurityStateStore
) : ViewModel() {

    private val pomodoroRunning = MutableStateFlow(false)
    private val pomodoroSecondsLeft = MutableStateFlow(25 * 60)
    private val pomodoroMode = MutableStateFlow("Focus")
    private val selectedRangeDays = MutableStateFlow(7)
    private val baseStats = MutableStateFlow(BaseStats())
    private val studySessions = securityStateStore.studySessionsFlow
    private val tapTimerState = securityStateStore.tapTimerStateFlow

    private data class BaseStats(
        val blockedToday: Int = 0,
        val blockedThisWeek: Int = 0,
        val blockedThisMonth: Int = 0,
        val blockedPrevWeek: Int = 0,
        val totalBlocked: Int = 0
    )

    private val recentBlocks = blockLogRepository.getRecentLogs(12)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val rangeData = selectedRangeDays.flatMapLatest { days ->
        val startTime = rangeStartMillis(days)
        combine(
            blockLogRepository.getDailyCounts(days),
            blockLogRepository.getTopBlockedPackages(startTime, 5),
            blockLogRepository.getTopBlockedDomains(startTime, 5),
            blockLogRepository.getTypeBreakdown(startTime),
            blockLogRepository.getHourlyCounts(startTime)
        ) { daily, apps, domains, types, hourly ->
            RangeData(days, daily, apps, domains, types, hourly)
        }
    }

    private data class RangeData(
        val days: Int,
        val daily: List<BlockLogRepository.DailyCount>,
        val apps: List<BlockLogRepository.TargetCount>,
        val domains: List<BlockLogRepository.TargetCount>,
        val types: List<BlockLogRepository.TypeCount>,
        val hourly: List<BlockLogRepository.HourlyCount>
    )

    private val pomodoroFlow = combine(
        pomodoroRunning,
        pomodoroSecondsLeft,
        pomodoroMode
    ) { r, s, m -> Triple(r, s, m) }

    private val statsStateFlow = combine(
        baseStats,
        rangeData,
        recentBlocks,
        selectedRangeDays,
        studySessions
    ) { base, range, recent, selectedRange, sessions ->
        val shortFormatter = SHORT_DAY_FORMATTER.withLocale(Locale.getDefault())
        val countsByDay = range.daily.associate { it.day to it.count }
        val days = (range.days - 1 downTo 0).map { LocalDate.now().minusDays(it.toLong()) }

        val chartData = days.map { d ->
            val label = d.format(shortFormatter).take(3)
            val key = d.format(DAY_FORMATTER)
            label to (countsByDay[key] ?: 0)
        }

        val streak = computeStreak(days, countsByDay)
        val bestStreak = computeBestStreak(days, countsByDay)
        val activeDays = chartData.count { it.second > 0 }
        val rangeTotal = chartData.sumOf { it.second }
        val avgPerDay = if (range.days > 0) rangeTotal / range.days else 0
        val bestDay = chartData.maxByOrNull { it.second }
        val topApp = range.apps.firstOrNull()?.label?.let { prettyPackage(it) } ?: "—"
        val peakHour = range.hourly.maxByOrNull { it.count }
        val sevenDaysAgo = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
        val recentStudy = sessions.filter { it.endedAtEpochMs >= sevenDaysAgo }
        val bySubject = recentStudy
            .groupBy { it.subject.ifBlank { "General Study" } }
            .mapValues { (_, list) -> list.sumOf { it.minutes } }
            .entries
            .sortedByDescending { it.value }
            .map { it.key to it.value }

        InsightsUiState(
            isLoading = false,
            selectedRangeDays = selectedRange,
            blockedToday = base.blockedToday,
            blockedThisWeek = base.blockedThisWeek,
            blockedThisMonth = base.blockedThisMonth,
            blockedPrevWeek = base.blockedPrevWeek,
            totalBlocked = base.totalBlocked,
            streakDays = streak,
            bestStreakDays = bestStreak,
            activeDays = activeDays,
            timeSavedMinutes = rangeTotal * 3,
            avgPerDay = avgPerDay,
            bestDayCount = bestDay?.second ?: 0,
            bestDayLabel = bestDay?.first ?: "—",
            peakHourLabel = peakHour?.let { formatHour(it.hour) } ?: "—",
            mostBlockedLabel = topApp,
            dailyCounts = chartData,
            topApps = range.apps.map { TargetStat(prettyPackage(it.label), it.count, it.label) },
            topDomains = range.domains.map { TargetStat(it.label, it.count, null) },
            typeBreakdown = range.types.map { TypeStat(it.type, typeLabel(it.type), it.count) },
            hourlyCounts = range.hourly.map { HourStat(it.hour, formatHourShort(it.hour), it.count) },
            recentBlocks = recent.map { log ->
                val title = log.targetPackage?.let { prettyPackage(it) }
                    ?: log.targetDomain
                    ?: typeLabel(log.type)
                val subtitle = when {
                    log.wasEmergencyUnlock -> "Emergency unlock used"
                    log.targetDomain != null && log.targetPackage != null -> log.targetDomain
                    log.targetPackage != null -> "App launch blocked"
                    log.targetDomain != null -> "Website blocked"
                    else -> "Blocked by rule"
                }
                RecentBlockUi(
                    id = log.id,
                    title = title,
                    subtitle = subtitle,
                    typeLabel = typeLabel(log.type),
                    timestamp = log.timestamp
                )
            },
            studyMinutesWeek = recentStudy.sumOf { it.minutes },
            studyBySubject = bySubject,
            studySessions = sessions
        )
    }

    val uiState: StateFlow<InsightsUiState> = combine(
        statsStateFlow,
        pomodoroFlow,
        tapTimerState
    ) { stats, (running, secondsLeft, mode), tapTimer ->
        stats.copy(
            pomodoroRunning = running,
            pomodoroSecondsLeft = secondsLeft,
            pomodoroMode = mode,
            tapTimerState = tapTimer
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), InsightsUiState())

    init {
        refreshBaseStats()
    }

    fun selectRange(days: Int) {
        selectedRangeDays.value = days
        refreshBaseStats()
    }

    fun refresh() = refreshBaseStats()

    fun toggleTapTimer() {
        viewModelScope.launch { securityStateStore.toggleTapTimer() }
    }

    fun endTapTimerDay() {
        viewModelScope.launch { securityStateStore.endTapTimerDay() }
    }

    fun deleteTapTimerSegment(segmentId: String) {
        viewModelScope.launch { securityStateStore.deleteTapTimerSegment(segmentId) }
    }

    fun clearTapTimerHistory() {
        viewModelScope.launch { securityStateStore.clearTapTimerHistory() }
    }

    fun buildWeeklyReport(): String {
        val state = uiState.value
        return WeeklyReportBuilder.buildReport(
            streakDays = state.streakDays,
            blockedThisWeek = state.blockedThisWeek,
            studySessions = state.studySessions
        )
    }

    private fun refreshBaseStats() {
        viewModelScope.launch {
            val startOfWeek = startOfWeekMillis()
            val startOfPrevWeek = startOfWeek - 7L * 24 * 60 * 60 * 1000
            baseStats.value = BaseStats(
                blockedToday = runCatching { blockLogRepository.countToday() }.getOrDefault(0),
                blockedThisWeek = runCatching { blockLogRepository.countThisWeek() }.getOrDefault(0),
                blockedThisMonth = runCatching { blockLogRepository.countThisMonth() }.getOrDefault(0),
                blockedPrevWeek = runCatching { blockLogRepository.countInRange(startOfPrevWeek, startOfWeek) }.getOrDefault(0),
                totalBlocked = runCatching { blockLogRepository.countTotal() }.getOrDefault(0)
            )
        }
    }

    fun startPomodoro() {
        if (pomodoroRunning.value) return
        pomodoroRunning.value = true
        viewModelScope.launch {
            while (pomodoroRunning.value && pomodoroSecondsLeft.value > 0) {
                kotlinx.coroutines.delay(1000)
                pomodoroSecondsLeft.value = (pomodoroSecondsLeft.value - 1).coerceAtLeast(0)
            }
            if (pomodoroSecondsLeft.value == 0) {
                pomodoroRunning.value = false
                // switch mode
                if (pomodoroMode.value == "Focus") {
                    pomodoroMode.value = "Break"
                    pomodoroSecondsLeft.value = 5 * 60
                } else {
                    pomodoroMode.value = "Focus"
                    pomodoroSecondsLeft.value = 25 * 60
                }
            }
        }
    }

    fun pausePomodoro() { pomodoroRunning.value = false }

    fun resetPomodoro() {
        pomodoroRunning.value = false
        pomodoroMode.value = "Focus"
        pomodoroSecondsLeft.value = 25 * 60
    }

    private fun computeStreak(days: List<LocalDate>, countsByDay: Map<String, Int>): Int {
        if (days.isEmpty()) return 0
        val reversed = days.reversed()
        val startIndex = if ((countsByDay[reversed.first().format(DAY_FORMATTER)] ?: 0) > 0) 0 else 1
        var streak = 0
        for (i in startIndex until reversed.size) {
            val count = countsByDay[reversed[i].format(DAY_FORMATTER)] ?: 0
            if (count > 0) streak++ else break
        }
        return streak
    }

    private fun computeBestStreak(days: List<LocalDate>, countsByDay: Map<String, Int>): Int {
        var best = 0
        var current = 0
        for (d in days) {
            val count = countsByDay[d.format(DAY_FORMATTER)] ?: 0
            if (count > 0) {
                current++
                if (current > best) best = current
            } else {
                current = 0
            }
        }
        return best
    }

    private fun rangeStartMillis(days: Int): Long {
        return LocalDate.now().minusDays((days - 1).toLong())
            .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    private fun startOfWeekMillis(): Long {
        val now = java.util.Calendar.getInstance()
        now.set(java.util.Calendar.DAY_OF_WEEK, now.firstDayOfWeek)
        now.set(java.util.Calendar.HOUR_OF_DAY, 0)
        now.set(java.util.Calendar.MINUTE, 0)
        now.set(java.util.Calendar.SECOND, 0)
        now.set(java.util.Calendar.MILLISECOND, 0)
        return now.timeInMillis
    }

    private fun typeLabel(type: BlockType): String = when (type) {
        BlockType.APP_LAUNCH -> "App launch"
        BlockType.WEBSITE_ACCESS -> "Website"
        BlockType.ADULT_CONTENT -> "Adult content"
        BlockType.SETTINGS_ACCESS -> "Settings"
        BlockType.PERMISSION_DISABLED -> "Permission"
        BlockType.TIME_CHANGE_DETECTED -> "Time change"
        BlockType.SAFE_MODE_DETECTED -> "Safe mode"
        BlockType.SHORT_FORM_CONTENT -> "Reels / Shorts"
        BlockType.DAILY_LIMIT_REACHED -> "Daily limit"
        BlockType.NOTIFICATION_MUTED -> "Muted alert"
        BlockType.EMERGENCY_UNLOCK -> "Emergency unlock"
    }

    private fun prettyPackage(pkg: String): String {
        val last = pkg.substringAfterLast('.')
        if (last.isBlank()) return pkg
        return last.replace('_', ' ').replace('-', ' ')
            .split(' ').filter { it.isNotBlank() }
            .joinToString(" ") { it.replaceFirstChar { c -> if (c.isLowerCase()) c.titlecase(Locale.getDefault()) else c.toString() } }
    }

    private fun formatHour(hour: Int): String {
        val h = ((hour % 24) + 24) % 24
        val ampm = if (h < 12) "AM" else "PM"
        val h12 = when (val m = h % 12) { 0 -> 12; else -> m }
        return "$h12 $ampm"
    }

    private fun formatHourShort(hour: Int): String {
        val h = ((hour % 24) + 24) % 24
        return when {
            h == 0 -> "12a"
            h < 12 -> "${h}a"
            h == 12 -> "12p"
            else -> "${h - 12}p"
        }
    }

    companion object {
        private val DAY_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)
        private val SHORT_DAY_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE", Locale.US)
    }
}
