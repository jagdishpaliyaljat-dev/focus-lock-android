package com.focuslock.data.repository

import com.focuslock.data.local.dao.SettingsDao
import com.focuslock.data.local.entities.SettingsEntity
import com.focuslock.domain.model.Settings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val settingsDao: SettingsDao
) : SettingsRepository {

    override fun getSettings(): Flow<Settings> =
        settingsDao.getSettings(SettingsEntity.KEY).map { entity ->
            entity?.let(Settings::fromEntity) ?: Settings()
        }

    override suspend fun getSettingsSync(): Settings {
        val existing = settingsDao.getSettingsSync(SettingsEntity.KEY)
        return if (existing != null) {
            Settings.fromEntity(existing)
        } else {
            val defaults = Settings()
            settingsDao.insert(defaults.toEntity())
            defaults
        }
    }

    override suspend fun updateSettings(settings: Settings) {
        settingsDao.insert(settings.copy(updatedAt = System.currentTimeMillis()).toEntity())
    }

    override suspend fun updateUnlockWindow(startMinute: Int, endMinute: Int) {
        ensureExists()
        settingsDao.updateUnlockWindow(SettingsEntity.KEY, startMinute, endMinute, System.currentTimeMillis())
    }

    override suspend fun updatePinHash(hash: String?) {
        ensureExists()
        settingsDao.updatePinHash(SettingsEntity.KEY, hash, System.currentTimeMillis())
    }

    override suspend fun incrementEmergencyUnlockCount() {
        ensureExists()
        val settings = getSettingsSync()
        val currentMonth = getCurrentMonthString()
        val (count, month) = if (settings.emergencyUnlocksMonth == currentMonth) {
            (settings.emergencyUnlocksUsedThisMonth + 1) to currentMonth
        } else {
            1 to currentMonth
        }
        settingsDao.updateEmergencyUnlockCount(SettingsEntity.KEY, count, month, System.currentTimeMillis())
    }

    override suspend fun resetEmergencyUnlockCountIfNewMonth() {
        ensureExists()
        val settings = getSettingsSync()
        val currentMonth = getCurrentMonthString()
        if (settings.emergencyUnlocksMonth != currentMonth) {
            settingsDao.updateEmergencyUnlockCount(SettingsEntity.KEY, 0, currentMonth, System.currentTimeMillis())
        }
    }

    override suspend fun ensureDefaults() {
        ensureExists()
    }

    private suspend fun ensureExists() {
        if (settingsDao.getSettingsSync(SettingsEntity.KEY) == null) {
            settingsDao.insert(Settings().toEntity())
        }
    }

    private fun getCurrentMonthString(): String {
        val cal = Calendar.getInstance()
        return String.format("%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
    }
}
