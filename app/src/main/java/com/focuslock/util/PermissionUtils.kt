package com.focuslock.util

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.focuslock.service.BlockingAccessibilityService

object PermissionUtils {
    fun isAccessibilityEnabled(context: Context): Boolean {
        return runCatching {
            val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
                ?: return false
            val enabled = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            val expected = ComponentName(context, BlockingAccessibilityService::class.java).flattenToString()
            enabled.any {
                val id = it.id
                id == expected || (id.startsWith("${context.packageName}/") && id.endsWith("/.service.BlockingAccessibilityService"))
            }
        }.getOrDefault(false)
    }

    fun isUsageAccessGranted(context: Context): Boolean {
        return try {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? android.app.AppOpsManager
                ?: return false
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(
                    android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(),
                    context.packageName
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(),
                    context.packageName
                )
            }
            mode == android.app.AppOpsManager.MODE_ALLOWED
        } catch (_: Throwable) {
            false
        }
    }

    fun hasBackgroundLocation(context: Context): Boolean {
        val fine = hasFineLocation(context)
        val bg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
        } else true
        return fine && bg
    }

    fun hasFineLocation(context: Context): Boolean =
        runCatching {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

    fun hasCoarseLocation(context: Context): Boolean =
        runCatching {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

    fun hasOnlyCoarseLocation(context: Context): Boolean =
        hasCoarseLocation(context) && !hasFineLocation(context)

    fun isLocationServicesEnabled(context: Context): Boolean {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return runCatching { LocationManagerCompat.isLocationEnabled(lm) }.getOrDefault(false)
    }

    fun isLocationFullyReady(context: Context): Boolean =
        hasBackgroundLocation(context) && isLocationServicesEnabled(context)

    fun appSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))

    fun locationSourceSettingsIntent(): Intent =
        Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)

    fun hasUsageAccess(context: Context): Boolean = isUsageAccessGranted(context)

    fun hasOverlayPermission(context: Context): Boolean =
        runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)

    fun isBatteryOptimizationIgnored(context: Context): Boolean {
        return runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
                ?: return false
            pm.isIgnoringBatteryOptimizations(context.packageName)
        }.getOrDefault(false)
    }

    fun safeStartActivity(
        context: Context,
        intent: Intent,
        fallback: Intent? = null
    ): Boolean {
        val primaryOk = runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        if (primaryOk) return true
        if (fallback != null) {
            return runCatching {
                context.startActivity(fallback)
                true
            }.getOrDefault(false)
        }
        return false
    }

    /**
     * Opens the direct "Ignore battery optimizations" dialog when possible, falling back
     * gracefully to the system list, Focus Lock's App Info page, and finally general Settings.
     */
    fun openBatteryOptimizationSettings(context: Context): Boolean {
        val intents = buildList {
            if (!isBatteryOptimizationIgnored(context)) {
                add(
                    Intent(
                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:${context.packageName}")
                    )
                )
            }
            add(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            add(appSettingsIntent(context))
            add(Intent(Settings.ACTION_SETTINGS))
        }
        for (intent in intents) {
            if (safeStartActivity(context, intent)) return true
        }
        return false
    }
}
