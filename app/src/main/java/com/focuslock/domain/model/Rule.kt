package com.focuslock.domain.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class Rule(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Int,
    val wifiSsid: String?,
    val blockedAppPackages: List<String>,
    val blockedDomains: List<String>,
    val schedule: RuleSchedule,
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val weakenedAt: Long? = null,
    val version: Int = 1,
    val triggerType: RuleTriggerType = RuleTriggerType.LOCATION_OR_WIFI,
    val blockedKeywords: List<String> = emptyList(),
    val ruleMode: RuleMode = RuleMode.BLOCKLIST
) {
    fun toEntity(): com.focuslock.data.local.entities.RuleEntity = com.focuslock.data.local.entities.RuleEntity(
        id = id,
        name = name,
        latitude = latitude,
        longitude = longitude,
        radiusMeters = radiusMeters,
        wifiSsid = wifiSsid,
        blockedAppPackages = blockedAppPackages,
        blockedDomains = blockedDomains,
        schedule = schedule,
        isEnabled = isEnabled,
        createdAt = createdAt,
        updatedAt = updatedAt,
        weakenedAt = weakenedAt,
        version = version,
        triggerType = triggerType.name,
        blockedKeywords = blockedKeywords,
        ruleMode = ruleMode.name
    )

    companion object {
        fun fromEntity(entity: com.focuslock.data.local.entities.RuleEntity): Rule = Rule(
            id = entity.id,
            name = entity.name,
            latitude = entity.latitude,
            longitude = entity.longitude,
            radiusMeters = entity.radiusMeters,
            wifiSsid = entity.wifiSsid,
            blockedAppPackages = entity.blockedAppPackages,
            blockedDomains = entity.blockedDomains,
            schedule = entity.schedule,
            isEnabled = entity.isEnabled,
            createdAt = entity.createdAt,
            updatedAt = entity.updatedAt,
            weakenedAt = entity.weakenedAt,
            version = entity.version,
            triggerType = runCatching { RuleTriggerType.valueOf(entity.triggerType) }
                .getOrDefault(RuleTriggerType.LOCATION_OR_WIFI),
            blockedKeywords = entity.blockedKeywords,
            ruleMode = runCatching { RuleMode.valueOf(entity.ruleMode) }
                .getOrDefault(RuleMode.BLOCKLIST)
        )
    }
}