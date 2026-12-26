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

    fun isInUnlockWindow(nowMinuteOfDay: Int? = null): Boolean {
        val minute = nowMinuteOfDay ?: run {
            val now = java.util.Calendar.getInstance()
            now.get(java.util.Calendar.HOUR_OF_DAY) * 60 + now.get(java.util.Calendar.MINUTE)
        }
        val start = unlockWindowStartMinuteOfDay.coerceIn(0, 1439)
        val end = unlockWindowEndMinuteOfDay.coerceIn(0, 1439)
        val clamped = minute.coerceIn(0, 1439)
        return if (start <= end) {
            clamped in start..end
        } else {
            clamped >= start || clamped <= end
        }
    }

    fun getUnlockWindowDisplay(): String {
        val start = formatTime(unlockWindowStartMinuteOfDay)
        val end = formatTime(unlockWindowEndMinuteOfDay)
        val suffix = if (unlockWindowStartMinuteOfDay > unlockWindowEndMinuteOfDay) " (+1d)" else ""
        return "$start–$end$suffix"
    }

    private fun formatTime(minuteOfDay: Int): String {
        val clamped = minuteOfDay.coerceIn(0, 1439)
        val hour = clamped / 60
        val minute = clamped % 60
        return String.format(java.util.Locale.US, "%02d:%02d", hour, minute)
    }
}