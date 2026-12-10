package com.focuslock.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class WeekDay(val calendarConstant: Int, val displayName: String) {
    MONDAY(2, "Mon"),
    TUESDAY(3, "Tue"),
    WEDNESDAY(4, "Wed"),
    THURSDAY(5, "Thu"),
    FRIDAY(6, "Fri"),
    SATURDAY(7, "Sat"),
    SUNDAY(1, "Sun");

    companion object {
        fun fromCalendarConstant(constant: Int): WeekDay = values().first { it.calendarConstant == constant }
        fun current(): WeekDay = fromCalendarConstant(java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_WEEK))
    }
}