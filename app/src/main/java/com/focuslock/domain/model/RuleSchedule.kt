package com.focuslock.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class RuleSchedule(
    val enabled: Boolean = true,
    val startMinuteOfDay: Int = 0,      // 0-1439 (minutes from midnight)
    val endMinuteOfDay: Int = 1439,     // 0-1439
    val days: List<WeekDay> = WeekDay.values().toList()
) {
    /** True when the window crosses midnight (e.g., 22:00 → 06:00). */
    fun isOvernight(): Boolean = enabled && startMinuteOfDay > endMinuteOfDay

    fun isActiveNow(): Boolean {
        val now = java.util.Calendar.getInstance()
        val currentMinute = now.get(java.util.Calendar.HOUR_OF_DAY) * 60 + now.get(java.util.Calendar.MINUTE)
        val day = WeekDay.fromCalendarConstant(now.get(java.util.Calendar.DAY_OF_WEEK))
        return isActiveAt(day, currentMinute)
    }

    /**
     * Pure testable check supporting both same-day (09:00–17:00) and overnight
     * (22:00–06:00) time windows. For overnight windows, the morning portion belongs
     * to the schedule that started on the previous day.
     */
    fun isActiveAt(day: WeekDay, minuteOfDay: Int): Boolean {
        if (!enabled) return true
        if (days.isEmpty()) return false
        val minute = minuteOfDay.coerceIn(0, 1439)
        return if (startMinuteOfDay <= endMinuteOfDay) {
            day in days && minute in startMinuteOfDay..endMinuteOfDay
        } else {
            val prevDay = previousDayOf(day)
            (day in days && minute >= startMinuteOfDay) ||
                (prevDay in days && minute <= endMinuteOfDay)
        }
    }

    fun getDisplayString(): String {
        if (!enabled) return "Always at this place"
        val startStr = formatTime(startMinuteOfDay)
        val endStr = formatTime(endMinuteOfDay)
        val timeRange = if (startMinuteOfDay == 0 && endMinuteOfDay == 1439) {
            "All day"
        } else if (isOvernight()) {
            "$startStr–$endStr (+1d)"
        } else {
            "$startStr–$endStr"
        }
        val daysStr = formatDaysCompact()
        return if (daysStr.isBlank()) timeRange else "$daysStr · $timeRange"
    }

    private fun formatDaysCompact(): String {
        if (days.size == WeekDay.entries.size) return "Daily"
        if (days.isEmpty()) return "No days"
        val weekdays = listOf(
            WeekDay.MONDAY,
            WeekDay.TUESDAY,
            WeekDay.WEDNESDAY,
            WeekDay.THURSDAY,
            WeekDay.FRIDAY
        )
        if (days.size == 5 && weekdays.all { it in days }) return "Mon–Fri"
        val weekend = listOf(WeekDay.SATURDAY, WeekDay.SUNDAY)
        if (days.size == 2 && weekend.all { it in days }) return "Sat–Sun"
        return days.sortedBy { it.ordinal }.joinToString(", ") { it.displayName.take(2) }
    }

    private fun previousDayOf(day: WeekDay): WeekDay {
        val entries = WeekDay.entries
        val idx = (entries.indexOf(day) - 1 + entries.size) % entries.size
        return entries[idx]
    }

    private fun formatTime(minuteOfDay: Int): String {
        val clamped = minuteOfDay.coerceIn(0, 1439)
        val hour = clamped / 60
        val minute = clamped % 60
        return String.format(java.util.Locale.US, "%02d:%02d", hour, minute)
    }
}
