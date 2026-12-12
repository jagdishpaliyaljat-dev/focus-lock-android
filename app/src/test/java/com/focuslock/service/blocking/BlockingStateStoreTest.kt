package com.focuslock.service.blocking

import com.focuslock.domain.model.Rule
import com.focuslock.domain.model.RuleSchedule
import com.focuslock.domain.model.WeekDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class BlockingStateStoreTest {

    @Test
    fun blocksWhenLocationAndScheduleAreActive() {
        val rule = rule(name = "Office", packages = listOf("com.instagram.android", "com.zhiliaoapp.musically"))

        val result = BlockingStateStore.computeBlocked(
            rules = listOf(rule),
            locationActiveIds = setOf(rule.id),
            emergencyActive = false
        )

        assertTrue("com.instagram.android" in result.blockedPackages)
        assertTrue("com.zhiliaoapp.musically" in result.blockedPackages)
        assertEquals("Office", result.reasons["com.instagram.android"])
        assertEquals(setOf(rule.id), result.activeRuleIds)
    }

    @Test
    fun doesNotBlockWhenLocationIsNotActive() {
        val rule = rule(name = "Office", packages = listOf("com.instagram.android"))

        val result = BlockingStateStore.computeBlocked(
            rules = listOf(rule),
            locationActiveIds = emptySet(),
            emergencyActive = false
        )

        assertFalse("com.instagram.android" in result.blockedPackages)
        assertTrue(result.activeRuleIds.isEmpty())
    }

    @Test
    fun emergencyBypassClearsAllBlocking() {
        val rule = rule(name = "Office", packages = listOf("com.instagram.android"))

        val result = BlockingStateStore.computeBlocked(
            rules = listOf(rule),
            locationActiveIds = setOf(rule.id),
            emergencyActive = true
        )

        assertTrue(result.blockedPackages.isEmpty())
        assertTrue(result.reasons.isEmpty())
    }

    @Test
    fun disabledRuleNeverBlocks() {
        val rule = rule(name = "Office", packages = listOf("com.instagram.android"))
            .copy(isEnabled = false)

        val result = BlockingStateStore.computeBlocked(
            rules = listOf(rule),
            locationActiveIds = setOf(rule.id),
            emergencyActive = false
        )

        assertTrue(result.blockedPackages.isEmpty())
    }

    @Test
    fun scheduleOutsideWindowDoesNotBlock() {
        val rule = rule(
            name = "Office",
            packages = listOf("com.instagram.android"),
            schedule = RuleSchedule(
                enabled = true,
                startMinuteOfDay = 0,
                endMinuteOfDay = 0,
                days = WeekDay.entries.toList()
            )
        ).let { base ->
            // Force a window that excludes "now" without depending on the current time.
            val now = Calendar.getInstance()
            val currentMinute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
            val start = if (currentMinute < 1439) currentMinute + 1 else 0
            val end = if (start == 0) 0 else 1439
            base.copy(schedule = base.schedule.copy(startMinuteOfDay = start, endMinuteOfDay = end))
        }

        // If the current minute is 1439 the window 0..0 still excludes it; otherwise the
        // start is in the future so the current minute is outside the window.
        val result = BlockingStateStore.computeBlocked(
            rules = listOf(rule),
            locationActiveIds = setOf(rule.id),
            emergencyActive = false
        )

        assertTrue(result.blockedPackages.isEmpty())
    }

    @Test
    fun disabledScheduleMeansAlwaysActive() {
        val rule = rule(
            name = "Office",
            packages = listOf("com.instagram.android"),
            schedule = RuleSchedule(enabled = false)
        )

        val result = BlockingStateStore.computeBlocked(
            rules = listOf(rule),
            locationActiveIds = setOf(rule.id),
            emergencyActive = false
        )

        assertTrue(
            "A disabled schedule means 'no time restriction', not 'never active'",
            "com.instagram.android" in result.blockedPackages
        )
    }

    private fun rule(
        name: String,
        packages: List<String>,
        schedule: RuleSchedule = activeNowSchedule()
    ): Rule = Rule(
        name = name,
        latitude = 28.6139,
        longitude = 77.2090,
        radiusMeters = 100,
        wifiSsid = null,
        blockedAppPackages = packages,
        blockedDomains = emptyList(),
        schedule = schedule
    )

    private fun activeNowSchedule(): RuleSchedule {
        val now = Calendar.getInstance()
        val currentMinute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val start = (currentMinute - 5).coerceAtLeast(0)
        val end = (currentMinute + 5).coerceAtMost(1439)
        return RuleSchedule(
            enabled = true,
            startMinuteOfDay = start,
            endMinuteOfDay = end,
            days = WeekDay.entries.toList()
        )
    }
}
