package com.focuslock.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class Settings(
    val unlockWindowStartMinuteOfDay: Int = 1200,  // 20:00
    val unlockWindowEndMinuteOfDay: Int = 1230,    // 20:30
    val accountabilityPinHash: String? = null,
    val adultShieldEnabled: Boolean = true,
    val emergencyUnlocksUsedThisMonth: Int = 0,
    val emergencyUnlocksMonth: String = "",        // YYYY-MM
    val theme: String = "system",
    val language: String = "en",
    val notificationsEnabled: Boolean = true,
    val weeklyReportEnabled: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun toEntity(): com.focuslock.data.local.entities.SettingsEntity = com.focuslock.data.local.entities.SettingsEntity(
        key = com.focuslock.data.local.entities.SettingsEntity.KEY,
        unlockWindowStartMinuteOfDay = unlockWindowStartMinuteOfDay,
        unlockWindowEndMinuteOfDay = unlockWindowEndMinuteOfDay,
        accountabilityPinHash = accountabilityPinHash,
        adultShieldEnabled = adultShieldEnabled,
        emergencyUnlocksUsedThisMonth = emergencyUnlocksUsedThisMonth,
        emergencyUnlocksMonth = emergencyUnlocksMonth,
        theme = theme,
        language = language,
        notificationsEnabled = notificationsEnabled,
        weeklyReportEnabled = weeklyReportEnabled,
        updatedAt = updatedAt
    )

    companion object {
        fun fromEntity(entity: com.focuslock.data.local.entities.SettingsEntity): Settings = Settings(
            unlockWindowStartMinuteOfDay = entity.unlockWindowStartMinuteOfDay,
            unlockWindowEndMinuteOfDay = entity.unlockWindowEndMinuteOfDay,
            accountabilityPinHash = entity.accountabilityPinHash,
            adultShieldEnabled = entity.adultShieldEnabled,
            emergencyUnlocksUsedThisMonth = entity.emergencyUnlocksUsedThisMonth,
            emergencyUnlocksMonth = entity.emergencyUnlocksMonth,
            theme = entity.theme,
            language = entity.language,
            notificationsEnabled = entity.notificationsEnabled,
            weeklyReportEnabled = entity.weeklyReportEnabled,
            updatedAt = entity.updatedAt
        )
    }

    fun isInUnlockWindow(): Boolean {
        val now = java.util.Calendar.getInstance()
        val currentMinute = now.get(java.util.Calendar.HOUR_OF_DAY) * 60 + now.get(java.util.Calendar.MINUTE)
        return currentMinute >= unlockWindowStartMinuteOfDay && currentMinute <= unlockWindowEndMinuteOfDay
    }

    fun getUnlockWindowDisplay(): String {
        val start = formatTime(unlockWindowStartMinuteOfDay)
        val end = formatTime(unlockWindowEndMinuteOfDay)
        return "$start - $end"
    }

    private fun formatTime(minuteOfDay: Int): String {
        val hour = minuteOfDay / 60
        val minute = minuteOfDay % 60
        return String.format("%02d:%02d", hour, minute)
    }
}