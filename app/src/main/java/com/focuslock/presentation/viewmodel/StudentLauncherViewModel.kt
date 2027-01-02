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
import com.focuslock.service.blocking.AppLaunchTracker
import com.focuslock.service.blocking.BlockingStateStore
import com.focuslock.service.blocking.UsageLimitChecker
import com.focuslock.service.location.LocationStateRefresher
import com.focuslock.service.security.FocusModePrefs
import com.focuslock.service.security.SecurityStateStore
import com.focuslock.service.security.StudentLauncherPrefs
import com.focuslock.service.study.PomodoroEngine
import com.focuslock.service.study.PomodoroPhase
import com.focuslock.service.study.PomodoroState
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
    val examLockActive: Boolean = false,
    val streakDays: Int = 0,
    val isDefaultLauncher: Boolean = false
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

    val uiState: StateFlow<StudentLauncherUiState> = combine(
        uiContextFlow,
        blockingSnapshotFlow,
        studySnapshotFlow
    ) { inputs, blocking, study ->
        val nowEpoch = System.currentTimeMillis()
        val allowlistActive = blocking.allowlistInfo != null
        val examLockActive = study.focusPrefs.isExamLockActive(nowEpoch)
        val pomodoroBreak = study.focusPrefs.isPomodoroBreakActive(nowEpoch)
        val strictHideLocked = blocking.activeRules > 0 ||
            study.focusPrefs.isQuickFocusActive() ||
            study.focusPrefs.isPomodoroStudyActive(nowEpoch) ||
            study.focusPrefs.isBedtimeActive(nowEpoch) ||
            examLockActive
        // Always enforce hiding while any rule/focus/study/bedtime/exam lock is active.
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
                pomodoroBreakActive = pomodoroBreak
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
            examLockActive = examLockActive,
            streakDays = study.streakDays,
            isDefaultLauncher = inputs.isDefaultHome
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
     * Called on every minute boundary and resume so schedule endings, Bedtime endings,
     * Pomodoro Study->Break transitions, and daily limit resets update app visibility live.
     */
    fun onMinuteTick() {
        blockingStateStore.refresh()
        viewModelScope.launch {
            val counts = withContext(Dispatchers.IO) { appLaunchTracker.getAllTodayCounts() }
            todayLaunchCounts.value = counts

            val nowEpoch = System.currentTimeMillis()
            val currentPomo = blockingStateStore.focusModePrefs.pomodoroState
            val (nextPomo, completedMinutes) = PomodoroEngine.advanceIfDue(currentPomo, nowEpoch)
            if (nextPomo != currentPomo) {
                if (completedMinutes != null && completedMinutes > 0) {
                    securityStateStore.recordStudySession(currentPomo.subject, completedMinutes, nowEpoch)
                }
                securityStateStore.updatePomodoroState(nextPomo)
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

    private fun isEffectivelyBlocked(
        packageName: String,
        focusPrefs: FocusModePrefs,
        launchCounts: Map<String, Int>,
        pomodoroBreakActive: Boolean
    ): Boolean {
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
