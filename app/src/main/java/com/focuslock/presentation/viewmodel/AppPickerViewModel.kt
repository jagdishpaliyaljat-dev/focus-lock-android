package com.focuslock.presentation.viewmodel

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuslock.domain.model.AppInfo
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class AppPickerUiState(
    val isLoading: Boolean = true,
    val query: String = "",
    val apps: List<AppInfo> = emptyList(),
    val selectedPackages: Set<String> = emptySet(),
    val filtered: List<AppInfo> = emptyList()
)

@HiltViewModel
class AppPickerViewModel @Inject constructor(
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(AppPickerUiState())
    val uiState: StateFlow<AppPickerUiState> = _uiState.asStateFlow()

    fun load(initialSelection: List<String>) {
        val selected = initialSelection.toSet()
        val current = _uiState.value
        if (current.apps.isNotEmpty()) {
            _uiState.value = current.copy(
                selectedPackages = selected,
                filtered = computeFiltered(current.apps, current.query, selected)
            )
            return
        }
        viewModelScope.launch {
            _uiState.value = current.copy(isLoading = true, selectedPackages = selected)
            val apps = withContext(Dispatchers.IO) { queryLaunchableApps() }
            val latest = _uiState.value
            _uiState.value = latest.copy(
                isLoading = false,
                apps = apps,
                filtered = computeFiltered(apps, latest.query, latest.selectedPackages)
            )
        }
    }

    fun updateQuery(query: String) {
        val current = _uiState.value
        if (current.query == query) return
        _uiState.value = current.copy(
            query = query,
            filtered = computeFiltered(current.apps, query, current.selectedPackages)
        )
    }

    fun togglePackage(packageName: String) {
        val current = _uiState.value
        val updated = current.selectedPackages.toMutableSet()
        if (!updated.add(packageName)) updated.remove(packageName)
        _uiState.value = current.copy(
            selectedPackages = updated,
            filtered = computeFiltered(current.apps, current.query, updated)
        )
    }

    private fun computeFiltered(
        apps: List<AppInfo>,
        query: String,
        selectedPackages: Set<String>
    ): List<AppInfo> {
        val q = query.trim().lowercase()
        val base = if (q.isBlank()) apps else apps.filter {
            it.label.contains(q, ignoreCase = true) || it.packageName.contains(q, ignoreCase = true)
        }
        return base.sortedWith(
            compareByDescending<AppInfo> { it.packageName in selectedPackages }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.label }
        )
    }

    private fun queryLaunchableApps(): List<AppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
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
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    }
}
