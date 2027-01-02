package com.focuslock.service.study

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.provider.Settings
import android.view.View
import android.view.Window
import androidx.core.content.ContextCompat
import java.util.Locale

/**
 * Pure JVM policy & formatting logic for the 2-hour locked Grayscale Mode
 * triggered by double-tapping the Student Launcher Home screen.
 *
 * Once enabled, the lock cannot be disabled or changed until the full 2 hours expire.
 */
object GrayscaleHelper {
    const val GRAYSCALE_LOCK_DURATION_MS = 2L * 60L * 60L * 1000L // 2 hours
    const val DALTONIZER_ENABLED_KEY = "accessibility_display_daltonizer_enabled"
    const val DALTONIZER_MODE_KEY = "accessibility_display_daltonizer"
    const val DALTONIZER_MODE_MONOCHROMACY = 0

    fun isLocked(untilEpochMs: Long, nowEpochMs: Long = System.currentTimeMillis()): Boolean =
        untilEpochMs > 0L && nowEpochMs < untilEpochMs

    fun remainingSeconds(untilEpochMs: Long, nowEpochMs: Long = System.currentTimeMillis()): Long {
        if (!isLocked(untilEpochMs, nowEpochMs)) return 0L
        return ((untilEpochMs - nowEpochMs) + 999L) / 1_000L
    }

    /**
     * Strict 2-hour no-change rule:
     * - If already locked, returns [currentUntilEpochMs] unchanged (cannot cancel or reset).
     * - Otherwise locks grayscale ON for exactly 2 hours from [nowEpochMs].
     */
    fun nextLockUntil(currentUntilEpochMs: Long, nowEpochMs: Long = System.currentTimeMillis()): Long =
        if (isLocked(currentUntilEpochMs, nowEpochMs)) currentUntilEpochMs
        else nowEpochMs + GRAYSCALE_LOCK_DURATION_MS

    fun formatRemaining(remainingSeconds: Long): String {
        val safe = remainingSeconds.coerceAtLeast(0L)
        val hours = safe / 3600L
        val mins = (safe % 3600L) / 60L
        val secs = safe % 60L
        return when {
            hours > 0L && mins > 0L -> "${hours}h ${mins}m"
            hours > 0L -> "${hours}h"
            mins > 0L -> "${mins}m"
            else -> String.format(Locale.US, "%ds", secs)
        }
    }

    /**
     * Detects Android Settings pages that can turn off system Grayscale / Color correction
     * so Accessibility can block bypassing the active 2-hour lock.
     */
    fun isColorCorrectionSettingsScreen(className: String?, visibleTexts: List<String>): Boolean {
        val cls = className.orEmpty().lowercase(Locale.US)
        if (cls.contains("daltonizer") ||
            cls.contains("colorcorrection") ||
            cls.contains("colortransformation") ||
            cls.contains("grayscale") ||
            cls.contains("monochromacy") ||
            cls.contains("colorinversion")
        ) {
            return true
        }
        val joined = visibleTexts.joinToString(" ").lowercase(Locale.US)
        val hasTitle = joined.contains("color correction") ||
            joined.contains("colour correction") ||
            joined.contains("simulate color space") ||
            joined.contains("grayscale") ||
            joined.contains("greyscale") ||
            joined.contains("monochromacy") ||
            joined.contains("color adjustment")
        if (!hasTitle) return false
        return joined.contains("use color correction") ||
            joined.contains("use colour correction") ||
            joined.contains("correction mode") ||
            joined.contains("achromatopsia") ||
            joined.contains("deuteranomaly") ||
            joined.contains("protanomaly") ||
            joined.contains("tritanomaly") ||
            joined.contains("simulate color space") ||
            joined.contains("monochromacy") ||
            joined.contains("grayscale mode") ||
            joined.contains("turn off grayscale")
    }
}

/**
 * Android hardware-accelerated Grayscale applier:
 * - Always applies a true GPU ColorMatrix(saturation=0) filter to the Student Launcher window
 *   so double-tap works instantaneously with zero extra permissions.
 * - When WRITE_SECURE_SETTINGS is granted (via ADB), also toggles Android's system-wide
 *   Monochromacy display daltonizer across every app and enforces it for the full 2 hours.
 */
object SystemGrayscaleController {

    fun hasWriteSecureSettings(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_SECURE_SETTINGS
        ) == PackageManager.PERMISSION_GRANTED

    fun isSystemGrayscaleOn(context: Context): Boolean = runCatching {
        val enabled = Settings.Secure.getInt(
            context.contentResolver,
            GrayscaleHelper.DALTONIZER_ENABLED_KEY,
            0
        ) == 1
        val mode = Settings.Secure.getInt(
            context.contentResolver,
            GrayscaleHelper.DALTONIZER_MODE_KEY,
            -1
        )
        enabled && mode == GrayscaleHelper.DALTONIZER_MODE_MONOCHROMACY
    }.getOrDefault(false)

    fun setSystemGrayscale(context: Context, enabled: Boolean): Boolean {
        if (!hasWriteSecureSettings(context)) return false
        return runCatching {
            val resolver = context.contentResolver
            if (enabled) {
                Settings.Secure.putInt(
                    resolver,
                    GrayscaleHelper.DALTONIZER_MODE_KEY,
                    GrayscaleHelper.DALTONIZER_MODE_MONOCHROMACY
                )
                Settings.Secure.putInt(
                    resolver,
                    GrayscaleHelper.DALTONIZER_ENABLED_KEY,
                    1
                )
            } else {
                Settings.Secure.putInt(
                    resolver,
                    GrayscaleHelper.DALTONIZER_ENABLED_KEY,
                    0
                )
            }
            true
        }.getOrDefault(false)
    }

    /** Applies or clears a true GPU-accelerated desaturation filter over an Activity window. */
    fun applyWindowGrayscale(window: Window, enabled: Boolean) {
        val decor = window.decorView
        if (enabled) {
            val paint = Paint().apply {
                colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setToSaturation(0f) })
            }
            decor.setLayerType(View.LAYER_TYPE_HARDWARE, paint)
        } else {
            decor.setLayerType(View.LAYER_TYPE_NONE, null)
        }
    }
}
