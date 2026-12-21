package com.focuslock.receiver

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import timber.log.Timber

/**
 * Device Admin receiver used for uninstall protection while focus lock is active.
 */
class DeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        Timber.d("Device admin enabled")
    }

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        Timber.w("Device admin disable requested")
        return "Uninstall protection is active. Focus Lock can only be unlocked for uninstall once per month from Settings > Security."
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        Timber.w("Device admin disabled")
    }
}
