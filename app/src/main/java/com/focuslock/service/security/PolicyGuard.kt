package com.focuslock.service.security

import com.focuslock.domain.model.Rule
import com.focuslock.domain.model.Settings
import java.util.Calendar

object PolicyGuard {

    fun canModifySettings(settings: Settings, nowMinuteOfDay: Int = currentMinute()): Boolean {
        return nowMinuteOfDay in settings.unlockWindowStartMinuteOfDay..settings.unlockWindowEndMinuteOfDay
    }

    fun isWeakening(old: Rule, new: Rule): Boolean {
        if (old.isEnabled && !new.isEnabled) return true
        // Radius changes are constrained by UI/validation (max 10m). Do not block saves on radius tightening.
        if (new.blockedAppPackages.toSet().size < old.blockedAppPackages.toSet().size) return true
        if (new.blockedDomains.toSet().size < old.blockedDomains.toSet().size) return true
        if (old.schedule.enabled && !new.schedule.enabled) return true
        // Narrower schedule can also be weakening; simplified check.
        val oldMinutes = (old.schedule.endMinuteOfDay - old.schedule.startMinuteOfDay).coerceAtLeast(0)
        val newMinutes = (new.schedule.endMinuteOfDay - new.schedule.startMinuteOfDay).coerceAtLeast(0)
        if (newMinutes < oldMinutes) return true
        if (new.schedule.days.size < old.schedule.days.size) return true
        return false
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
