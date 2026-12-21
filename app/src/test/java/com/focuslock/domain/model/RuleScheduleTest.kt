package com.focuslock.domain.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class RuleScheduleTest {

    @Test
    fun sameDayWindow_matchesInsideAndRejectsOutside() {
        val schedule = RuleSchedule(
            enabled = true,
            startMinuteOfDay = 9 * 60,
            endMinuteOfDay = 17 * 60,
            days = listOf(WeekDay.MONDAY, WeekDay.TUESDAY, WeekDay.WEDNESDAY, WeekDay.THURSDAY, WeekDay.FRIDAY)
        )

        assertThat(schedule.isActiveAt(WeekDay.MONDAY, 9 * 60)).isTrue()
        assertThat(schedule.isActiveAt(WeekDay.WEDNESDAY, 13 * 60)).isTrue()
        assertThat(schedule.isActiveAt(WeekDay.FRIDAY, 17 * 60)).isTrue()
        assertThat(schedule.isActiveAt(WeekDay.MONDAY, 8 * 60 + 59)).isFalse()
        assertThat(schedule.isActiveAt(WeekDay.MONDAY, 17 * 60 + 1)).isFalse()
        assertThat(schedule.isActiveAt(WeekDay.SATURDAY, 12 * 60)).isFalse()
    }

    @Test
    fun overnightWindow_handlesMidnightAndPreviousDayRollover() {
        val schedule = RuleSchedule(
            enabled = true,
            startMinuteOfDay = 22 * 60,
            endMinuteOfDay = 6 * 60,
            days = listOf(WeekDay.MONDAY)
        )

        assertThat(schedule.isOvernight()).isTrue()
        // Monday night after 22:00
        assertThat(schedule.isActiveAt(WeekDay.MONDAY, 22 * 60)).isTrue()
        assertThat(schedule.isActiveAt(WeekDay.MONDAY, 23 * 60 + 59)).isTrue()
        // Early Tuesday morning belongs to Monday's overnight lock
        assertThat(schedule.isActiveAt(WeekDay.TUESDAY, 0)).isTrue()
        assertThat(schedule.isActiveAt(WeekDay.TUESDAY, 6 * 60)).isTrue()
        // Outside window
        assertThat(schedule.isActiveAt(WeekDay.TUESDAY, 6 * 60 + 1)).isFalse()
        assertThat(schedule.isActiveAt(WeekDay.MONDAY, 21 * 60 + 59)).isFalse()
        assertThat(schedule.isActiveAt(WeekDay.WEDNESDAY, 2 * 60)).isFalse()
    }

    @Test
    fun disabledSchedule_alwaysActive() {
        val schedule = RuleSchedule(enabled = false)
        assertThat(schedule.isActiveAt(WeekDay.SUNDAY, 3 * 60)).isTrue()
        assertThat(schedule.isOvernight()).isFalse()
        assertThat(schedule.getDisplayString()).isEqualTo("Always at this place")
    }

    @Test
    fun displayString_formatsCompactRanges() {
        val weekdays = RuleSchedule(
            enabled = true,
            startMinuteOfDay = 9 * 60,
            endMinuteOfDay = 17 * 60,
            days = listOf(WeekDay.MONDAY, WeekDay.TUESDAY, WeekDay.WEDNESDAY, WeekDay.THURSDAY, WeekDay.FRIDAY)
        )
        assertThat(weekdays.getDisplayString()).isEqualTo("Mon–Fri · 09:00–17:00")

        val night = RuleSchedule(
            enabled = true,
            startMinuteOfDay = 22 * 60,
            endMinuteOfDay = 6 * 60,
            days = WeekDay.entries.toList()
        )
        assertThat(night.getDisplayString()).isEqualTo("Daily · 22:00–06:00 (+1d)")
    }
}
