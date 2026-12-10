package com.focuslock.data.local.entities

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "pending_rule_changes")
data class PendingRuleChangeEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val ruleId: String,
    val changeType: String, // DISABLE, DELETE, WEAKEN
    val applyAfter: Long,
    val createdAt: Long = System.currentTimeMillis(),
    val payloadJson: String? = null
)
