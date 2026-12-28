package com.focuslock.domain.model

import org.junit.Assert.assertTrue
import org.junit.Test

class AppCategoriesTest {

    @Test
    fun resolvesPackagesAcrossMultipleCategories() {
        val pkgs = AppCategories.packagesFor(listOf("social", "games"))
        assertTrue("com.instagram.android" in pkgs)
        assertTrue("com.pubg.imobile" in pkgs)
    }

    @Test
    fun nightSleepShieldIsOvernightScheduleOnly() {
        val rule = StudyPresets.nightSleepShieldRule()
        assertTrue(rule.triggerType == RuleTriggerType.SCHEDULE_ONLY)
        assertTrue(rule.schedule.startMinuteOfDay > rule.schedule.endMinuteOfDay)
        assertTrue(rule.blockedAppPackages.isNotEmpty())
    }
}
