package com.focuslock.service.security

import com.focuslock.domain.model.Rule
import com.focuslock.domain.model.RuleSchedule
import com.focuslock.domain.model.RuleTriggerType
import com.focuslock.domain.model.Settings
import com.focuslock.domain.model.WeekDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PolicyGuardTest {

    @Test
    fun detectsOvernightScheduleNarrowingAsWeakening() {
        val old = baseRule(schedule = RuleSchedule(enabled = true, startMinuteOfDay = 22 * 60, endMinuteOfDay = 6 * 60, days = WeekDay.entries))
        val new = old.copy(schedule = old.schedule.copy(startMinuteOfDay = 23 * 60, endMinuteOfDay = 6 * 60))

        assertEquals(481, PolicyGuard.scheduleDurationMinutes(old.schedule))
        assertEquals(421, PolicyGuard.scheduleDurationMinutes(new.schedule))
        assertTrue(PolicyGuard.isWeakening(old, new))
    }

    @Test
    fun detectsAppSwapEvenWhenListSizeIsUnchanged() {
        val old = baseRule(apps = listOf("com.instagram.android", "com.google.android.youtube"))
        val swapped = old.copy(blockedAppPackages = listOf("com.android.calculator2", "com.google.android.youtube"))

        assertTrue(PolicyGuard.isWeakening(old, swapped))
    }

    @Test
    fun addingExtraBlockedAppIsNotWeakening() {
        val old = baseRule(apps = listOf("com.instagram.android"))
        val stricter = old.copy(blockedAppPackages = listOf("com.instagram.android", "com.reddit.frontpage"))

        assertFalse(PolicyGuard.isWeakening(old, stricter))
    }

    @Test
    fun detectsScheduleOnlyDowngradeToLocationAsWeakening() {
        val old = baseRule(triggerType = RuleTriggerType.SCHEDULE_ONLY)
        val downgraded = old.copy(triggerType = RuleTriggerType.LOCATION_OR_WIFI)

        assertTrue(PolicyGuard.isWeakening(old, downgraded))
    }

    @Test
    fun handlesOvernightUnlockWindow() {
        val settings = Settings(unlockWindowStartMinuteOfDay = 23 * 60, unlockWindowEndMinuteOfDay = 1 * 60)
        assertTrue(PolicyGuard.canModifySettings(settings, 23 * 60 + 30))
        assertTrue(PolicyGuard.canModifySettings(settings, 30))
        assertFalse(PolicyGuard.canModifySettings(settings, 12 * 60))
    }

    @Test
    fun detectsAllowlistDowngradeAndAddingAllowedAppAsWeakening() {
        val allowlist = baseRule(apps = listOf("com.adobe.reader"))
            .copy(ruleMode = com.focuslock.domain.model.RuleMode.ALLOWLIST)
        val downgraded = allowlist.copy(ruleMode = com.focuslock.domain.model.RuleMode.BLOCKLIST)
        val expanded = allowlist.copy(blockedAppPackages = listOf("com.adobe.reader", "com.instagram.android"))

        assertTrue(PolicyGuard.isWeakening(allowlist, downgraded))
        assertTrue(PolicyGuard.isWeakening(allowlist, expanded))
    }

    @Test
    fun settingsIsInUnlockWindowSupportsOvernight() {
        val sameDay = Settings(unlockWindowStartMinuteOfDay = 20 * 60, unlockWindowEndMinuteOfDay = 20 * 60 + 30)
        assertTrue(sameDay.isInUnlockWindow(20 * 60 + 15))
        assertFalse(sameDay.isInUnlockWindow(21 * 60))
        assertEquals("20:00–20:30", sameDay.getUnlockWindowDisplay())

        val overnight = Settings(unlockWindowStartMinuteOfDay = 23 * 60 + 30, unlockWindowEndMinuteOfDay = 30)
        assertTrue(overnight.isInUnlockWindow(23 * 60 + 45))
        assertTrue(overnight.isInUnlockWindow(15))
        assertFalse(overnight.isInUnlockWindow(12 * 60))
        assertEquals("23:30–00:30 (+1d)", overnight.getUnlockWindowDisplay())
    }

    @Test
    fun radiusIncreaseAllowedAndDecreaseBlocked() {
        val old = baseRule() // radius = 50
        val bigger = old.copy(radiusMeters = 100)
        val smaller = old.copy(radiusMeters = 25)

        assertFalse(PolicyGuard.isWeakening(old, bigger))
        assertTrue(PolicyGuard.isWeakening(old, smaller))
    }

    @Test
    fun movingLocationPinOrRemovingWifiIsWeakeningButAddingWifiIsAllowed() {
        val old = baseRule().copy(wifiSsid = null)
        val addedWifi = old.copy(wifiSsid = "Office_WiFi")
        val movedPin = old.copy(latitude = 28.61, longitude = 77.21)

        assertFalse(PolicyGuard.isWeakening(old, addedWifi))
        assertTrue(PolicyGuard.isWeakening(old, movedPin))

        val withWifi = baseRule().copy(wifiSsid = "Office_WiFi")
        assertTrue(PolicyGuard.isWeakening(withWifi, withWifi.copy(wifiSsid = null)))
        assertTrue(PolicyGuard.isWeakening(withWifi, withWifi.copy(wifiSsid = "Home_WiFi")))
        assertFalse(PolicyGuard.isWeakening(withWifi, withWifi.copy(wifiSsid = "office_wifi")))
    }

    @Test
    fun scheduleExtensionAllowedAndShiftOrNarrowingBlocked() {
        val old = baseRule(schedule = RuleSchedule(enabled = true, startMinuteOfDay = 9 * 60, endMinuteOfDay = 17 * 60, days = listOf(WeekDay.MONDAY, WeekDay.TUESDAY)))
        val extended = old.copy(schedule = old.schedule.copy(startMinuteOfDay = 8 * 60, endMinuteOfDay = 19 * 60, days = WeekDay.entries))
        val shiftedLonger = old.copy(schedule = old.schedule.copy(startMinuteOfDay = 0, endMinuteOfDay = 9 * 60))
        val narrowed = old.copy(schedule = old.schedule.copy(startMinuteOfDay = 9 * 60, endMinuteOfDay = 16 * 60))
        val alwaysOn = old.copy(schedule = old.schedule.copy(enabled = false))

        assertFalse(PolicyGuard.isWeakening(old, extended))
        assertFalse(PolicyGuard.isWeakening(old, alwaysOn))
        assertTrue("Shifting a window even with longer duration drops locked minutes", PolicyGuard.isWeakening(old, shiftedLonger))
        assertTrue(PolicyGuard.isWeakening(old, narrowed))
    }

    @Test
    fun overnightScheduleExtensionAllowed() {
        val old = baseRule(schedule = RuleSchedule(enabled = true, startMinuteOfDay = 22 * 60, endMinuteOfDay = 6 * 60, days = WeekDay.entries))
        val extended = old.copy(schedule = old.schedule.copy(startMinuteOfDay = 21 * 60, endMinuteOfDay = 7 * 60))

        assertFalse(PolicyGuard.isWeakening(old, extended))
    }

    @Test
    fun addingDomainsKeywordsAndUpgradingToScheduleOnlyAllowed() {
        val old = baseRule(triggerType = RuleTriggerType.LOCATION_OR_WIFI)
        val stricter = old.copy(
            triggerType = RuleTriggerType.SCHEDULE_ONLY,
            blockedDomains = old.blockedDomains + "reddit.com",
            blockedKeywords = old.blockedKeywords + "shorts"
        )
        assertFalse(PolicyGuard.isWeakening(old, stricter))
    }

    private fun baseRule(
        apps: List<String> = listOf("com.instagram.android"),
        triggerType: RuleTriggerType = RuleTriggerType.LOCATION_OR_WIFI,
        schedule: RuleSchedule = RuleSchedule(enabled = true, startMinuteOfDay = 9 * 60, endMinuteOfDay = 17 * 60, days = WeekDay.entries)
    ) = Rule(
        name = "Test",
        latitude = 28.6,
        longitude = 77.2,
        radiusMeters = 50,
        wifiSsid = null,
        blockedAppPackages = apps,
        blockedDomains = listOf("instagram.com"),
        blockedKeywords = listOf("reels"),
        triggerType = triggerType,
        schedule = schedule
    )
}
