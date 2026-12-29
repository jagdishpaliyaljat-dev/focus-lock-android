package com.focuslock.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuslock.data.local.entities.PendingRuleChangeEntity
import com.focuslock.data.repository.RuleRepository
import com.focuslock.data.repository.SettingsRepository
import com.focuslock.domain.model.Rule
import com.focuslock.domain.model.RuleSchedule
import com.focuslock.service.blocking.BlockingStateStore
import com.focuslock.service.location.GeofenceManager
import com.focuslock.service.location.LocationStateRefresher
import com.focuslock.service.security.PendingRuleChangeManager
import com.focuslock.service.security.PolicyGuard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RulesUiState(
    val rules: List<Rule> = emptyList(),
    val locationActiveIds: Set<String> = emptySet(),
    val pendingChangesByRuleId: Map<String, PendingRuleChangeEntity> = emptyMap(),
    val ruleDistancesMeters: Map<String, Float> = emptyMap(),
    val lastFixAccuracyMeters: Float? = null,
    val lastFixProvider: String? = null,
    val lastFixUpdatedWallMs: Long = 0L,
    val isRefreshingLocation: Boolean = false,
    val gpsEnabled: Boolean = true,
    val isLoading: Boolean = true
)

@HiltViewModel
class RulesViewModel @Inject constructor(
    private val ruleRepository: RuleRepository,
    private val geofenceManager: GeofenceManager,
    private val locationStateRefresher: LocationStateRefresher,
    private val settingsRepository: SettingsRepository,
    private val blockingStateStore: BlockingStateStore,
    private val pendingRuleChangeManager: PendingRuleChangeManager
) : ViewModel() {

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val uiState: StateFlow<RulesUiState> = combine(
        ruleRepository.getAllRules(),
        blockingStateStore.locationActiveRuleIdsFlow,
        pendingRuleChangeManager.observeAll(),
        locationStateRefresher.diagnosticFlow
    ) { rules, locationIds, pending, diagnostic ->
        RulesUiState(
            rules = rules,
            locationActiveIds = locationIds,
            pendingChangesByRuleId = pending.associateBy { it.ruleId },
            ruleDistancesMeters = diagnostic.ruleDistancesMeters,
            lastFixAccuracyMeters = diagnostic.lastSample?.accuracyMeters,
            lastFixProvider = diagnostic.lastSample?.provider,
            lastFixUpdatedWallMs = diagnostic.lastUpdatedWallMs,
            isRefreshingLocation = diagnostic.isRefreshing,
            gpsEnabled = diagnostic.gpsEnabled,
            isLoading = false
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), RulesUiState())

    fun clearMessage() { _message.value = null }

    fun refreshLocation(force: Boolean = true) {
        locationStateRefresher.requestRefresh(
            freshFix = true,
            forcePrecision = force,
            minIntervalMs = if (force) 0L else 10_000L
        )
    }

    fun cancelPendingChange(ruleId: String) {
        viewModelScope.launch {
            pendingRuleChangeManager.cancelForRule(ruleId)
            _message.value = "Pending rule change cancelled."
        }
    }

    fun deleteRule(id: String) {
        viewModelScope.launch {
            val settings = settingsRepository.getSettingsSync()
            if (!PolicyGuard.canModifySettings(settings)) {
                _message.value = "Rules can only be deleted during ${settings.getUnlockWindowDisplay()}."
                return@launch
            }
            val existing = ruleRepository.getRuleById(id) ?: return@launch
            if (!existing.isEnabled) {
                ruleRepository.deleteRule(id)
                pendingRuleChangeManager.cancelForRule(id)
                locationStateRefresher.resetRuleState(id)
                geofenceManager.registerRules(ruleRepository.getEnabledRulesSync())
                locationStateRefresher.onRulesChanged()
                _message.value = "Disabled rule deleted."
                return@launch
            }
            // Enforce 24-hour cooling-off delay before deleting an enabled rule.
            pendingRuleChangeManager.scheduleDelete(id)
            _message.value = "Deletion scheduled. Rule will stay active for 24 hours before removal."
        }
    }

    fun toggleRule(id: String, enabled: Boolean) {
        viewModelScope.launch {
            val settings = settingsRepository.getSettingsSync()
            val existing = ruleRepository.getRuleById(id) ?: return@launch
            val weakening = existing.isEnabled && !enabled
            if (weakening) {
                if (!PolicyGuard.canModifySettings(settings)) {
                    _message.value = "Rules can only be disabled during ${settings.getUnlockWindowDisplay()}."
                    return@launch
                }
                pendingRuleChangeManager.scheduleDisable(id)
                _message.value = "Disable scheduled. Rule stays active for 24 hours."
                return@launch
            }
            // Re-enabling cancels any pending disable/delete immediately.
            pendingRuleChangeManager.cancelForRule(id)
            ruleRepository.setRuleEnabled(id, true)
            locationStateRefresher.resetRuleState(id)
            geofenceManager.registerRules(ruleRepository.getEnabledRulesSync())
            locationStateRefresher.onRulesChanged()
            if (existing.triggerType != com.focuslock.domain.model.RuleTriggerType.SCHEDULE_ONLY) {
                locationStateRefresher.requestRefresh(freshFix = true)
            }
        }
    }

    fun saveRule(
        id: String?,
        name: String,
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
        wifiSsid: String?,
        blockedApps: List<String>,
        blockedDomains: List<String>,
        schedule: RuleSchedule
    ) {
        viewModelScope.launch {
            val settings = settingsRepository.getSettingsSync()
            val existing = id?.let { ruleRepository.getRuleById(it) }
            val rule = (existing ?: Rule(
                name = name,
                latitude = latitude,
                longitude = longitude,
                radiusMeters = radiusMeters,
                wifiSsid = wifiSsid,
                blockedAppPackages = blockedApps,
                blockedDomains = blockedDomains,
                schedule = schedule
            )).copy(
                name = name,
                latitude = latitude,
                longitude = longitude,
                radiusMeters = radiusMeters,
                wifiSsid = wifiSsid,
                blockedAppPackages = blockedApps,
                blockedDomains = blockedDomains,
                schedule = schedule,
                updatedAt = System.currentTimeMillis()
            )
            if (existing != null && PolicyGuard.isWeakening(existing, rule)) {
                if (!PolicyGuard.canModifySettings(settings)) {
                    _message.value = "Lock active — weakening allowed only during ${settings.getUnlockWindowDisplay()}."
                    return@launch
                }
                pendingRuleChangeManager.scheduleWeaken(rule)
                _message.value = "Weakening scheduled — current rule stays active for 24 hours."
                return@launch
            }
            pendingRuleChangeManager.cancelForRule(rule.id)
            ruleRepository.saveRule(rule.copy(weakenedAt = null))
        }
    }

    fun addNightSleepPreset() {
        viewModelScope.launch {
            val exists = ruleRepository.getEnabledRulesSync().any { it.name == "Night Sleep Shield" }
            if (exists) {
                _message.value = "Night Sleep Shield rule already exists."
                return@launch
            }
            val rule = com.focuslock.domain.model.StudyPresets.nightSleepShieldRule()
            ruleRepository.saveRule(rule)
            locationStateRefresher.onRulesChanged()
            _message.value = "Night Sleep Shield added (22:30–06:30)."
        }
    }
}
