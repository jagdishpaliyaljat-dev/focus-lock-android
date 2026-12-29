package com.focuslock.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuslock.data.repository.RuleRepository
import com.focuslock.data.repository.SettingsRepository
import com.focuslock.domain.model.Rule
import com.focuslock.domain.model.RuleMode
import com.focuslock.domain.model.RuleSchedule
import com.focuslock.domain.model.RuleTriggerType
import com.focuslock.domain.model.WeekDay
import com.focuslock.service.location.GeofenceManager
import com.focuslock.service.location.LocationStateRefresher
import com.focuslock.service.security.PendingRuleChangeManager
import com.focuslock.service.security.PolicyGuard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RuleEditorUiState(
    val id: String? = null,
    val name: String = "",
    val triggerType: RuleTriggerType = RuleTriggerType.LOCATION_OR_WIFI,
    val ruleMode: RuleMode = RuleMode.BLOCKLIST,
    val latitude: String = "0.0",
    val longitude: String = "0.0",
    val radiusMeters: String = "15",
    val wifiSsid: String = "",
    val blockedApps: List<String> = emptyList(),
    val blockedDomains: List<String> = emptyList(),
    val blockedKeywords: List<String> = emptyList(),
    val scheduleEnabled: Boolean = true,
    val startMinute: Int = 0,
    val endMinute: Int = 1439,
    val selectedDays: List<WeekDay> = WeekDay.entries.toList(),
    val isSaving: Boolean = false,
    val saved: Boolean = false,
    val pendingNotice: String? = null,
    val error: String? = null,
    val strengthenOnlyMode: Boolean = false,
    val unlockWindowLabel: String = ""
)

