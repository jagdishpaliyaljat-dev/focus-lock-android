package com.focuslock.domain.model

/**
 * One-tap study & bedtime presets so students can activate a complete
 * distraction-free routine in seconds without manual setup.
 */
object StudyPresets {
    fun nightSleepShieldRule(): Rule = Rule(
        name = "Night Sleep Shield",
        latitude = 0.0,
        longitude = 0.0,
        radiusMeters = 15,
        wifiSsid = null,
        blockedAppPackages = (
            AppCategories.SOCIAL.packages +
                AppCategories.SHORT_VIDEO.packages +
                AppCategories.OTT_VIDEO.packages +
                AppCategories.GAMES.packages +
                AppCategories.MESSAGING_FORUMS.packages
            ).toList().sorted(),
        blockedDomains = listOf("instagram.com", "facebook.com", "reddit.com", "x.com", "twitter.com", "netflix.com"),
        blockedKeywords = listOf("reels", "shorts"),
        schedule = RuleSchedule(
            enabled = true,
            startMinuteOfDay = 22 * 60 + 30, // 22:30
            endMinuteOfDay = 6 * 60 + 30,    // 06:30
            days = WeekDay.entries
        ),
        isEnabled = true,
        triggerType = RuleTriggerType.SCHEDULE_ONLY,
        ruleMode = RuleMode.BLOCKLIST
    )

    val STUDY_SUBJECTS: List<String> = listOf(
        "Physics",
        "Maths",
        "Chemistry",
        "Biology",
        "Mock Test",
        "Revision",
        "Coding",
        "Reading"
    )
}
