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
    val selectedPackages: Set<String> = emptySet()
) {
    val filtered: List<AppInfo>
        get() {
            val q = query.trim().lowercase()
            val base = if (q.isBlank()) apps else apps.filter {
                it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
            }
            return base.sortedWith(compareByDescending<AppInfo> { it.packageName in selectedPackages }.thenBy { it.label.lowercase() })
        }
}

@HiltViewModel
class AppPickerViewModel @Inject constructor(
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(AppPickerUiState())
    val uiState: StateFlow<AppPickerUiState> = _uiState.asStateFlow()

    fun load(initialSelection: List<String>) {
        if (_uiState.value.apps.isNotEmpty()) {
            _uiState.value = _uiState.value.copy(selectedPackages = initialSelection.toSet())
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, selectedPackages = initialSelection.toSet())
            val apps = withContext(Dispatchers.IO) { queryLaunchableApps() }
            _uiState.value = _uiState.value.copy(isLoading = false, apps = apps)
        }
    }

    fun updateQuery(query: String) {
        _uiState.value = _uiState.value.copy(query = query)
    }

    fun togglePackage(packageName: String) {
        val current = _uiState.value.selectedPackages.toMutableSet()
        if (packageName in current) current.remove(packageName) else current.add(packageName)
        _uiState.value = _uiState.value.copy(selectedPackages = current)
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
            .sortedBy { it.label.lowercase() }
    }
}
