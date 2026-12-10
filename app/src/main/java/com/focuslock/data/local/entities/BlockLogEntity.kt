package com.focuslock.data.local.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.focuslock.domain.model.BlockType
import kotlinx.serialization.Serializable
import java.util.UUID

@Entity(
    tableName = "block_logs",
    indices = [
        Index(value = ["timestamp"]),
        Index(value = ["ruleId"]),
        Index(value = ["type"])
    ]
)
@Serializable
data class BlockLogEntity(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val ruleId: String?,
    val type: BlockType,
    val targetPackage: String?,
    val targetDomain: String?,
    val timestamp: Long = System.currentTimeMillis(),
    val wasEmergencyUnlock: Boolean = false,
    val emergencyReason: String? = null,
    val elapsedRealtimeAtBlock: Long = android.os.SystemClock.elapsedRealtime()
)
