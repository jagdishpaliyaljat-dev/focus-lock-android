package com.focuslock.presentation.viewmodel

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuslock.data.repository.BlockLogRepository
import com.focuslock.domain.model.AppInfo
import com.focuslock.presentation.ui.launcher.LauncherAppItem
import com.focuslock.presentation.ui.launcher.StudentLauncherHelper
import com.focuslock.service.FilteringVpnService
import com.focuslock.service.blocking.AppLaunchTracker
import com.focuslock.service.blocking.BlockingStateStore
import com.focuslock.service.blocking.UsageLimitChecker
import com.focuslock.service.location.LocationStateRefresher
import com.focuslock.service.security.FocusModePrefs
import com.focuslock.service.security.SecurityStateStore
import com.focuslock.service.security.StudentLauncherPrefs
import com.focuslock.service.study.GrayscaleHelper
import com.focuslock.service.study.MockTestEngine
import com.focuslock.service.study.MockTestState
import com.focuslock.service.study.OfflineDownloadPolicy
import com.focuslock.service.study.OfflineDownloadState
import com.focuslock.service.study.PomodoroEngine
import com.focuslock.service.study.PomodoroPhase
import com.focuslock.service.study.PomodoroState
import com.focuslock.service.study.SystemGrayscaleController
import com.focuslock.service.study.TapTimerState
import com.focuslock.util.DndHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject

data class MockTestCompletionSummary(
    val examLabel: String,
    val minutesSeated: Int,
    val exitAttempts: Int,
    val completedNaturally: Boolean
)

data class StudentLauncherUiState(
    val isLoading: Boolean = true,
    val searchQuery: String = "",
    val homeApps: List<LauncherAppItem> = emptyList(),
    val drawerApps: List<LauncherAppItem> = emptyList(),
    val hiddenBlockedCount: Int = 0,
    val queryMatchedHidden: Boolean = false,
    val prefs: StudentLauncherPrefs = StudentLauncherPrefs(),
    val activeRuleCount: Int = 0,
    val allowlistActive: Boolean = false,
    val allowlistRuleName: String? = null,
    val activeStatusLabel: String? = null,
    val unlockHint: String? = null,
    val strictHideLocked: Boolean = false,
    val quickFocusRemainingMin: Int = 0,
    val pomodoroState: PomodoroState = PomodoroState(),
    val todayStudyMinutes: Int = 0,
    val todaySubjectBreakdown: List<Pair<String, Int>> = emptyList(),
    val examLockActive: Boolean = false,
    val streakDays: Int = 0,
    val isDefaultLauncher: Boolean = false,
    val offlineState: OfflineDownloadState = OfflineDownloadState(),
    val offlineBlockingNow: Boolean = false,
    val mockTestState: MockTestState = MockTestState(),
    val mockTestActive: Boolean = false,
    val lastCompletedMockSummary: MockTestCompletionSummary? = null,
    val vpnRunning: Boolean = false,
    val tapTimerState: TapTimerState = TapTimerState(),
    val grayscaleLockedUntilEpochMs: Long = 0L,
    val grayscaleLockedNow: Boolean = false
)

