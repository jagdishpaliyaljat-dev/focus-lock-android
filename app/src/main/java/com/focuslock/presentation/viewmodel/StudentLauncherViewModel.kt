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
import com.focuslock.service.blocking.BlockingStateStore
import com.focuslock.service.security.SecurityStateStore
import com.focuslock.service.security.StudentLauncherPrefs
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
    val prefs: StudentLauncherPrefs = StudentLauncherPrefs(),
    val activeRuleCount: Int = 0,
    val allowlistActive: Boolean = false,
    val allowlistRuleName: String? = null,
    val quickFocusRemainingMin: Int = 0,
    val streakDays: Int = 0,
    val isDefaultLauncher: Boolean = false
)

@HiltViewModel
class StudentLauncherViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val blockingStateStore: BlockingStateStore,
    private val securityStateStore: SecurityStateStore,
    private val blockLogRepository: BlockLogRepository
) : ViewModel() {

    private val installedApps = MutableStateFlow<List<AppInfo>>(emptyList())
    private val searchQuery = MutableStateFlow("")
    private val isDefault = MutableStateFlow(StudentLauncherHelper.isDefaultLauncher(context))

    init {
        refreshApps()
    }

    private data class LauncherLiveState(
        val activeRules: Int,
        val allowlistInfo: Pair<String, Int>?,
        val quickFocusRemaining: Int,
        val streakDays: Int,
        val isDefaultHome: Boolean
    )

    private val liveStateFlow = combine(
        blockingStateStore.activeRuleCount,
        blockingStateStore.allowlistInfoFlow,
        blockingStateStore.quickFocusRemainingMin,
        blockLogRepository.getDailyCounts(30),
        isDefault
    ) { activeRules, allowlistInfo, quickFocusRemaining, dailyCounts, defaultHome ->
        LauncherLiveState(
            activeRules = activeRules,
            allowlistInfo = allowlistInfo,
            quickFocusRemaining = quickFocusRemaining,
            streakDays = computeStreak(dailyCounts.map { it.day }),
            isDefaultHome = defaultHome
        )
    }

    val uiState: StateFlow<StudentLauncherUiState> = combine(
        installedApps,
        searchQuery,
        securityStateStore.studentLauncherPrefsFlow,
        liveStateFlow
    ) { apps, query, prefs, live ->
        val allowlistActive = live.allowlistInfo != null
        val effectivePinnedList = if (prefs.pinnedPackages.isNotEmpty()) {
            prefs.pinnedPackages
        } else {
            StudentLauncherHelper.pickDefaultPinnedPackages(apps)
        }
        val effectivePinnedSet = effectivePinnedList.toSet()

        val homeItems = StudentLauncherHelper.buildHomeItems(
            apps = apps,
            pinnedPackages = effectivePinnedList,
            allowlistActive = allowlistActive,
            isBlockedCheck = { blockingStateStore.isBlocked(it) },
            isEssentialCheck = { BlockingStateStore.isEssentialPackage(it) }
        )

        val (drawerItems, hiddenCount) = StudentLauncherHelper.buildDrawerItems(
            apps = apps,
            pinnedPackages = effectivePinnedSet,
            query = query,
            isBlockedCheck = { blockingStateStore.isBlocked(it) },
            isEssentialCheck = { BlockingStateStore.isEssentialPackage(it) },
            hideBlocked = prefs.hideBlockedInDrawer
        )

        StudentLauncherUiState(
            isLoading = apps.isEmpty(),
            searchQuery = query,
            homeApps = homeItems,
            drawerApps = drawerItems,
            hiddenBlockedCount = hiddenCount,
            prefs = prefs,
            activeRuleCount = live.activeRules,
            allowlistActive = allowlistActive,
            allowlistRuleName = live.allowlistInfo?.first,
            quickFocusRemainingMin = live.quickFocusRemaining,
            streakDays = live.streakDays,
            isDefaultLauncher = live.isDefaultHome
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = StudentLauncherUiState()
    )

    fun refreshApps() {
        isDefault.value = StudentLauncherHelper.isDefaultLauncher(context)
        blockingStateStore.refresh()
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) { queryLaunchableApps() }
            installedApps.value = loaded
        }
    }

    fun updateSearch(query: String) {
        searchQuery.value = query
    }

    fun clearSearch() {
        searchQuery.value = ""
    }

    fun togglePin(packageName: String) {
        viewModelScope.launch {
            val current = uiState.value.prefs.pinnedPackages.ifEmpty {
                StudentLauncherHelper.pickDefaultPinnedPackages(installedApps.value)
            }.toMutableList()
            if (packageName in current) {
                current.remove(packageName)
            } else if (current.size < StudentLauncherHelper.MAX_PINNED_APPS) {
                current.add(packageName)
            } else {
                // Replace oldest pin so the user's new pick always feels responsive.
                current.removeAt(0)
                current.add(packageName)
            }
            securityStateStore.setLauncherPinnedPackages(current)
        }
    }

    fun setHideBlockedInDrawer(hide: Boolean) {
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
