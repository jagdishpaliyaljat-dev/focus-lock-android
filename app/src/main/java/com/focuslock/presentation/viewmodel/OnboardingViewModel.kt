package com.focuslock.presentation.viewmodel

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private val Context.onboardingDataStore by preferencesDataStore(name = "onboarding_prefs")
private val KEY_ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    @ApplicationContext private val context: Context
) : ViewModel() {

    val isOnboardingDone: StateFlow<Boolean?> = context.onboardingDataStore.data
        .map { it[KEY_ONBOARDING_DONE] ?: false }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun completeOnboarding() {
        viewModelScope.launch {
            context.onboardingDataStore.edit { it[KEY_ONBOARDING_DONE] = true }
        }
    }
}
