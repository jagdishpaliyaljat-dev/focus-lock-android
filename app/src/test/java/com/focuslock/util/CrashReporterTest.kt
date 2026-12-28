package com.focuslock.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class CrashReporterTest {

    @Test
    fun formatReportIncludesDeviceAppAndStackTrace() {
        val error = IllegalStateException("boom test error")
        val report = CrashReporter.formatReport(
            threadName = "main",
            throwable = error,
            appId = "com.focuslock.debug",
            versionName = "1.0.10-debug",
            versionCode = 11,
            manufacturer = "samsung",
            model = "SM-S921B",
            androidRelease = "15",
            sdkInt = 35,
            timestampMs = 1_766_930_000_000L
        )

        assertTrue(report.contains("Focus Lock Crash Report"))
        assertTrue(report.contains("com.focuslock.debug 1.0.10-debug (11)"))
        assertTrue(report.contains("samsung SM-S921B | Android 15 (API 35)"))
        assertTrue(report.contains("Thread: main"))
        assertTrue(report.contains("IllegalStateException: boom test error"))
    }

    @Test
    fun saveReportWritesAndTruncatesOversizedOutput() {
        val tempFile = Files.createTempFile("focuslock-crash-test", ".txt").toFile()
        try {
            val huge = "x".repeat(20_000)
            CrashReporter.saveReport(tempFile, huge)
            val saved = tempFile.readText()
            assertTrue(saved.endsWith("... [truncated]"))
            assertFalse(saved.length >= huge.length)
        } finally {
            tempFile.delete()
        }
    }
}
