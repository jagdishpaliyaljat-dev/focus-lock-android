package com.focuslock.util

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import timber.log.Timber

/**
 * Safe helper for syncing Do Not Disturb (Priority mode — preserving calls & alarms)
 * during active Study / Deep Focus sessions.
 */
object DndHelper {

    fun hasDndAccess(context: Context): Boolean {
        return runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return false
            nm.isNotificationPolicyAccessGranted
        }.getOrDefault(false)
    }

    fun openDndAccessSettings(context: Context): Boolean {
        return PermissionUtils.safeStartActivity(
            context,
            Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
    }

    fun setStudyDndActive(context: Context, active: Boolean) {
        if (!hasDndAccess(context)) return
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val desired = if (active) {
                NotificationManager.INTERRUPTION_FILTER_PRIORITY
            } else {
                NotificationManager.INTERRUPTION_FILTER_ALL
            }
            if (nm.currentInterruptionFilter != desired) {
                nm.setInterruptionFilter(desired)
            }
        }.onFailure { Timber.w(it, "Could not update DND state") }
    }
}
