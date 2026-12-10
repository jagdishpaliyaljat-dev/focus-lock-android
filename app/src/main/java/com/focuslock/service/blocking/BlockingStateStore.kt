package com.focuslock.service.blocking

import com.focuslock.data.repository.RuleRepository
import com.focuslock.domain.model.Rule
import com.focuslock.service.security.SecurityStateStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * In-memory snapshot for fast (<300ms) foreground-app blocking decisions.
 * Phase 2: blocks when rule is enabled and schedule is active now.
 * Phase 3: will also require location/geofence active state.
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

    private val locationActiveRuleIds = ConcurrentHashMap.newKeySet<String>() // Phase 3 fills this

    fun start() {
        scope.launch {
            ruleRepository.getEnabledRules().collectLatest { rules ->
                rulesSnapshot = rules
                refresh()
            }
        }
    }

    fun refresh() {
        val emergencyActive = runCatching { runBlocking { securityStateStore.isEmergencyUnlockActive() } }.getOrDefault(false)
        if (emergencyActive) {
            blockedPackages = emptySet()
            activeRuleNames = emptyMap()
            return
        }
        val nowBlocked = mutableSetOf<String>()
        val reasons = mutableMapOf<String, String>()
        for (rule in rulesSnapshot) {
            val scheduleActive = rule.schedule.isActiveNow()
            val locationActive = locationActiveRuleIds.contains(rule.id)
            // Phase 3: location/geofence (or WiFi trigger) is the primary activation signal.
            // Schedule constrains when the rule may be active.
            // Fallback: if no location has ever been registered as active but the user has no
            // geofence capability (permission missing) we do NOT auto-activate; manual testing can
            // be done by using "Use current location" + geofence enter.
            val isActive = locationActive && scheduleActive
            if (isActive) {
                rule.blockedAppPackages.forEach { pkg ->
                    nowBlocked += pkg
                    reasons[pkg] = rule.name
                }
            }
        }
        blockedPackages = nowBlocked
        activeRuleNames = reasons
    }

    fun setLocationActive(ruleId: String, active: Boolean) {
        if (active) locationActiveRuleIds.add(ruleId) else locationActiveRuleIds.remove(ruleId)
        refresh()
    }

    fun isBlocked(packageName: String): Boolean = packageName in blockedPackages

    fun reasonFor(packageName: String): String? = activeRuleNames[packageName]

    fun snapshotPackages(): Set<String> = blockedPackages
}
