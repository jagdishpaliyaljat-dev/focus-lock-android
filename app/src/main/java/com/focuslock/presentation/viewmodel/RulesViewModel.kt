package com.focuslock.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuslock.data.repository.RuleRepository
import com.focuslock.data.repository.SettingsRepository
import com.focuslock.domain.model.Rule
import com.focuslock.domain.model.RuleSchedule
import com.focuslock.service.blocking.BlockingStateStore
import com.focuslock.service.location.GeofenceManager
import com.focuslock.service.location.LocationStateRefresher
import com.focuslock.service.security.PolicyGuard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RulesUiState(
    val rules: List<Rule> = emptyList(),
    val locationActiveIds: Set<String> = emptySet(),
    val isLoading: Boolean = true
)

@HiltViewModel
class RulesViewModel @Inject constructor(
    private val ruleRepository: RuleRepository,
    private val geofenceManager: GeofenceManager,
    private val locationStateRefresher: LocationStateRefresher,
    private val settingsRepository: SettingsRepository,
    private val blockingStateStore: BlockingStateStore
) : ViewModel() {

    val uiState: StateFlow<RulesUiState> = combine(
        ruleRepository.getAllRules(),
        blockingStateStore.locationActiveRuleIdsFlow
    ) { rules, locationIds ->
        RulesUiState(
            rules = rules,
            locationActiveIds = locationIds,
            isLoading = false
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), RulesUiState())

    fun deleteRule(id: String) {
        viewModelScope.launch {
            val settings = settingsRepository.getSettingsSync()
            if (!PolicyGuard.canModifySettings(settings)) return@launch
            ruleRepository.deleteRule(id)
            geofenceManager.registerRules(ruleRepository.getEnabledRulesSync())
        }
    }

    fun toggleRule(id: String, enabled: Boolean) {
        viewModelScope.launch {
            val settings = settingsRepository.getSettingsSync()
            val existing = ruleRepository.getRuleById(id) ?: return@launch
            val weakening = existing.isEnabled && !enabled
            if (weakening && !PolicyGuard.canModifySettings(settings)) return@launch
            if (weakening) ruleRepository.setRuleWeakened(id)
            ruleRepository.setRuleEnabled(id, enabled)
            geofenceManager.registerRules(ruleRepository.getEnabledRulesSync())
            if (enabled) locationStateRefresher.requestRefresh(freshFix = true)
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
            ruleRepository.saveRule(rule)
        }
    }
}
