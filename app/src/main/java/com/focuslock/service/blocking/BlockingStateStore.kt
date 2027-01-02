package com.focuslock.service.blocking

import android.os.SystemClock
import com.focuslock.data.repository.RuleRepository
import com.focuslock.domain.model.AppCategories
import com.focuslock.domain.model.Rule
import com.focuslock.domain.model.RuleMode
import com.focuslock.domain.model.RuleTriggerType
import com.focuslock.service.security.FocusModePrefs
import com.focuslock.service.security.SecurityStateStore
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * In-memory snapshot for fast foreground-app, short-form, limit, and notification blocking decisions.
 * - BLOCKLIST rules block only the selected apps.
 * - ALLOWLIST rules (Study Room mode) allow ONLY selected apps (+ essential phone/system apps)
 *   and block everything else.
 * - If both are active, strictest wins: blocked if in blocklist OR (allowlist active and not allowed).
 */
@Singleton
class BlockingStateStore @Inject constructor(
    private val ruleRepository: RuleRepository,
    private val securityStateStore: SecurityStateStore
) {
    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Timber.e(throwable, "Uncaught coroutine error in BlockingStateStore")
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + exceptionHandler)

    @Volatile private var blockedPackages: Set<String> = emptySet()
    @Volatile private var activeRuleNames: Map<String, String> = emptyMap()
    @Volatile private var activeBlockedDomains: Set<String> = emptySet()
    @Volatile private var activeBlockedKeywords: Set<String> = emptySet()
    @Volatile private var allowlistActive: Boolean = false
    @Volatile private var allowedPackages: Set<String> = emptySet()
    @Volatile private var allowlistRuleName: String? = null
    @Volatile private var rulesSnapshot: List<Rule> = emptyList()
    @Volatile private var emergencyUnlockUntil: Long = 0L
    @Volatile private var uninstallProtectionEnabled: Boolean = false
    @Volatile private var uninstallUnlockUntilEpochMs: Long = 0L
    @Volatile private var _focusModePrefs: FocusModePrefs = FocusModePrefs()

    val focusModePrefs: FocusModePrefs
        get() = _focusModePrefs

    fun snapshotBlockedDomains(): Set<String> = activeBlockedDomains
    fun snapshotBlockedKeywords(): Set<String> = activeBlockedKeywords

    private val _activeRuleCount = MutableStateFlow(0)
    val activeRuleCount: StateFlow<Int> = _activeRuleCount.asStateFlow()

    private val _allowlistActiveFlow = MutableStateFlow(false)
    val allowlistActiveFlow: StateFlow<Boolean> = _allowlistActiveFlow.asStateFlow()

    private val _allowlistInfoFlow = MutableStateFlow<Pair<String, Int>?>(null)
    /** Live `(ruleName, allowedAppCount)` when a Study Room ALLOWLIST rule is active. */
    val allowlistInfoFlow: StateFlow<Pair<String, Int>?> = _allowlistInfoFlow.asStateFlow()

    private val geofenceActiveRuleIds = ConcurrentHashMap.newKeySet<String>()
    private val wifiActiveRuleIds = ConcurrentHashMap.newKeySet<String>()

    private val _locationActiveRuleIdsFlow = MutableStateFlow<Set<String>>(emptySet())
    val locationActiveRuleIdsFlow: StateFlow<Set<String>> = _locationActiveRuleIdsFlow.asStateFlow()

    private val _quickFocusRemainingMin = MutableStateFlow(0)
    val quickFocusRemainingMin: StateFlow<Int> = _quickFocusRemainingMin.asStateFlow()

    private val _blockingStateVersion = MutableStateFlow(0L)
    /** Increments whenever effective blocked/allowlist/bedtime/pomodoro/rule state changes. */
    val blockingStateVersion: StateFlow<Long> = _blockingStateVersion.asStateFlow()

    private val _activeStatusSummary = MutableStateFlow<String?>(null)
    /** Concise status label for the launcher header (e.g. "Library", "Study Room", "Bedtime"). */
    val activeStatusSummary: StateFlow<String?> = _activeStatusSummary.asStateFlow()

    private val _nextUnlockHint = MutableStateFlow<String?>(null)
    /** Calm hint explaining when currently hidden apps unlock automatically. */
    val nextUnlockHint: StateFlow<String?> = _nextUnlockHint.asStateFlow()

    @Volatile private var lastActiveRuleIds: Set<String> = emptySet()
    @Volatile private var lastQuickFocusActive: Boolean = false
    @Volatile private var lastExamLockActive: Boolean = false

    fun start() {
        scope.launch {
            securityStateStore.emergencyUnlockUntilFlow.collectLatest { until ->
                emergencyUnlockUntil = until
                refresh()
            }
        }
        scope.launch {
            securityStateStore.uninstallProtectionStateFlow.collectLatest { state ->
                uninstallProtectionEnabled = state.enabled
                uninstallUnlockUntilEpochMs = state.unlockUntilEpochMs
                refresh()
            }
        }
        scope.launch {
            securityStateStore.focusModePrefsFlow.collectLatest { prefs ->
                _focusModePrefs = prefs
                refresh()
            }
        }
        scope.launch {
            ruleRepository.getEnabledRules().collectLatest { rules ->
                rulesSnapshot = rules
                val validIds = rules.mapTo(mutableSetOf()) { it.id }
                val geoChanged = geofenceActiveRuleIds.retainAll(validIds)
                val wifiChanged = wifiActiveRuleIds.retainAll(validIds)
                if (geoChanged || wifiChanged) {
                    emitLocationUnion()
                }
                refresh()
            }
        }
    }

    @Synchronized
    fun refresh() {
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowEpoch = System.currentTimeMillis()
        val prevBlocked = blockedPackages
        val prevAllowlistActive = allowlistActive
        val prevAllowed = allowedPackages
        val prevActiveIds = lastActiveRuleIds
        val prevBedtime = bedtimeActiveNow
        val prevBreak = pomodoroBreakActiveNow
        val prevQuickFocus = lastQuickFocusActive
        val prevExamLock = lastExamLockActive
        val prevMockTest = mockTestActiveNow
        val prevOffline = offlineBlockingNow

        bedtimeActiveNow = _focusModePrefs.isBedtimeActive(nowEpoch)
        pomodoroBreakActiveNow = _focusModePrefs.isPomodoroBreakActive(nowEpoch)
        val examLockActiveNow = _focusModePrefs.isExamLockActive(nowEpoch)
        mockTestActiveNow = _focusModePrefs.isMockTestActive(nowEpoch)
        offlineBlockingNow = _focusModePrefs.isZeroInternetBlockingNow(nowEpoch)

        val quickFocusActive = _focusModePrefs.isQuickFocusActive(nowElapsed) ||
            _focusModePrefs.isPomodoroStudyActive(nowEpoch)
        _quickFocusRemainingMin.value = _focusModePrefs.quickFocusMinutesRemaining(nowElapsed)

        val locationUnion = HashSet<String>(geofenceActiveRuleIds.size + wifiActiveRuleIds.size).apply {
            addAll(geofenceActiveRuleIds)
            addAll(wifiActiveRuleIds)
        }
        val currentRules = rulesSnapshot
        val result = computeBlocked(
            rules = currentRules,
            locationActiveIds = locationUnion,
            emergencyActive = false,
            quickFocusActive = quickFocusActive
        )
        blockedPackages = result.blockedPackages
        activeRuleNames = result.reasons
        // Precompute domain/keyword sets so accessibility browser inspection performs zero allocations.
        val domains = HashSet<String>()
        val keywords = HashSet<String>()
        for (rule in currentRules) {
            if (!rule.isEnabled) continue
            for (d in rule.blockedDomains) {
                val t = d.trim().lowercase()
                if (t.isNotEmpty()) domains.add(t)
            }
            for (k in rule.blockedKeywords) {
                val t = k.trim().lowercase()
                if (t.isNotEmpty()) keywords.add(t)
            }
        }
        activeBlockedDomains = domains
        activeBlockedKeywords = keywords

        allowlistActive = result.allowlistActive
        allowedPackages = result.allowedPackages
        allowlistRuleName = result.allowlistReason
        lastActiveRuleIds = result.activeRuleIds
        lastQuickFocusActive = quickFocusActive
        lastExamLockActive = examLockActiveNow

        val activeRuleObjects = currentRules.filter { it.id in result.activeRuleIds }
        val (statusLabel, unlockHint) = computeStatusAndHint(
            activeRules = activeRuleObjects,
            allowlistActive = result.allowlistActive,
            bedtimeActive = bedtimeActiveNow,
            bedtimeEndMinute = _focusModePrefs.bedtimeEndMinute,
            pomodoroBreakActive = pomodoroBreakActiveNow,
            pomodoroState = _focusModePrefs.pomodoroState,
            quickFocusRemainingMin = _quickFocusRemainingMin.value,
            quickFocusActive = quickFocusActive,
            examLockActive = examLockActiveNow,
            mockTestState = _focusModePrefs.mockTestState,
            offlineBlockingNow = offlineBlockingNow,
            nowEpochMs = nowEpoch
        )
        _activeStatusSummary.value = statusLabel
        _nextUnlockHint.value = unlockHint

        _activeRuleCount.value = result.activeRuleIds.size
        _allowlistActiveFlow.value = result.allowlistActive
        _allowlistInfoFlow.value = if (result.allowlistActive && result.allowlistReason != null) {
            result.allowlistReason to result.allowedPackages.size
        } else {
            null
        }

        val stateChanged = prevBlocked != blockedPackages ||
            prevAllowlistActive != allowlistActive ||
            prevAllowed != allowedPackages ||
            prevActiveIds != lastActiveRuleIds ||
            prevBedtime != bedtimeActiveNow ||
            prevBreak != pomodoroBreakActiveNow ||
            prevQuickFocus != quickFocusActive ||
            prevExamLock != examLockActiveNow ||
            prevMockTest != mockTestActiveNow ||
            prevOffline != offlineBlockingNow
        if (stateChanged) {
            _blockingStateVersion.value = _blockingStateVersion.value + 1L
        }
    }

    fun setLocationActive(ruleId: String, active: Boolean) {
        val changed = if (active) geofenceActiveRuleIds.add(ruleId) else geofenceActiveRuleIds.remove(ruleId)
        if (!changed) return
        emitLocationUnion()
        refresh()
    }

    fun setWifiActive(ruleId: String, active: Boolean) {
        val changed = if (active) wifiActiveRuleIds.add(ruleId) else wifiActiveRuleIds.remove(ruleId)
        if (!changed) return
        emitLocationUnion()
        refresh()
    }

    fun setActiveWifiRuleIds(activeIds: Set<String>) {
        if (wifiActiveRuleIds.size == activeIds.size && wifiActiveRuleIds.containsAll(activeIds)) return
        wifiActiveRuleIds.clear()
        wifiActiveRuleIds.addAll(activeIds)
        emitLocationUnion()
        refresh()
    }

    fun clearAllWifiExcept(activeIds: Set<String>) {
        val changed = wifiActiveRuleIds.retainAll(activeIds)
        if (!changed) return
        emitLocationUnion()
        refresh()
    }

    private fun emitLocationUnion() {
        _locationActiveRuleIdsFlow.value = buildSet {
            addAll(geofenceActiveRuleIds)
            addAll(wifiActiveRuleIds)
        }
    }

    @Volatile private var bedtimeActiveNow: Boolean = false
    @Volatile private var pomodoroBreakActiveNow: Boolean = false
    @Volatile private var mockTestActiveNow: Boolean = false
    @Volatile private var offlineBlockingNow: Boolean = false

    fun isBlocked(packageName: String): Boolean {
        if (mockTestActiveNow) {
            if (_focusModePrefs.mockTestState.noBypass) {
                return !isCallOnlyAllowedPackage(packageName)
            }
            if (isEssentialPackage(packageName)) return false
            if (_focusModePrefs.mockTestState.allowCalculator && isCalculatorPackage(packageName)) return false
            return true
        }
        if (pomodoroBreakActiveNow) return false
        if (packageName in blockedPackages) return true
        if (allowlistActive && packageName !in allowedPackages && !isEssentialPackage(packageName)) {
            return true
        }
        if (bedtimeActiveNow && packageName in BEDTIME_DISTRACTING_PACKAGES) {
            return true
        }
        return false
    }

    fun reasonFor(packageName: String): String? {
        if (mockTestActiveNow) {
            if (_focusModePrefs.mockTestState.noBypass) {
                return if (isCallOnlyAllowedPackage(packageName)) null else "Zen Mode · Only calls available"
            }
            if (isEssentialPackage(packageName)) return null
            if (_focusModePrefs.mockTestState.allowCalculator && isCalculatorPackage(packageName)) return null
            return "Exam Hall · ${_focusModePrefs.mockTestState.examLabel}"
        }
        if (pomodoroBreakActiveNow) return null
        activeRuleNames[packageName]?.let { return it }
        if (allowlistActive && packageName !in allowedPackages && !isEssentialPackage(packageName)) {
            return allowlistRuleName ?: "Study Room mode"
        }
        if (bedtimeActiveNow && packageName in BEDTIME_DISTRACTING_PACKAGES) {
            return "Bedtime Shield"
        }
        return null
    }

    fun isZenModeActiveNow(nowEpochMs: Long = System.currentTimeMillis()): Boolean =
        mockTestActiveNow && _focusModePrefs.mockTestState.noBypass &&
            _focusModePrefs.isMockTestActive(nowEpochMs)

    fun isGrayscaleLockedNow(nowEpochMs: Long = System.currentTimeMillis()): Boolean =
        _focusModePrefs.isGrayscaleLocked(nowEpochMs)

    fun isProtectionActive(): Boolean = _activeRuleCount.value > 0

    fun isStudyOrFocusActive(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        val prefs = _focusModePrefs
        return _activeRuleCount.value > 0 ||
            prefs.isQuickFocusActive() ||
            prefs.isPomodoroStudyActive(nowEpochMs) ||
            prefs.isBedtimeActive(nowEpochMs) ||
            prefs.isExamLockActive(nowEpochMs) ||
            prefs.isMockTestActive(nowEpochMs)
    }

    fun isShortFormShieldEnforced(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        val prefs = _focusModePrefs
        // Keep Reels/Shorts strictly blocked even during Pomodoro breaks ("no-reel break").
        return prefs.shortFormBlockerEnabled ||
            prefs.isPomodoroBreakActive(nowEpochMs) ||
            prefs.isMockTestActive(nowEpochMs)
    }

    fun isEmergencyUnlockActiveMemory(): Boolean = false

    fun hasEnabledLocationRules(): Boolean =
        rulesSnapshot.any { it.isEnabled && it.triggerType == RuleTriggerType.LOCATION_OR_WIFI }

    fun snapshotRules(): List<Rule> = rulesSnapshot

    fun isUninstallProtectionActive(): Boolean {
        val nowEpoch = System.currentTimeMillis()
        // Hard Exam Lock and active Mock Test strictly override even the monthly unlock pass.
        if (_focusModePrefs.isExamLockActive(nowEpoch) || _focusModePrefs.isMockTestActive(nowEpoch)) return true
        val monthlyUnlockActive = SecurityStateStore.isUninstallUnlockWindowActive(
            untilEpochMs = uninstallUnlockUntilEpochMs,
            nowEpochMs = nowEpoch
        )
        if (monthlyUnlockActive) return false
        return uninstallProtectionEnabled || _activeRuleCount.value > 0
    }

    fun snapshotPackages(): Set<String> = blockedPackages

    fun msUntilNextMinuteBoundary(): Long {
        val msIntoMinute = System.currentTimeMillis() % 60_000L
        return (60_000L - msIntoMinute).coerceIn(5_000L, 60_000L)
    }

    companion object {
        /**
         * Packages that always remain accessible in ALLOWLIST (Study Room) mode so calling,
         * emergency access, home screen, and keyboards can never lock the user out.
         */
        private val BEDTIME_DISTRACTING_PACKAGES: Set<String> =
            AppCategories.SOCIAL.packages +
                AppCategories.SHORT_VIDEO.packages +
                AppCategories.OTT_VIDEO.packages +
                AppCategories.GAMES.packages +
                AppCategories.MESSAGING_FORUMS.packages

        private val ESSENTIAL_PACKAGES = setOf(
            "com.focuslock",
            "com.focuslock.debug",
            "com.android.systemui",
            "com.android.phone",
            "com.android.server.telecom",
            "com.android.dialer",
            "com.google.android.dialer",
            "com.samsung.android.dialer",
            "com.samsung.android.incallui",
            "com.android.incallui",
            "com.android.emergency",
            "com.google.android.apps.safetyhub",
            "com.android.contacts",
            "com.google.android.contacts",
            "com.samsung.android.app.contacts",
            "com.android.settings",
            "com.google.android.inputmethod.latin",
            "com.samsung.android.honeyboard",
            "com.touchtype.swiftkey"
        )

        fun isEssentialPackage(packageName: String): Boolean {
            if (packageName in ESSENTIAL_PACKAGES) return true
            return packageName.contains("launcher", ignoreCase = true) ||
                packageName.endsWith(".home", ignoreCase = true) ||
                packageName.startsWith("com.android.inputmethod", ignoreCase = true) ||
                packageName.contains(".dialer", ignoreCase = true) ||
                packageName.contains("incallui", ignoreCase = true)
        }

        /**
         * Strict call-only allowlist used during 2h no-bypass Zen Mode.
         * Explicitly blocks Settings, OEM Security, browsers, calculators, and all other apps.
         */
        fun isCallOnlyAllowedPackage(packageName: String): Boolean {
            if (packageName == "com.android.settings" || packageName.endsWith(".settings")) return false
            return isEssentialPackage(packageName)
        }

        fun isCalculatorPackage(packageName: String): Boolean {
            val lower = packageName.lowercase()
            return lower.contains("calculator") || lower == "com.sec.android.app.popupcalculator"
        }

        internal data class Evaluation(
            val blockedPackages: Set<String>,
            val reasons: Map<String, String>,
            val activeRuleIds: Set<String>,
            val allowlistActive: Boolean = false,
            val allowedPackages: Set<String> = emptySet(),
            val allowlistReason: String? = null
        )

        internal fun computeBlocked(
            rules: List<Rule>,
            locationActiveIds: Set<String>,
            emergencyActive: Boolean,
            quickFocusActive: Boolean = false
        ): Evaluation {
            if (emergencyActive) return Evaluation(emptySet(), emptyMap(), emptySet())

            val cal = Calendar.getInstance()
            val nowDay = com.focuslock.domain.model.WeekDay.fromCalendarConstant(cal.get(Calendar.DAY_OF_WEEK))
            val nowMinute = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)

            val blocked = mutableSetOf<String>()
            val reasons = mutableMapOf<String, String>()
            val activeIds = mutableSetOf<String>()
            var allowlistActive = false
            val allowed = mutableSetOf<String>()
            var allowlistLabel: String? = null

            for (rule in rules) {
                if (!rule.isEnabled) continue

                val activeNow = when {
                    quickFocusActive -> true
                    rule.triggerType == RuleTriggerType.SCHEDULE_ONLY -> rule.schedule.isActiveAt(nowDay, nowMinute)
                    else -> locationActiveIds.contains(rule.id) && rule.schedule.isActiveAt(nowDay, nowMinute)
                }
                if (!activeNow) continue

                activeIds += rule.id
                val label = if (quickFocusActive && rule.triggerType != RuleTriggerType.SCHEDULE_ONLY && !locationActiveIds.contains(rule.id)) {
                    "Quick Focus"
                } else {
                    rule.name
                }

                if (rule.ruleMode == RuleMode.ALLOWLIST) {
                    allowlistActive = true
                    allowed += rule.blockedAppPackages
                    if (allowlistLabel == null) allowlistLabel = "$label (Study Room)"
                } else {
                    rule.blockedAppPackages.forEach { pkg ->
                        blocked += pkg
                        reasons[pkg] = label
                    }
                }
            }
            return Evaluation(
                blockedPackages = blocked,
                reasons = reasons,
                activeRuleIds = activeIds,
                allowlistActive = allowlistActive,
                allowedPackages = allowed,
                allowlistReason = allowlistLabel
            )
        }

        internal fun computeStatusAndHint(
            activeRules: List<Rule>,
            allowlistActive: Boolean,
            bedtimeActive: Boolean,
            bedtimeEndMinute: Int,
            pomodoroBreakActive: Boolean,
            pomodoroState: com.focuslock.service.study.PomodoroState,
            quickFocusRemainingMin: Int,
            quickFocusActive: Boolean,
            examLockActive: Boolean,
            mockTestState: com.focuslock.service.study.MockTestState = com.focuslock.service.study.MockTestState(),
            offlineBlockingNow: Boolean = false,
            nowEpochMs: Long
        ): Pair<String?, String?> {
            if (com.focuslock.service.study.MockTestEngine.isRunning(mockTestState, nowEpochMs)) {
                val compact = com.focuslock.service.study.MockTestEngine.formatCompactRemaining(
                    com.focuslock.service.study.MockTestEngine.remainingSeconds(mockTestState, nowEpochMs)
                )
                if (mockTestState.noBypass) {
                    return "ZEN MODE · $compact" to "Complete block · Only calls available"
                }
                val hint = if (mockTestState.forceOffline) "Zero-Internet active · Stay in Exam Hall" else "Stay in Exam Hall until timer ends"
                return "EXAM HALL · $compact" to hint
            }
            if (pomodoroBreakActive) {
                val mins = ((pomodoroState.remainingSeconds(nowEpochMs) + 59) / 60).coerceAtLeast(1)
                return "BREAK · ${mins}M" to "Study resumes in ${mins}m"
            }
            if (pomodoroState.phase == com.focuslock.service.study.PomodoroPhase.STUDY &&
                nowEpochMs < pomodoroState.phaseEndsAtEpochMs
            ) {
                val mins = ((pomodoroState.remainingSeconds(nowEpochMs) + 59) / 60).coerceAtLeast(1)
                val subject = pomodoroState.subject.trim().ifBlank { "STUDY" }.uppercase()
                val suffix = if (offlineBlockingNow) " · OFFLINE" else ""
                return "$subject · ${mins}M$suffix" to "Break starts in ${mins}m"
            }
            if (examLockActive) {
                return "EXAM LOCK" to "Strict exam lock active"
            }
            if (allowlistActive) {
                val rule = activeRules.firstOrNull { it.ruleMode == RuleMode.ALLOWLIST }
                val hint = rule?.let { ruleUnlockHint(it) } ?: "Leave zone or wait for schedule end"
                return "STUDY ROOM" to hint
            }
            if (activeRules.isNotEmpty()) {
                val label = if (activeRules.size == 1) {
                    activeRules.first().name.trim().ifBlank { "FOCUS ACTIVE" }.uppercase()
                } else {
                    "${activeRules.size} RULES ACTIVE"
                }
                val hint = if (activeRules.size == 1) {
                    ruleUnlockHint(activeRules.first())
                } else {
                    "Unlocks when active zones or schedules end"
                }
                return label to hint
            }
            if (bedtimeActive) {
                val endStr = formatMinuteOfDay(bedtimeEndMinute)
                return "BEDTIME" to "Unlocks at $endStr"
            }
            if (quickFocusActive && quickFocusRemainingMin > 0) {
                return "DEEP FOCUS · ${quickFocusRemainingMin}M" to "Unlocks in ${quickFocusRemainingMin}m"
            }
            if (offlineBlockingNow) {
                return "OFFLINE MODE" to "Open Study Dashboard for Download Allowance"
            }
            return null to null
        }

        private fun ruleUnlockHint(rule: Rule): String = when {
            rule.triggerType == RuleTriggerType.SCHEDULE_ONLY && rule.schedule.enabled ->
                "Unlocks at ${formatMinuteOfDay(rule.schedule.endMinuteOfDay)}"
            rule.schedule.enabled && !(rule.schedule.startMinuteOfDay == 0 && rule.schedule.endMinuteOfDay == 1439) ->
                "Leave ${rule.name} or wait until ${formatMinuteOfDay(rule.schedule.endMinuteOfDay)}"
            else -> "Leave ${rule.name} to unlock"
        }

        internal fun formatMinuteOfDay(minuteOfDay: Int): String {
            val clamped = minuteOfDay.coerceIn(0, 1439)
            return String.format(java.util.Locale.US, "%02d:%02d", clamped / 60, clamped % 60)
        }
    }
}
