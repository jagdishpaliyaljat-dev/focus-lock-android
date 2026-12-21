package com.focuslock.service.blocking

import android.os.SystemClock
import com.focuslock.data.repository.RuleRepository
import com.focuslock.domain.model.Rule
import com.focuslock.service.security.SecurityStateStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * In-memory snapshot for fast foreground-app blocking decisions.
 * A rule blocks only when its location/WiFi trigger is active AND its schedule is active.
 * The emergency bypass timestamp is cached so accessibility events never touch the disk.
 */
@Singleton
class BlockingStateStore @Inject constructor(
    private val ruleRepository: RuleRepository,
    private val securityStateStore: SecurityStateStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var blockedPackages: Set<String> = emptySet()

    @Volatile
    private var activeRuleNames: Map<String, String> = emptyMap() // package -> rule name

    @Volatile
    private var rulesSnapshot: List<Rule> = emptyList()

    @Volatile
    private var emergencyUnlockUntil: Long = 0L

    @Volatile
    private var uninstallProtectionEnabled: Boolean = false

    @Volatile
    private var uninstallUnlockUntilEpochMs: Long = 0L

    private val _activeRuleCount = MutableStateFlow(0)

    /** Live count of rules whose location trigger and schedule are active right now. */
    val activeRuleCount: StateFlow<Int> = _activeRuleCount.asStateFlow()

    private val locationActiveRuleIds = ConcurrentHashMap.newKeySet<String>()

    private val _locationActiveRuleIdsFlow = MutableStateFlow<Set<String>>(emptySet())

    /** Live set of rule IDs whose location/WiFi trigger is currently active. */
    val locationActiveRuleIdsFlow: StateFlow<Set<String>> = _locationActiveRuleIdsFlow.asStateFlow()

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
            ruleRepository.getEnabledRules().collectLatest { rules ->
                rulesSnapshot = rules
                refresh()
            }
        }
        scope.launch {
            // Re-evaluate time windows periodically so status flips promptly at start/end minutes.
            while (true) {
                kotlinx.coroutines.delay(30_000L)
                if (rulesSnapshot.isNotEmpty()) refresh()
            }
        }
    }

    @Synchronized
    fun refresh() {
        val remaining = emergencyUnlockUntil - SystemClock.elapsedRealtime()
        val emergencyActive = remaining in 1L..(SecurityStateStore.MAX_EMERGENCY_UNLOCK_MS + 60_000L)
        val result = computeBlocked(
            rules = rulesSnapshot,
            locationActiveIds = locationActiveRuleIds.toSet(),
            emergencyActive = emergencyActive
        )
        blockedPackages = result.blockedPackages
        activeRuleNames = result.reasons
        _activeRuleCount.value = result.activeRuleIds.size
    }

    fun setLocationActive(ruleId: String, active: Boolean) {
        if (active) locationActiveRuleIds.add(ruleId) else locationActiveRuleIds.remove(ruleId)
        _locationActiveRuleIdsFlow.value = locationActiveRuleIds.toSet()
        refresh()
    }

    fun isBlocked(packageName: String): Boolean = packageName in blockedPackages

    fun reasonFor(packageName: String): String? = activeRuleNames[packageName]

    fun isProtectionActive(): Boolean = _activeRuleCount.value > 0

    /**
     * Returns true when uninstall protection should block Settings/package-installer flows.
     * Paused only during the once-per-month 15-minute uninstall window.
     */
    fun isUninstallProtectionActive(): Boolean {
        val nowEpoch = System.currentTimeMillis()
        val monthlyUnlockActive = SecurityStateStore.isUninstallUnlockWindowActive(
            untilEpochMs = uninstallUnlockUntilEpochMs,
            nowEpochMs = nowEpoch
        )
        if (monthlyUnlockActive) return false
        return uninstallProtectionEnabled || _activeRuleCount.value > 0
    }

    fun snapshotPackages(): Set<String> = blockedPackages

    companion object {
        internal data class Evaluation(
            val blockedPackages: Set<String>,
            val reasons: Map<String, String>,
            val activeRuleIds: Set<String>
        )

        internal fun computeBlocked(
            rules: List<Rule>,
            locationActiveIds: Set<String>,
            emergencyActive: Boolean
        ): Evaluation {
            if (emergencyActive) return Evaluation(emptySet(), emptyMap(), emptySet())

            val blocked = mutableSetOf<String>()
            val reasons = mutableMapOf<String, String>()
            val activeIds = mutableSetOf<String>()

            for (rule in rules) {
                if (!rule.isEnabled) continue
                if (!locationActiveIds.contains(rule.id)) continue
                if (!rule.schedule.isActiveNow()) continue

                activeIds += rule.id
                rule.blockedAppPackages.forEach { pkg ->
                    blocked += pkg
                    reasons[pkg] = rule.name
                }
            }
            return Evaluation(blocked, reasons, activeIds)
        }
    }
}
