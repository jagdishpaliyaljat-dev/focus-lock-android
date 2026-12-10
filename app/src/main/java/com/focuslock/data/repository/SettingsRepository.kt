package com.focuslock.data.repository

import com.focuslock.domain.model.Settings
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    fun getSettings(): Flow<Settings>
    suspend fun getSettingsSync(): Settings
    suspend fun updateSettings(settings: Settings)
    suspend fun updateUnlockWindow(startMinute: Int, endMinute: Int)
    suspend fun updatePinHash(hash: String?)
    suspend fun incrementEmergencyUnlockCount()
    suspend fun resetEmergencyUnlockCountIfNewMonth()
    suspend fun ensureDefaults()
}