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
        } else if (old.ruleMode == RuleMode.BLOCKLIST && new.ruleMode == RuleMode.BLOCKLIST) {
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

        // For location-based rules, shrinking radius, moving the pin, or removing/changing Wi-Fi weakens lock.
        if (old.triggerType == RuleTriggerType.LOCATION_OR_WIFI &&
            new.triggerType == RuleTriggerType.LOCATION_OR_WIFI
        ) {
            if (new.radiusMeters < old.radiusMeters) return true

            val oldHasCoords = (old.latitude != 0.0 || old.longitude != 0.0)
            if (oldHasCoords) {
                val movedLat = kotlin.math.abs(new.latitude - old.latitude) > 1e-6
                val movedLng = kotlin.math.abs(new.longitude - old.longitude) > 1e-6
                if (movedLat || movedLng) return true
            }

            val oldWifi = old.wifiSsid?.trim().orEmpty()
            val newWifi = new.wifiSsid?.trim().orEmpty()
            if (oldWifi.isNotEmpty() && !oldWifi.equals(newWifi, ignoreCase = true)) {
                return true
            }
        }

        // Enabling a schedule restriction on an always-active rule weakens protection.
        if (!old.schedule.enabled && new.schedule.enabled) return true
        // Every (day, minute) previously locked must remain locked (prevents shifting or narrowing windows).
        if (old.schedule.enabled && new.schedule.enabled) {
            if (!scheduleCoversAllMinutes(superset = new.schedule, subset = old.schedule)) return true
        }

        return false
    }

    /**
     * Returns true if every (day, minuteOfDay) active in [subset] is also active in [superset].
     * Correctly handles same-day, overnight, and cross-day rollover windows.
     */
    fun scheduleCoversAllMinutes(superset: RuleSchedule, subset: RuleSchedule): Boolean {
        if (!superset.enabled) return true
        if (!subset.enabled) return false
        for (day in com.focuslock.domain.model.WeekDay.entries) {
            for (minute in 0 until 1440) {
                if (subset.isActiveAt(day, minute) && !superset.isActiveAt(day, minute)) {
                    return false
                }
            }
        }
        return true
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

    const val COMMITMENT_PHRASE = "I choose my long-term goal over temporary distraction"

    fun isCommitmentMatch(typed: String): Boolean =
        typed.trim().equals(COMMITMENT_PHRASE, ignoreCase = true)

    fun isBedtimeActive(nowMinuteOfDay: Int, startMinute: Int, endMinute: Int): Boolean {
        val start = startMinute.coerceIn(0, 1439)
        val end = endMinute.coerceIn(0, 1439)
        val minute = nowMinuteOfDay.coerceIn(0, 1439)
        return if (start <= end) {
            minute in start..end
        } else {
            minute >= start || minute <= end
        }
    }

    fun isExamLockActive(examLockUntilEpochMs: Long, nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        val remaining = examLockUntilEpochMs - nowEpochMs
        // Reject implausible >90-day future timestamps caused by extreme backward clock shifts.
        return remaining in 1L..(90L * 24 * 60 * 60 * 1000)
    }

    private fun currentMinute(): Int {
        val now = Calendar.getInstance()
        return now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
    }
}
