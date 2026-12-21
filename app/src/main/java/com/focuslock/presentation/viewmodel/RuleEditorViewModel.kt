package com.focuslock.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuslock.data.repository.RuleRepository
import com.focuslock.data.repository.SettingsRepository
import com.focuslock.domain.model.Rule
import com.focuslock.domain.model.RuleSchedule
import com.focuslock.domain.model.WeekDay
import com.focuslock.service.location.GeofenceManager
import com.focuslock.service.location.LocationStateRefresher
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
    val latitude: String = "0.0",
    val longitude: String = "0.0",
    val radiusMeters: String = "10",
    val wifiSsid: String = "",
    val blockedApps: List<String> = emptyList(),
    val blockedDomains: List<String> = emptyList(),
    val scheduleEnabled: Boolean = true,
    val startMinute: Int = 0,
    val endMinute: Int = 1439,
    val selectedDays: List<WeekDay> = WeekDay.entries.toList(),
    val isSaving: Boolean = false,
    val saved: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class RuleEditorViewModel @Inject constructor(
    private val ruleRepository: RuleRepository,
    private val geofenceManager: GeofenceManager,
    private val locationStateRefresher: LocationStateRefresher,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(RuleEditorUiState())
    val uiState: StateFlow<RuleEditorUiState> = _uiState.asStateFlow()

    fun load(ruleId: String?) {
        if (ruleId.isNullOrBlank()) return
        viewModelScope.launch {
            val rule = ruleRepository.getRuleById(ruleId) ?: return@launch
            _uiState.value = RuleEditorUiState(
                id = rule.id,
                name = rule.name,
                latitude = rule.latitude.toString(),
                longitude = rule.longitude.toString(),
                radiusMeters = rule.radiusMeters.coerceIn(10, 500).toString(),
                wifiSsid = rule.wifiSsid.orEmpty(),
                blockedApps = rule.blockedAppPackages,
                blockedDomains = rule.blockedDomains,
                scheduleEnabled = rule.schedule.enabled,
                startMinute = rule.schedule.startMinuteOfDay,
                endMinute = rule.schedule.endMinuteOfDay,
                selectedDays = rule.schedule.days
            )
        }
    }

    fun updateName(v: String) { _uiState.value = _uiState.value.copy(name = v) }
    fun updateLatitude(v: String) { _uiState.value = _uiState.value.copy(latitude = v) }
    fun updateLongitude(v: String) { _uiState.value = _uiState.value.copy(longitude = v) }
    fun updateRadius(v: String) { _uiState.value = _uiState.value.copy(radiusMeters = v) }
    fun updateWifi(v: String) { _uiState.value = _uiState.value.copy(wifiSsid = v) }
    fun updateDomains(v: String) {
        val domains = v.split(",", "\n").map { it.trim() }.filter { it.isNotBlank() }
        _uiState.value = _uiState.value.copy(blockedDomains = domains)
    }
    fun updateApps(v: String) {
        val apps = v.split(",", "\n").map { it.trim() }.filter { it.isNotBlank() }
        _uiState.value = _uiState.value.copy(blockedApps = apps)
    }

    fun setBlockedApps(apps: List<String>) {
        _uiState.value = _uiState.value.copy(blockedApps = apps.distinct())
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
        val lat = s.latitude.toDoubleOrNull()
        val lng = s.longitude.toDoubleOrNull()
        val radius = s.radiusMeters.toIntOrNull()
        when {
            s.name.isBlank() -> { _uiState.value = s.copy(error = "Name is required"); return }
            lat == null || lng == null -> { _uiState.value = s.copy(error = "Invalid coordinates"); return }
            radius == null || radius !in 10..500 -> { _uiState.value = s.copy(error = "Radius must be between 10m and 500m"); return }
        }
        viewModelScope.launch {
            _uiState.value = s.copy(isSaving = true, error = null)
            val settings = settingsRepository.getSettingsSync()
            val canModify = PolicyGuard.canModifySettings(settings)

            val existing = s.id?.let { ruleRepository.getRuleById(it) }
            val candidate = (existing ?: Rule(
                name = s.name.trim(),
                latitude = lat!!,
                longitude = lng!!,
                radiusMeters = radius!!,
                wifiSsid = s.wifiSsid.trim().ifBlank { null },
                blockedAppPackages = s.blockedApps,
                blockedDomains = s.blockedDomains,
                schedule = RuleSchedule(
                    enabled = s.scheduleEnabled,
                    startMinuteOfDay = s.startMinute,
                    endMinuteOfDay = s.endMinute,
                    days = s.selectedDays
                )
            )).copy(
                name = s.name.trim(),
                latitude = lat!!,
                longitude = lng!!,
                radiusMeters = radius!!,
                wifiSsid = s.wifiSsid.trim().ifBlank { null },
                blockedAppPackages = s.blockedApps,
                blockedDomains = s.blockedDomains,
                schedule = RuleSchedule(
                    enabled = s.scheduleEnabled,
                    startMinuteOfDay = s.startMinute,
                    endMinuteOfDay = s.endMinute,
                    days = s.selectedDays
                ),
                updatedAt = System.currentTimeMillis()
            )

            val weakening = existing != null && PolicyGuard.isWeakening(existing, candidate)
            if (!canModify && (existing != null)) {
                _uiState.value = s.copy(isSaving = false, error = "Settings/rules can only be changed during the unlock window (${settings.getUnlockWindowDisplay()}).")
                return@launch
            }
            if (weakening && !canModify) {
                _uiState.value = s.copy(isSaving = false, error = "Weakening is only allowed during the unlock window and takes 24-48h to apply.")
                return@launch
            }

            val toSave = if (weakening) candidate.copy(weakenedAt = System.currentTimeMillis()) else candidate.copy(weakenedAt = null)
            ruleRepository.saveRule(toSave)
            geofenceManager.registerRules(ruleRepository.getEnabledRulesSync())
            // Activate immediately if the user is standing inside the zone they just saved.
            locationStateRefresher.requestRefresh(freshFix = true)
            val msg = if (weakening) "Rule saved. Weakening will take effect after 24h (pending enforcement in full scheduler)." else null
            _uiState.value = _uiState.value.copy(isSaving = false, saved = true, error = msg)
        }
    }
}
