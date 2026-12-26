package com.focuslock.data.local.entities

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverters
import com.focuslock.data.local.converters.Converters
import com.focuslock.domain.model.RuleSchedule
import com.focuslock.domain.model.WeekDay
import kotlinx.serialization.Serializable
import java.util.UUID

@Entity(tableName = "rules")
@Serializable
data class RuleEntity(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Int,
    val wifiSsid: String?,
    @TypeConverters(Converters::class)
    val blockedAppPackages: List<String>,
    @TypeConverters(Converters::class)
    val blockedDomains: List<String>,
    @TypeConverters(Converters::class)
    val schedule: RuleSchedule,
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val weakenedAt: Long? = null,  // When rule was last weakened (24-48h delay)
    val version: Int = 1,  // For optimistic locking
    val triggerType: String = "LOCATION_OR_WIFI",
    @TypeConverters(Converters::class)
    val blockedKeywords: List<String> = emptyList(),
    val ruleMode: String = "BLOCKLIST"
)