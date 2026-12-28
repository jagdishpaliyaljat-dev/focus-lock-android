package com.focuslock.util

import android.app.Activity
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import com.focuslock.BuildConfig
import com.focuslock.presentation.ui.CrashReportActivity
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Lightweight local crash logger that persists the latest uncaught exception
 * into app-private storage and opens an isolated plain-Android CrashReportActivity
 * (:crash process) so users can always copy exact stack traces even if Compose,
 * Hilt, Room, or DataStore crash immediately on launch.
 */
object CrashReporter {

    private const val CRASH_FILE_NAME = "last_crash.txt"
    private const val MAX_REPORT_CHARS = 16_000

    @Volatile
    private var installed = false

    fun isCrashProcess(context: Context): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                Application.getProcessName().endsWith(":crash")
            } else {
                false
            }
        }.getOrDefault(false)
    }

    fun install(context: Context) {
        if (installed || isCrashProcess(context)) return
        installed = true
        val safeContext = context.applicationContext ?: context
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            var savedReport: String? = null
            try {
                val report = formatReport(
                    threadName = thread.name,
                    throwable = throwable,
                    appId = BuildConfig.APPLICATION_ID,
                    versionName = BuildConfig.VERSION_NAME,
                    versionCode = BuildConfig.VERSION_CODE,
                    manufacturer = Build.MANUFACTURER ?: "unknown",
                    model = Build.MODEL ?: "unknown",
                    androidRelease = Build.VERSION.RELEASE ?: "unknown",
                    sdkInt = Build.VERSION.SDK_INT,
                    timestampMs = System.currentTimeMillis()
                )
                savedReport = report
                val target = crashFile(context.applicationContext ?: safeContext)
                saveReport(target, report)
            } catch (_: Throwable) {
                // Never mask the original crash.
            }
            try {
                if (savedReport != null) {
                    launchCrashScreen(context.applicationContext ?: safeContext, savedReport)
                }
            } catch (_: Throwable) {
                // System may block background startActivity; report stays persisted on disk.
            } finally {
                previous?.uncaughtException(thread, throwable)
            }
        }
    }

    fun launchCrashScreen(context: Context, report: String) {
        val intent = Intent(context, CrashReportActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            putExtra(CrashReportActivity.EXTRA_REPORT, report.take(MAX_REPORT_CHARS))
        }
        if (context is Activity) {
            context.startActivity(intent)
        } else {
            context.startActivity(intent)
        }
    }

    fun readLastCrash(context: Context): String? {
        return runCatching {
            val file = crashFile(context.applicationContext ?: context)
            if (!file.exists()) return null
            file.readText().takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    fun clearLastCrash(context: Context) {
        runCatching {
            val file = crashFile(context.applicationContext ?: context)
            if (file.exists()) file.delete()
        }
    }

    fun copyToClipboard(context: Context, text: String): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                ?: return false
            cm.setPrimaryClip(ClipData.newPlainText("Focus Lock crash report", text))
            true
        }.getOrDefault(false)
    }

    private fun crashFile(context: Context): File = File(context.filesDir, CRASH_FILE_NAME)

    internal fun saveReport(target: File, report: String) {
        target.parentFile?.mkdirs()
        val trimmed = if (report.length > MAX_REPORT_CHARS) {
            report.take(MAX_REPORT_CHARS) + "\n... [truncated]"
        } else {
            report
        }
        target.writeText(trimmed)
    }

    internal fun formatReport(
        threadName: String,
        throwable: Throwable,
        appId: String,
        versionName: String,
        versionCode: Int,
        manufacturer: String,
        model: String,
        androidRelease: String,
        sdkInt: Int,
        timestampMs: Long
    ): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val stackTrace = StringWriter().use { sw ->
            PrintWriter(sw).use { pw ->
                throwable.printStackTrace(pw)
                pw.flush()
            }
            sw.toString()
        }
        return buildString {
            appendLine("Focus Lock Crash Report")
            appendLine("Time: ${formatter.format(Date(timestampMs))}")
            appendLine("App: $appId $versionName ($versionCode)")
            appendLine("Device: $manufacturer $model | Android $androidRelease (API $sdkInt)")
            appendLine("Thread: $threadName")
            appendLine("Exception: ${throwable::class.java.name}: ${throwable.message ?: ""}")
            appendLine("---")
            append(stackTrace)
        }.trimEnd()
    }
}