@HiltViewModel
class RuleEditorViewModel @Inject constructor(
    private val ruleRepository: RuleRepository,
    private val geofenceManager: GeofenceManager,
    private val locationStateRefresher: LocationStateRefresher,
    private val settingsRepository: SettingsRepository,
    private val pendingRuleChangeManager: PendingRuleChangeManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(RuleEditorUiState())
    val uiState: StateFlow<RuleEditorUiState> = _uiState.asStateFlow()

    fun load(ruleId: String?) {
        if (ruleId.isNullOrBlank()) return
        viewModelScope.launch {
            val rule = ruleRepository.getRuleById(ruleId) ?: return@launch
            val settings = settingsRepository.getSettingsSync()
            val canModify = PolicyGuard.canModifySettings(settings)
            _uiState.value = RuleEditorUiState(
                id = rule.id,
                name = rule.name,
                triggerType = rule.triggerType,
                ruleMode = rule.ruleMode,
                latitude = rule.latitude.toString(),
                longitude = rule.longitude.toString(),
                radiusMeters = rule.radiusMeters.coerceIn(10, 500).toString(),
                wifiSsid = rule.wifiSsid.orEmpty(),
                blockedApps = rule.blockedAppPackages,
                blockedDomains = rule.blockedDomains,
                blockedKeywords = rule.blockedKeywords,
                scheduleEnabled = rule.schedule.enabled,
                startMinute = rule.schedule.startMinuteOfDay,
                endMinute = rule.schedule.endMinuteOfDay,
                selectedDays = rule.schedule.days,
                strengthenOnlyMode = !canModify && rule.isEnabled,
                unlockWindowLabel = settings.getUnlockWindowDisplay()
            )
        }
    }

    fun updateName(v: String) { _uiState.value = _uiState.value.copy(name = v) }
    fun updateRuleMode(mode: RuleMode) { _uiState.value = _uiState.value.copy(ruleMode = mode) }
    fun updateTriggerType(type: RuleTriggerType) {
        _uiState.value = _uiState.value.copy(
            triggerType = type,
            scheduleEnabled = if (type == RuleTriggerType.SCHEDULE_ONLY) true else _uiState.value.scheduleEnabled
        )
    }
    fun updateLatitude(v: String) { _uiState.value = _uiState.value.copy(latitude = v) }
    fun updateLongitude(v: String) { _uiState.value = _uiState.value.copy(longitude = v) }
    fun updateRadius(v: String) { _uiState.value = _uiState.value.copy(radiusMeters = v) }
    fun updateWifi(v: String) { _uiState.value = _uiState.value.copy(wifiSsid = v) }
    fun updateDomains(v: String) {
        val domains = v.split(",", "\n").map { it.trim() }.filter { it.isNotBlank() }
        _uiState.value = _uiState.value.copy(blockedDomains = domains)
    }
    fun updateKeywords(v: String) {
        val keywords = v.split(",", "\n").map { it.trim().lowercase() }.filter { it.isNotBlank() }
        _uiState.value = _uiState.value.copy(blockedKeywords = keywords)
    }
    fun updateApps(v: String) {
        val apps = v.split(",", "\n").map { it.trim() }.filter { it.isNotBlank() }
        _uiState.value = _uiState.value.copy(blockedApps = apps)
    }

    fun setBlockedApps(apps: List<String>) {
        _uiState.value = _uiState.value.copy(blockedApps = apps.distinct())
    }

    fun addAppCategory(packages: Set<String>) {
        val merged = (_uiState.value.blockedApps + packages).distinct()
        _uiState.value = _uiState.value.copy(blockedApps = merged)
    }

    fun setLocation(lat: Double, lng: Double, radiusMeters: Int) {
        _uiState.value = _uiState.value.copy(
            latitude = lat.toString(),
            longitude = lng.toString(),
            radiusMeters = radiusMeters.coerceIn(10, 500).toString()
        )
    }

    fun toggleDay(day: WeekDay) {
        val current = _uiState.value.selectedDays.toMutableList()
        if (day in current) current.remove(day) else current.add(day)
        _uiState.value = _uiState.value.copy(selectedDays = current)
    }

    fun setScheduleEnabled(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(scheduleEnabled = enabled)
    }

    fun setScheduleWindow(startMinute: Int, endMinute: Int) {
        _uiState.value = _uiState.value.copy(
            scheduleEnabled = true,
            startMinute = startMinute.coerceIn(0, 1439),
            endMinute = endMinute.coerceIn(0, 1439)
        )
    }

    fun setStartMinute(minute: Int) {
        _uiState.value = _uiState.value.copy(
            scheduleEnabled = true,
            startMinute = minute.coerceIn(0, 1439)
        )
    }

    fun setEndMinute(minute: Int) {
        _uiState.value = _uiState.value.copy(
            scheduleEnabled = true,
            endMinute = minute.coerceIn(0, 1439)
        )
    }

    fun save() {
        val s = _uiState.value
        if (s.isSaving) return
        val isScheduleOnly = s.triggerType == RuleTriggerType.SCHEDULE_ONLY
        val lat = if (isScheduleOnly) s.latitude.toDoubleOrNull() ?: 0.0 else s.latitude.toDoubleOrNull()
        val lng = if (isScheduleOnly) s.longitude.toDoubleOrNull() ?: 0.0 else s.longitude.toDoubleOrNull()
        val radius = if (isScheduleOnly) s.radiusMeters.toIntOrNull()?.coerceIn(10, 500) ?: 10 else s.radiusMeters.toIntOrNull()
        val hasValidCoords = com.focuslock.service.location.GeofenceManager.isValidCoordinate(lat ?: 0.0, lng ?: 0.0)
        val hasWifi = s.wifiSsid.trim().isNotBlank()
        when {
            s.name.isBlank() -> { _uiState.value = s.copy(error = "Name is required"); return }
            !isScheduleOnly && (lat == null || lng == null) -> { _uiState.value = s.copy(error = "Invalid coordinates"); return }
            !isScheduleOnly && !hasValidCoords && !hasWifi -> { _uiState.value = s.copy(error = "Pick a location on the map or enter a Wi-Fi SSID"); return }
            !isScheduleOnly && (radius == null || radius !in 10..500) -> { _uiState.value = s.copy(error = "Radius must be between 10m and 500m"); return }
            isScheduleOnly && s.selectedDays.isEmpty() -> { _uiState.value = s.copy(error = "Pick at least one day for a schedule-only rule"); return }
        }
        viewModelScope.launch {
            _uiState.value = s.copy(isSaving = true, error = null, pendingNotice = null)
            val settings = settingsRepository.getSettingsSync()
            val canModify = PolicyGuard.canModifySettings(settings)

            val existing = s.id?.let { ruleRepository.getRuleById(it) }
            val candidate = (existing ?: Rule(
                name = s.name.trim(),
                latitude = lat ?: 0.0,
                longitude = lng ?: 0.0,
                radiusMeters = radius ?: 10,
                wifiSsid = if (isScheduleOnly) null else s.wifiSsid.trim().ifBlank { null },
                blockedAppPackages = s.blockedApps,
                blockedDomains = s.blockedDomains,
                blockedKeywords = s.blockedKeywords,
                triggerType = s.triggerType,
                ruleMode = s.ruleMode,
                schedule = RuleSchedule(
                    enabled = if (isScheduleOnly) true else s.scheduleEnabled,
                    startMinuteOfDay = s.startMinute,
                    endMinuteOfDay = s.endMinute,
                    days = s.selectedDays
                )
            )).copy(
                name = s.name.trim(),
                latitude = lat ?: 0.0,
                longitude = lng ?: 0.0,
                radiusMeters = radius ?: 10,
                wifiSsid = if (isScheduleOnly) null else s.wifiSsid.trim().ifBlank { null },
                blockedAppPackages = s.blockedApps,
                blockedDomains = s.blockedDomains,
                blockedKeywords = s.blockedKeywords,
                triggerType = s.triggerType,
                ruleMode = s.ruleMode,
                schedule = RuleSchedule(
                    enabled = if (isScheduleOnly) true else s.scheduleEnabled,
                    startMinuteOfDay = s.startMinute,
                    endMinuteOfDay = s.endMinute,
                    days = s.selectedDays
                ),
                updatedAt = System.currentTimeMillis()
            )

            val weakening = existing != null && PolicyGuard.isWeakening(existing, candidate)
            if (existing != null && weakening) {
                if (!canModify) {
                    _uiState.value = s.copy(
                        isSaving = false,
                        error = "Lock active — you can only strengthen this rule (add apps, sites, keywords, Wi-Fi, increase radius, add days, or extend time). Reducing is allowed during ${settings.getUnlockWindowDisplay()}."
                    )
                    return@launch
                }
                // Actually enforce the 24h cooling-off delay instead of saving weakened state immediately.
                pendingRuleChangeManager.scheduleWeaken(candidate)
                _uiState.value = _uiState.value.copy(
                    isSaving = false,
                    saved = true,
                    pendingNotice = "Weakening scheduled — your current stricter rule stays active for 24 hours."
                )
                return@launch
            }

            // Creating a new rule or strengthening an existing one (adding apps/sites/keywords,
            // increasing radius, extending schedule, adding Wi-Fi, etc.) applies immediately anytime.
            val toSave = candidate.copy(weakenedAt = null)
            pendingRuleChangeManager.cancelForRule(toSave.id)
            ruleRepository.saveRule(toSave)

            val locationChanged = existing == null ||
                existing.triggerType != toSave.triggerType ||
                existing.latitude != toSave.latitude ||
                existing.longitude != toSave.longitude ||
                existing.radiusMeters != toSave.radiusMeters ||
                existing.wifiSsid != toSave.wifiSsid
            if (locationChanged) {
                locationStateRefresher.resetRuleState(toSave.id)
                geofenceManager.registerRules(ruleRepository.getEnabledRulesSync())
                locationStateRefresher.onRulesChanged()
                if (!isScheduleOnly) {
                    locationStateRefresher.requestRefresh(freshFix = true)
                }
            }
            _uiState.value = _uiState.value.copy(isSaving = false, saved = true)
        }
    }
}
