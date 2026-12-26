package com.focuslock.service.security

import com.focuslock.domain.model.Rule
import com.focuslock.domain.model.RuleMode
import com.focuslock.domain.model.RuleSchedule
import com.focuslock.domain.model.RuleTriggerType
import com.focuslock.domain.model.Settings
import java.util.Calendar

object PolicyGuard {

    fun canModifySettings(settings: Settings, nowMinuteOfDay: Int = currentMinute()): Boolean {
        val start = settings.unlockWindowStartMinuteOfDay.coerceIn(0, 1439)
        val end = settings.unlockWindowEndMinuteOfDay.coerceIn(0, 1439)
        val minute = nowMinuteOfDay.coerceIn(0, 1439)
        return if (start <= end) {
            minute in start..end
        } else {
            minute >= start || minute <= end
        }
    }

    fun isWeakening(old: Rule, new: Rule): Boolean {
        // Turning off an active rule weakens protection.
        if (old.isEnabled && !new.isEnabled) return true

        // Downgrading from strict Study Room ALLOWLIST mode to BLOCKLIST weakens protection.
        if (old.ruleMode == RuleMode.ALLOWLIST && new.ruleMode == RuleMode.BLOCKLIST) return true

        val oldApps = old.blockedAppPackages.map { it.trim() }.filter { it.isNotBlank() }.toSet()
        val newApps = new.blockedAppPackages.map { it.trim() }.filter { it.isNotBlank() }.toSet()
        if (old.ruleMode == RuleMode.ALLOWLIST && new.ruleMode == RuleMode.ALLOWLIST) {
            // In ALLOWLIST mode, adding any new allowed app weakens focus protection.
            if ((newApps - oldApps).isNotEmpty()) return true
        } else {
            // In BLOCKLIST mode, removing any blocked app (not just reducing size) weakens protection.
            if ((oldApps - newApps).isNotEmpty()) return true
        }

        val oldDomains = old.blockedDomains.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
        val newDomains = new.blockedDomains.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
        if ((oldDomains - newDomains).isNotEmpty()) return true

        val oldKeywords = old.blockedKeywords.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
        val newKeywords = new.blockedKeywords.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
        if ((oldKeywords - newKeywords).isNotEmpty()) return true

        // Going from always-anywhere schedule rule to location-restricted rule weakens protection.
        if (old.triggerType == RuleTriggerType.SCHEDULE_ONLY &&
            new.triggerType != RuleTriggerType.SCHEDULE_ONLY
        ) return true

        // Narrowing schedule or removing any active day weakens protection.
        if (!old.schedule.enabled && new.schedule.enabled) return true
        val oldDays = old.schedule.days.toSet()
        val newDays = new.schedule.days.toSet()
        if (old.schedule.enabled && new.schedule.enabled) {
            if ((oldDays - newDays).isNotEmpty()) return true
            if (scheduleDurationMinutes(new.schedule) < scheduleDurationMinutes(old.schedule)) return true
        }

        return false
    }

    /** Duration of a schedule window in minutes, supporting overnight windows (e.g. 22:00 -> 06:00). */
    fun scheduleDurationMinutes(schedule: RuleSchedule): Int {
        if (!schedule.enabled) return 24 * 60
        val start = schedule.startMinuteOfDay.coerceIn(0, 1439)
        val end = schedule.endMinuteOfDay.coerceIn(0, 1439)
        return if (start <= end) {
            (end - start) + 1
        } else {
            (1440 - start) + end + 1
        }
    }

    fun weakeningDelayMs(): Long = 24L * 60 * 60 * 1000 // 24h (spec allows 24-48h)

    fun isWeakeningPending(rule: Rule, nowMs: Long = System.currentTimeMillis()): Boolean {
        val weakenedAt = rule.weakenedAt ?: return false
        return nowMs - weakenedAt < weakeningDelayMs()
    }

    private fun currentMinute(): Int {
        val now = Calendar.getInstance()
        return now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
    }
}
