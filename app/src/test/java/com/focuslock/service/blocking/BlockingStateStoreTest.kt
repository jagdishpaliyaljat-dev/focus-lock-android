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

    @Test
    fun scheduleOnlyRuleBlocksWithoutLocation() {
        val rule = rule(
            name = "Sleep Lock",
            packages = listOf("com.google.android.youtube")
        ).copy(triggerType = com.focuslock.domain.model.RuleTriggerType.SCHEDULE_ONLY)

        val result = BlockingStateStore.computeBlocked(
            rules = listOf(rule),
            locationActiveIds = emptySet(),
            emergencyActive = false
        )

        assertTrue("com.google.android.youtube" in result.blockedPackages)
        assertEquals("Sleep Lock", result.reasons["com.google.android.youtube"])
    }

    @Test
    fun quickFocusBlocksEnabledRulesEvenOutsideLocation() {
        val rule = rule(name = "Office", packages = listOf("com.instagram.android"))

        val result = BlockingStateStore.computeBlocked(
            rules = listOf(rule),
            locationActiveIds = emptySet(),
            emergencyActive = false,
            quickFocusActive = true
        )

        assertTrue("com.instagram.android" in result.blockedPackages)
        assertEquals("Quick Focus", result.reasons["com.instagram.android"])
    }

    @Test
    fun allowlistStudyRoomOnlyPermitsAllowedAndEssentialApps() {
        val studyRule = rule(
            name = "Study Room",
            packages = listOf("com.adobe.reader", "com.google.android.keep")
        ).copy(ruleMode = com.focuslock.domain.model.RuleMode.ALLOWLIST)

        val result = BlockingStateStore.computeBlocked(
            rules = listOf(studyRule),
            locationActiveIds = setOf(studyRule.id),
            emergencyActive = false
        )

        assertTrue(result.allowlistActive)
        assertTrue("com.adobe.reader" in result.allowedPackages)
        assertFalse("com.instagram.android" in result.allowedPackages)
        assertTrue(BlockingStateStore.isEssentialPackage("com.google.android.dialer"))
        assertTrue(BlockingStateStore.isEssentialPackage("com.focuslock.debug"))
        assertFalse(BlockingStateStore.isEssentialPackage("com.instagram.android"))
    }

    @Test
    fun allowlistCombinedWithBlocklistUsesStrictestOutcome() {
        val allowRule = rule(
            name = "Study Room",
            packages = listOf("com.google.android.youtube", "com.google.android.keep")
        ).copy(ruleMode = com.focuslock.domain.model.RuleMode.ALLOWLIST)
        val blockRule = rule(
            name = "No Video",
            packages = listOf("com.google.android.youtube")
        ).copy(ruleMode = com.focuslock.domain.model.RuleMode.BLOCKLIST)

        val result = BlockingStateStore.computeBlocked(
            rules = listOf(allowRule, blockRule),
            locationActiveIds = setOf(allowRule.id, blockRule.id),
            emergencyActive = false
        )

        assertTrue(result.allowlistActive)
        assertTrue("com.google.android.youtube" in result.blockedPackages)
        assertTrue("com.google.android.keep" in result.allowedPackages)
    }

    @Test
    fun mockTestAndOfflineModeStatusPriority() {
        val now = 1_700_000_000_000L
        val mock = com.focuslock.service.study.MockTestEngine.startMock("JEE Main", 180, forceOffline = true, nowEpochMs = now)
        val (mockLabel, mockHint) = BlockingStateStore.computeStatusAndHint(
            activeRules = emptyList(),
            allowlistActive = false,
            bedtimeActive = true,
            bedtimeEndMinute = 390,
            pomodoroBreakActive = true,
            pomodoroState = com.focuslock.service.study.PomodoroState(),
            quickFocusRemainingMin = 0,
            quickFocusActive = false,
            examLockActive = false,
            mockTestState = mock,
            offlineBlockingNow = true,
            nowEpochMs = now
        )
        assertEquals("EXAM HALL · 3H", mockLabel)
        assertTrue(mockHint!!.contains("Zero-Internet"))

        val (offlineLabel, _) = BlockingStateStore.computeStatusAndHint(
            activeRules = emptyList(),
            allowlistActive = false,
            bedtimeActive = false,
            bedtimeEndMinute = 390,
            pomodoroBreakActive = false,
            pomodoroState = com.focuslock.service.study.PomodoroState(),
            quickFocusRemainingMin = 0,
            quickFocusActive = false,
            examLockActive = false,
            offlineBlockingNow = true,
            nowEpochMs = now
        )
        assertEquals("OFFLINE MODE", offlineLabel)
    }

    @Test
    fun zenModeAllowsOnlyCallsAndBlocksSettings() {
        assertTrue(BlockingStateStore.isCallOnlyAllowedPackage("com.google.android.dialer"))
        assertTrue(BlockingStateStore.isCallOnlyAllowedPackage("com.android.incallui"))
        assertTrue(BlockingStateStore.isCallOnlyAllowedPackage("com.android.emergency"))
        assertTrue(BlockingStateStore.isCallOnlyAllowedPackage("com.focuslock.debug"))
        assertFalse(BlockingStateStore.isCallOnlyAllowedPackage("com.android.settings"))
        assertFalse(BlockingStateStore.isCallOnlyAllowedPackage("com.samsung.android.settings"))
        assertFalse(BlockingStateStore.isCallOnlyAllowedPackage("com.google.android.calculator"))

        val now = 1_700_000_000_000L
        val zen = com.focuslock.service.study.MockTestEngine.startZenMode2h(nowEpochMs = now)
        val (label, hint) = BlockingStateStore.computeStatusAndHint(
            activeRules = emptyList(),
            allowlistActive = false,
            bedtimeActive = false,
            bedtimeEndMinute = 390,
            pomodoroBreakActive = true,
            pomodoroState = com.focuslock.service.study.PomodoroState(),
            quickFocusRemainingMin = 0,
            quickFocusActive = false,
            examLockActive = false,
            mockTestState = zen,
            offlineBlockingNow = true,
            nowEpochMs = now
        )
        assertEquals("ZEN MODE · 2H", label)
        assertTrue(hint!!.contains("Only calls"))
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
