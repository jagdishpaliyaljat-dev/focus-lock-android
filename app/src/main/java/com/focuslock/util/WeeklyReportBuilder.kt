package com.focuslock.util

import com.focuslock.service.security.StudySessionRecord
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pure JVM formatter producing a clean shareable Weekly Study & Focus Report
 * suitable for sharing via WhatsApp, Notes, or an accountability partner.
 */
object WeeklyReportBuilder {

    fun buildReport(
        streakDays: Int,
        blockedThisWeek: Int,
        studySessions: List<StudySessionRecord>,
        nowEpochMs: Long = System.currentTimeMillis()
    ): String {
        val sevenDaysAgo = nowEpochMs - 7L * 24 * 60 * 60 * 1000
        val recentSessions = studySessions.filter { it.endedAtEpochMs >= sevenDaysAgo }
        val totalMinutes = recentSessions.sumOf { it.minutes }
        val hours = totalMinutes / 60
        val remMin = totalMinutes % 60
        val dateLabel = SimpleDateFormat("d MMM yyyy", Locale.ENGLISH).format(Date(nowEpochMs))

        val bySubject = recentSessions
            .groupBy { it.subject.ifBlank { "General Study" } }
            .mapValues { (_, list) -> list.sumOf { it.minutes } }
            .entries
            .sortedByDescending { it.value }

        return buildString {
            appendLine("Focus Lock — Weekly Study Report ($dateLabel)")
            appendLine("--------------------------------")
            appendLine("Study time (7d): ${hours}h ${remMin}m (${recentSessions.size} sessions)")
            appendLine("Current streak: $streakDays days")
            appendLine("Distractions blocked (7d): $blockedThisWeek")
            if (bySubject.isNotEmpty()) {
                appendLine()
                appendLine("By subject:")
                bySubject.take(6).forEach { (subject, mins) ->
                    appendLine("• $subject: ${mins / 60}h ${mins % 60}m")
                }
            }
            appendLine()
            append("Stay consistent. Zero distractions.")
        }
    }
}
