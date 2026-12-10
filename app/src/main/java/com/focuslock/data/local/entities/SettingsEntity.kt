package com.focuslock.data.local.entities

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Entity(tableName = "settings")
@Serializable
data class SettingsEntity(
    @PrimaryKey
    val key: String = "global_settings",
    val unlockWindowStartMinuteOfDay: Int = 1200,  // 20:00 (8 PM)
    val unlockWindowEndMinuteOfDay: Int = 1230,    // 20:30 (8:30 PM)
    val accountabilityPinHash: String? = null,     // bcrypt hash
    val adultShieldEnabled: Boolean = true,
    val emergencyUnlocksUsedThisMonth: Int = 0,
    val emergencyUnlocksMonth: String = "",        // YYYY-MM format
    val theme: String = "system",                  // light, dark, system
    val language: String = "en",
    val notificationsEnabled: Boolean = true,
    val weeklyReportEnabled: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val KEY = "global_settings"
    }
}