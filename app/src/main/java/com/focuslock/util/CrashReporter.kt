package com.focuslock.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import com.focuslock.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Lightweight local crash logger that persists the latest uncaught exception
 * into app-private storage so users can copy and share exact stack traces
 * from device-specific crashes without needing ADB or a PC.
 */
object CrashReporter {

    private const val CRASH_FILE_NAME = "last_crash.txt"
    private const val MAX_REPORT_CHARS = 16_000

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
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
                saveReport(crashFile(appContext), report)
            } catch (_: Throwable) {
                // Never mask the original crash.
            } finally {
                previous?.uncaughtException(thread, throwable)
            }
        }
    }

    fun readLastCrash(context: Context): String? {
        return runCatching {
            val file = crashFile(context.applicationContext)
            if (!file.exists()) return null
            file.readText().takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    fun clearLastCrash(context: Context) {
        runCatching {
            val file = crashFile(context.applicationContext)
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