@HiltViewModel
class StudentLauncherViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val blockingStateStore: BlockingStateStore,
    private val securityStateStore: SecurityStateStore,
    private val blockLogRepository: BlockLogRepository,
    private val usageLimitChecker: UsageLimitChecker,
    private val appLaunchTracker: AppLaunchTracker,
    private val locationStateRefresher: LocationStateRefresher
) : ViewModel() {

    private val installedApps = MutableStateFlow<List<AppInfo>>(emptyList())
    private val searchQuery = MutableStateFlow("")
    private val isDefault = MutableStateFlow(StudentLauncherHelper.isDefaultLauncher(context))
    private val todayLaunchCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    private val mockCompletionSummary = MutableStateFlow<MockTestCompletionSummary?>(null)

    private data class BlockingSnapshot(
        val version: Long,
        val activeRules: Int,
        val allowlistInfo: Pair<String, Int>?,
        val statusSummary: String?,
        val unlockHint: String?
    )

    private data class StudySnapshot(
        val focusPrefs: FocusModePrefs,
        val launcherPrefs: StudentLauncherPrefs,
        val todayStudyMinutes: Int,
        val todaySubjectBreakdown: List<Pair<String, Int>>,
        val streakDays: Int,
        val quickFocusRemaining: Int
    )

    private val blockingSnapshotFlow = combine(
        blockingStateStore.blockingStateVersion,
        blockingStateStore.activeRuleCount,
        blockingStateStore.allowlistInfoFlow,
        blockingStateStore.activeStatusSummary,
        blockingStateStore.nextUnlockHint
    ) { version, activeRules, allowlistInfo, statusSummary, unlockHint ->
        BlockingSnapshot(
            version = version,
            activeRules = activeRules,
            allowlistInfo = allowlistInfo,
            statusSummary = statusSummary,
            unlockHint = unlockHint
        )
    }

    private val studySnapshotFlow = combine(
        securityStateStore.focusModePrefsFlow,
        securityStateStore.studentLauncherPrefsFlow,
        securityStateStore.studySessionsFlow,
        blockLogRepository.getDailyCounts(30),
        blockingStateStore.quickFocusRemainingMin
    ) { focusPrefs, launcherPrefs, sessions, dailyCounts, quickRemaining ->
        StudySnapshot(
            focusPrefs = focusPrefs,
            launcherPrefs = launcherPrefs,
            todayStudyMinutes = StudentLauncherHelper.sumTodayStudyMinutes(sessions),
            todaySubjectBreakdown = StudentLauncherHelper.summarizeTodayBySubject(sessions),
            streakDays = computeStreak(dailyCounts.map { it.day }),
            quickFocusRemaining = quickRemaining
        )
    }

    private val uiContextFlow = combine(
        installedApps,
        searchQuery,
        isDefault,
        todayLaunchCounts
    ) { apps, query, defaultHome, launchCounts ->
        UiInputs(apps, query, defaultHome, launchCounts)
    }

    private data class UiInputs(
        val apps: List<AppInfo>,
        val query: String,
        val isDefaultHome: Boolean,
        val launchCounts: Map<String, Int>
    )

    private val transientFlow = combine(
        mockCompletionSummary,
        FilteringVpnService.isRunning,
        securityStateStore.tapTimerStateFlow
    ) { summary, vpnRunning, tapTimer ->
        Triple(summary, vpnRunning, tapTimer)
    }

    val uiState: StateFlow<StudentLauncherUiState> = combine(
        uiContextFlow,
        blockingSnapshotFlow,
        studySnapshotFlow,
        transientFlow
    ) { inputs, blocking, study, (completionSummary, vpnRunning, tapTimer) ->
        val nowEpoch = System.currentTimeMillis()
        val allowlistActive = blocking.allowlistInfo != null
        val examLockActive = study.focusPrefs.isExamLockActive(nowEpoch)
        val mockTestActive = study.focusPrefs.isMockTestActive(nowEpoch)
        val offlineBlockingNow = study.focusPrefs.isZeroInternetBlockingNow(nowEpoch)
        val pomodoroBreak = study.focusPrefs.isPomodoroBreakActive(nowEpoch)
        val strictHideLocked = blocking.activeRules > 0 ||
            study.focusPrefs.isQuickFocusActive() ||
            study.focusPrefs.isPomodoroStudyActive(nowEpoch) ||
            study.focusPrefs.isBedtimeActive(nowEpoch) ||
            examLockActive ||
            mockTestActive
        // Always enforce hiding while any rule/focus/study/bedtime/exam/mock lock is active.
        val effectiveHideBlocked = strictHideLocked || study.launcherPrefs.hideBlockedInDrawer

        val maxHomeApps = StudentLauncherHelper.maxHomeAppsForStyle(study.launcherPrefs.launcherStyle)
        val effectivePinnedList = if (study.launcherPrefs.pinnedPackages.isNotEmpty()) {
            study.launcherPrefs.pinnedPackages
        } else {
            StudentLauncherHelper.pickDefaultPinnedPackages(inputs.apps, maxCount = maxHomeApps)
        }
        val effectivePinnedSet = effectivePinnedList.toSet()

        val blockedPredicate: (String) -> Boolean = { pkg ->
            isEffectivelyBlocked(
                packageName = pkg,
                focusPrefs = study.focusPrefs,
                launchCounts = inputs.launchCounts,
                pomodoroBreakActive = pomodoroBreak,
                mockTestActive = mockTestActive
            )
        }
        val essentialPredicate: (String) -> Boolean = { BlockingStateStore.isEssentialPackage(it) }

        val homeItems = StudentLauncherHelper.buildHomeItems(
            apps = inputs.apps,
            pinnedPackages = effectivePinnedList,
            allowlistActive = allowlistActive,
            isBlockedCheck = blockedPredicate,
            isEssentialCheck = essentialPredicate,
            hideBlocked = effectiveHideBlocked,
            maxCount = maxHomeApps
        )

        val drawerResult = StudentLauncherHelper.buildDrawerItems(
            apps = inputs.apps,
            pinnedPackages = effectivePinnedSet,
            query = inputs.query,
            isBlockedCheck = blockedPredicate,
            isEssentialCheck = essentialPredicate,
            hideBlocked = effectiveHideBlocked
        )

        StudentLauncherUiState(
            isLoading = inputs.apps.isEmpty(),
            searchQuery = inputs.query,
            homeApps = homeItems,
            drawerApps = drawerResult.items,
            hiddenBlockedCount = drawerResult.totalHiddenCount,
            queryMatchedHidden = drawerResult.queryMatchedHidden,
            prefs = study.launcherPrefs,
            activeRuleCount = blocking.activeRules,
            allowlistActive = allowlistActive,
            allowlistRuleName = blocking.allowlistInfo?.first,
            activeStatusLabel = blocking.statusSummary,
            unlockHint = blocking.unlockHint,
            strictHideLocked = strictHideLocked,
            quickFocusRemainingMin = study.quickFocusRemaining,
            pomodoroState = study.focusPrefs.pomodoroState,
            todayStudyMinutes = study.todayStudyMinutes,
            todaySubjectBreakdown = study.todaySubjectBreakdown,
            examLockActive = examLockActive,
            streakDays = study.streakDays,
            isDefaultLauncher = inputs.isDefaultHome,
            offlineState = OfflineDownloadPolicy.normalize(
                study.focusPrefs.offlineState,
                OfflineDownloadPolicy.dayKey(nowEpoch),
                nowEpoch
            ),
            offlineBlockingNow = offlineBlockingNow,
            mockTestState = study.focusPrefs.mockTestState,
            mockTestActive = mockTestActive,
            lastCompletedMockSummary = completionSummary,
            vpnRunning = vpnRunning,
            tapTimerState = tapTimer,
            grayscaleLockedUntilEpochMs = study.focusPrefs.grayscaleLockUntilEpochMs,
            grayscaleLockedNow = study.focusPrefs.isGrayscaleLocked(nowEpoch)
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = StudentLauncherUiState()
    )

    init {
        refreshApps()
    }

    @Volatile private var appsOverriddenForTesting = false

    internal fun setAppsForTesting(apps: List<AppInfo>) {
        appsOverriddenForTesting = true
        installedApps.value = apps
    }

    fun refreshApps() {
        isDefault.value = StudentLauncherHelper.isDefaultLauncher(context)
        blockingStateStore.refresh()
        if (appsOverriddenForTesting) return
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) { queryLaunchableApps() }
            val counts = withContext(Dispatchers.IO) { appLaunchTracker.getAllTodayCounts() }
            if (!appsOverriddenForTesting) {
                installedApps.value = loaded
                todayLaunchCounts.value = counts
            }
        }
    }

    /**
     * Called on every minute boundary (or every second during Pomodoro/Offline Window/Mock Test)
     * so schedules, Bedtime endings, Pomodoro transitions, download allowances, and Mock Test
     * completion update app visibility and VPN state live.
     */
    fun onMinuteTick() {
        blockingStateStore.refresh()
        viewModelScope.launch {
            val counts = withContext(Dispatchers.IO) { appLaunchTracker.getAllTodayCounts() }
            todayLaunchCounts.value = counts

            val nowEpoch = System.currentTimeMillis()
            val currentPrefs = blockingStateStore.focusModePrefs

            // 1. Pomodoro progression
            val currentPomo = currentPrefs.pomodoroState
            val (nextPomo, completedMinutes) = PomodoroEngine.advanceIfDue(currentPomo, nowEpoch)
            if (nextPomo != currentPomo) {
                if (completedMinutes != null && completedMinutes > 0) {
                    securityStateStore.recordStudySession(currentPomo.subject, completedMinutes, nowEpoch)
                }
                securityStateStore.updatePomodoroState(nextPomo)
                blockingStateStore.refresh()
            }

            // 2. Offline download allowance expiration / daily rollover
            val offlineChanged = securityStateStore.syncOfflineStateIfDue(nowEpoch)
            if (offlineChanged) {
                blockingStateStore.refresh()
                val shouldBlock = blockingStateStore.focusModePrefs.isZeroInternetBlockingNow(nowEpoch)
                FilteringVpnService.refreshMode(context, shouldBlock)
            }

            // 3. Mock Test natural completion
            val prevMock = currentPrefs.mockTestState
            if (prevMock.active && !MockTestEngine.isRunning(prevMock, nowEpoch)) {
                val (completed, doneMins) = securityStateStore.completeMockTestIfDue(nowEpoch)
                if (completed) {
                    if (prevMock.strictDnd) {
                        DndHelper.setStudyDndActive(context, false)
                    }
                    blockingStateStore.refresh()
                    val shouldStillBlock = blockingStateStore.focusModePrefs.isZeroInternetBlockingNow(nowEpoch)
                    FilteringVpnService.refreshMode(context, shouldStillBlock)
                    mockCompletionSummary.value = MockTestCompletionSummary(
                        examLabel = prevMock.examLabel,
                        minutesSeated = doneMins ?: prevMock.durationMinutes,
                        exitAttempts = prevMock.exitAttempts,
                        completedNaturally = true
                    )
                }
            }

            // 4. Grayscale 2-hour lock expiration
            val grayUntil = currentPrefs.grayscaleLockUntilEpochMs
            if (grayUntil > 0L && !GrayscaleHelper.isLocked(grayUntil, nowEpoch)) {
                val shouldRestore = securityStateStore.clearExpiredGrayscaleLock(nowEpoch)
                if (shouldRestore) {
                    SystemGrayscaleController.setSystemGrayscale(context, false)
                }
                blockingStateStore.refresh()
            }
        }
    }

    fun refreshLocationNow() {
        locationStateRefresher.requestRefresh(freshFix = true)
    }

    fun updateSearch(query: String) {
        searchQuery.value = query
    }

    fun clearSearch() {
        searchQuery.value = ""
    }

    fun togglePin(packageName: String) {
        viewModelScope.launch {
            val maxPins = StudentLauncherHelper.maxHomeAppsForStyle(uiState.value.prefs.launcherStyle)
            val current = uiState.value.prefs.pinnedPackages.ifEmpty {
                StudentLauncherHelper.pickDefaultPinnedPackages(installedApps.value, maxCount = maxPins)
            }.toMutableList()
            if (packageName in current) {
                current.remove(packageName)
            } else if (current.size < maxPins) {
                current.add(packageName)
            } else {
                // Replace oldest pin so the user's new pick always feels responsive.
                current.removeAt(0)
                current.add(packageName)
            }
            securityStateStore.setLauncherPinnedPackages(current)
        }
    }

    fun setLauncherStyle(style: String) {
        viewModelScope.launch {
            securityStateStore.setLauncherStyle(style)
        }
    }

    fun setDarkWallpaper(dark: Boolean) {
        viewModelScope.launch {
            securityStateStore.setLauncherDarkWallpaper(dark)
        }
    }

    fun setMonochromeIcons(monochrome: Boolean) {
        viewModelScope.launch {
            securityStateStore.setLauncherMonochromeIcons(monochrome)
        }
    }

    fun setHideBlockedInDrawer(hide: Boolean) {
        if (!hide && uiState.value.strictHideLocked) return
        viewModelScope.launch {
            securityStateStore.setLauncherHideBlocked(hide)
        }
    }

    fun setExamGoal(name: String, dateIso: String) {
        viewModelScope.launch {
            securityStateStore.setLauncherExamGoal(name, dateIso)
        }
    }

    fun setDailyStudyGoal(goal: String) {
        viewModelScope.launch {
            securityStateStore.setLauncherDailyGoal(goal)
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

    fun setZeroInternetEnabled(enabled: Boolean) {
        viewModelScope.launch {
            securityStateStore.setZeroInternetEnabled(enabled)
            val nowEpoch = System.currentTimeMillis()
            val prefs = blockingStateStore.focusModePrefs
            val mockForceOffline = prefs.isMockTestActive(nowEpoch) && prefs.mockTestState.forceOffline
            val shouldBlock = enabled || mockForceOffline
            blockingStateStore.refresh()
            FilteringVpnService.refreshMode(context, shouldBlock)
        }
    }

    fun setOfflineDailyAllowanceMinutes(minutes: Int) {
        viewModelScope.launch {
            securityStateStore.setOfflineDailyAllowanceMinutes(minutes)
            blockingStateStore.refresh()
        }
    }

    fun startOfflineDownloadWindow(minutes: Int, onExhausted: () -> Unit = {}) {
        viewModelScope.launch {
            val started = securityStateStore.startOfflineDownloadWindow(minutes)
            blockingStateStore.refresh()
            if (started) {
                val prefs = blockingStateStore.focusModePrefs
                val mockForceOffline = prefs.isMockTestActive() && prefs.mockTestState.forceOffline
                FilteringVpnService.refreshMode(context, mockForceOffline)
            } else {
                onExhausted()
            }
        }
    }

    fun stopOfflineDownloadWindow() {
        viewModelScope.launch {
            securityStateStore.stopOfflineDownloadWindow()
            blockingStateStore.refresh()
            val prefs = blockingStateStore.focusModePrefs
            val shouldBlock = prefs.offlineState.zeroInternetEnabled ||
                (prefs.isMockTestActive() && prefs.mockTestState.forceOffline)
            FilteringVpnService.refreshMode(context, shouldBlock)
        }
    }

    fun startMockTest(
        examLabel: String,
        durationMinutes: Int,
        forceOffline: Boolean = true,
        strictDnd: Boolean = true,
        allowCalculator: Boolean = false
    ) {
        viewModelScope.launch {
            mockCompletionSummary.value = null
            securityStateStore.startMockTest(
                examLabel = examLabel,
                durationMinutes = durationMinutes,
                forceOffline = forceOffline,
                strictDnd = strictDnd,
                allowCalculator = allowCalculator
            )
            if (strictDnd) {
                DndHelper.setStudyDndActive(context, true)
            }
            blockingStateStore.refresh()
            if (forceOffline) {
                FilteringVpnService.refreshMode(context, true)
            }
        }
    }

    fun startZenMode2h() {
        viewModelScope.launch {
            mockCompletionSummary.value = null
            securityStateStore.startZenMode2h()
            DndHelper.setStudyDndActive(context, true)
            blockingStateStore.refresh()
            FilteringVpnService.refreshMode(context, true)
        }
    }

    /**
     * Triggered by double-tapping the Home screen.
     * Turns on Grayscale Mode and locks it for 2 hours with zero early disable/change.
     */
    fun activateGrayscale2h(
        onResult: (alreadyLocked: Boolean, systemWideApplied: Boolean, remainingText: String) -> Unit = { _, _, _ -> }
    ) {
        viewModelScope.launch {
            val nowEpoch = System.currentTimeMillis()
            val (lockUntil, alreadyLocked) = securityStateStore.activateGrayscaleLock2h(nowEpoch)
            val remainingText = GrayscaleHelper.formatRemaining(
                GrayscaleHelper.remainingSeconds(lockUntil, nowEpoch)
            )
            var systemWideApplied = SystemGrayscaleController.hasWriteSecureSettings(context) &&
                SystemGrayscaleController.isSystemGrayscaleOn(context)
            if (SystemGrayscaleController.hasWriteSecureSettings(context) && !systemWideApplied) {
                systemWideApplied = SystemGrayscaleController.setSystemGrayscale(context, true)
                if (systemWideApplied && !alreadyLocked) {
                    securityStateStore.setGrayscaleSystemEnabledByApp(true)
                }
            }
            blockingStateStore.refresh()
            onResult(alreadyLocked, systemWideApplied, remainingText)
        }
    }

    fun recordMockExitAttempt() {
        viewModelScope.launch {
            securityStateStore.recordMockExitAttempt()
        }
    }

    fun finishMockTest(recordMinutes: Boolean = true) {
        viewModelScope.launch {
            val prev = blockingStateStore.focusModePrefs.mockTestState
            val mins = securityStateStore.finishMockTest(recordMinutes = recordMinutes)
            // Strict 2h Zen Mode returns -1 and cannot be exited early.
            if (mins < 0) return@launch
            if (prev.strictDnd) {
                DndHelper.setStudyDndActive(context, false)
            }
            blockingStateStore.refresh()
            val offlineState = blockingStateStore.focusModePrefs.offlineState
            val shouldStillBlock = OfflineDownloadPolicy.shouldBlockAllInternet(
                state = offlineState,
                mockTestForceOffline = false
            )
            FilteringVpnService.refreshMode(context, shouldStillBlock)
            mockCompletionSummary.value = MockTestCompletionSummary(
                examLabel = prev.examLabel,
                minutesSeated = mins,
                exitAttempts = prev.exitAttempts,
                completedNaturally = false
            )
        }
    }

    fun dismissMockSummary() {
        mockCompletionSummary.value = null
    }

    fun toggleTapTimer() {
        viewModelScope.launch {
            securityStateStore.toggleTapTimer()
        }
    }

    fun endTapTimerDay() {
        viewModelScope.launch {
            securityStateStore.endTapTimerDay()
        }
    }

    fun deleteTapTimerSegment(segmentId: String) {
        viewModelScope.launch {
            securityStateStore.deleteTapTimerSegment(segmentId)
        }
    }

    fun clearTapTimerHistory() {
        viewModelScope.launch {
            securityStateStore.clearTapTimerHistory()
        }
    }

    private fun isEffectivelyBlocked(
        packageName: String,
        focusPrefs: FocusModePrefs,
        launchCounts: Map<String, Int>,
        pomodoroBreakActive: Boolean,
        mockTestActive: Boolean = false
    ): Boolean {
        if (mockTestActive) {
            if (focusPrefs.mockTestState.noBypass) {
                return !BlockingStateStore.isCallOnlyAllowedPackage(packageName)
            }
            if (BlockingStateStore.isEssentialPackage(packageName)) return false
            if (focusPrefs.mockTestState.allowCalculator && BlockingStateStore.isCalculatorPackage(packageName)) {
                return false
            }
            return true
        }
        if (pomodoroBreakActive) return false
        if (BlockingStateStore.isEssentialPackage(packageName)) return false
        if (blockingStateStore.isBlocked(packageName)) return true
        if (usageLimitChecker.isLimitExceeded(packageName, focusPrefs.dailyLimits)) return true
        val launchCap = focusPrefs.dailyLaunchLimits[packageName] ?: 0
        if (AppLaunchTracker.isQuotaReached(launchCounts[packageName] ?: 0, launchCap)) return true
        return false
    }

    private fun queryLaunchableApps(): List<AppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = runCatching {
            pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        }.getOrDefault(emptyList())
        val myPackage = context.packageName
        return resolved
            .mapNotNull { ri ->
                val appInfo = ri.activityInfo?.applicationInfo ?: return@mapNotNull null
                val pkg = appInfo.packageName ?: return@mapNotNull null
                if (pkg == myPackage) return@mapNotNull null
                val label = runCatching { pm.getApplicationLabel(appInfo).toString() }.getOrDefault(pkg)
                val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                AppInfo(packageName = pkg, label = label, isSystemApp = isSystem)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    private fun computeStreak(daysWithData: List<String>): Int {
        if (daysWithData.isEmpty()) return 0
        val set = daysWithData.toSet()
        var streak = 0
        var cursor = LocalDate.now()
        if (!set.contains(cursor.toString())) cursor = cursor.minusDays(1)
        while (set.contains(cursor.toString())) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }
}
