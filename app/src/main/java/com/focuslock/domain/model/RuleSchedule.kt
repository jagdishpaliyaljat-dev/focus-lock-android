package com.focuslock.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class RuleSchedule(
    val enabled: Boolean = true,
    val startMinuteOfDay: Int = 0,      // 0-1439 (minutes from midnight)
    val endMinuteOfDay: Int = 1439,     // 0-1439
    val days: List<WeekDay> = WeekDay.values().toList()
) {
    fun isActiveNow(): Boolean {
        // A disabled time window means "no restriction" (always active), matching
        // getDisplayString() and the editor copy. Previously this returned false,
        // which silently disabled the whole rule.
        if (!enabled) return true
        val now = java.util.Calendar.getInstance()
        val currentMinute = now.get(java.util.Calendar.HOUR_OF_DAY) * 60 + now.get(java.util.Calendar.MINUTE)
        val today = WeekDay.current()
        return today in days && currentMinute >= startMinuteOfDay && currentMinute <= endMinuteOfDay
    }

    fun getDisplayString(): String {
        if (!enabled) return "Always"
        val daysStr = days.map { it.displayName }.joinToString(", ")
        val startStr = formatTime(startMinuteOfDay)
        val endStr = formatTime(endMinuteOfDay)
        return "$daysStr $startStr-$endStr"
    }

    private fun formatTime(minuteOfDay: Int): String {
        val hour = minuteOfDay / 60
        val minute = minuteOfDay % 60
        return String.format("%02d:%02d", hour, minute)
    }
}