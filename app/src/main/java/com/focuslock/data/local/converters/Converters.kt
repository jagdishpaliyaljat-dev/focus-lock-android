package com.focuslock.data.local.converters

import androidx.room.TypeConverter
import com.focuslock.domain.model.BlockType
import com.focuslock.domain.model.RuleSchedule
import com.focuslock.domain.model.WeekDay
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

class Converters {

    @TypeConverter
    fun fromStringList(value: String?): List<String> {
        return value?.let { json.decodeFromString<List<String>>(it) } ?: emptyList()
    }

    @TypeConverter
    fun toStringList(list: List<String>?): String {
        return json.encodeToString(list ?: emptyList())
    }

    @TypeConverter
    fun fromWeekDayList(value: String?): List<WeekDay> {
        return value?.let { json.decodeFromString<List<WeekDay>>(it) } ?: emptyList()
    }

    @TypeConverter
    fun toWeekDayList(list: List<WeekDay>?): String {
        return json.encodeToString(list ?: emptyList())
    }

    @TypeConverter
    fun fromRuleSchedule(value: String?): RuleSchedule {
        return value?.let { json.decodeFromString<RuleSchedule>(it) }
            ?: RuleSchedule(enabled = false, startMinuteOfDay = 0, endMinuteOfDay = 1439, days = WeekDay.entries)
    }

    @TypeConverter
    fun toRuleSchedule(schedule: RuleSchedule?): String {
        return json.encodeToString(
            schedule ?: RuleSchedule(enabled = false, startMinuteOfDay = 0, endMinuteOfDay = 1439, days = WeekDay.entries)
        )
    }

    @TypeConverter
    fun fromBlockType(value: String?): BlockType {
        return value?.let { runCatching { BlockType.valueOf(it) }.getOrDefault(BlockType.APP_LAUNCH) }
            ?: BlockType.APP_LAUNCH
    }

    @TypeConverter
    fun toBlockType(type: BlockType?): String {
        return (type ?: BlockType.APP_LAUNCH).name
    }
}
