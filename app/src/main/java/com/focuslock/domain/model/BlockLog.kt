package com.focuslock.domain.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class BlockLog(
    val id: String = UUID.randomUUID().toString(),
    val ruleId: String?,
    val type: BlockType,
    val targetPackage: String?,
    val targetDomain: String?,
    val timestamp: Long = System.currentTimeMillis(),
    val wasEmergencyUnlock: Boolean = false,
    val emergencyReason: String? = null,
    val elapsedRealtimeAtBlock: Long = android.os.SystemClock.elapsedRealtime()
) {
    fun toEntity(): com.focuslock.data.local.entities.BlockLogEntity =
        com.focuslock.data.local.entities.BlockLogEntity(
            id = id,
            ruleId = ruleId,
            type = type,
            targetPackage = targetPackage,
            targetDomain = targetDomain,
            timestamp = timestamp,
            wasEmergencyUnlock = wasEmergencyUnlock,
            emergencyReason = emergencyReason,
            elapsedRealtimeAtBlock = elapsedRealtimeAtBlock
        )

    companion object {
        fun fromEntity(entity: com.focuslock.data.local.entities.BlockLogEntity): BlockLog = BlockLog(
            id = entity.id,
            ruleId = entity.ruleId,
            type = entity.type,
            targetPackage = entity.targetPackage,
            targetDomain = entity.targetDomain,
            timestamp = entity.timestamp,
            wasEmergencyUnlock = entity.wasEmergencyUnlock,
            emergencyReason = entity.emergencyReason,
            elapsedRealtimeAtBlock = entity.elapsedRealtimeAtBlock
        )
    }
}
