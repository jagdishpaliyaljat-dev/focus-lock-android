package com.focuslock.presentation.ui.launcher

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import com.focuslock.domain.model.AppInfo
import com.focuslock.presentation.ui.MainActivity
import com.focuslock.service.security.StudySessionRecord
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Single row model shown in the minimal text-only Student Launcher. */
data class LauncherAppItem(
    val packageName: String,
    val label: String,
    val isPinned: Boolean = false,
    val isBlocked: Boolean = false,
    val isEssential: Boolean = false
)

/** Result of filtering the text-only app drawer against live location/time/limit blocks. */
data class DrawerFilterResult(
    val items: List<LauncherAppItem>,
    val totalHiddenCount: Int,
    val queryMatchedHidden: Boolean
)

object StudentLauncherHelper {
    const val STYLE_IOS = "IOS"
    const val STYLE_TEXT_MINIMAL = "TEXT_MINIMAL"
    const val MAX_PINNED_APPS = 6
    const val MAX_IOS_HOME_APPS = 8

    fun normalizeLauncherStyle(raw: String): String =
        if (raw == STYLE_TEXT_MINIMAL) STYLE_TEXT_MINIMAL else STYLE_IOS

    fun maxHomeAppsForStyle(style: String): Int =
        if (normalizeLauncherStyle(style) == STYLE_IOS) MAX_IOS_HOME_APPS else MAX_PINNED_APPS

    private val PREFERRED_DEFAULT_KEYWORDS = listOf(
        "notes", "keep", "notion", "obsidian", "classroom",
        "docs", "drive", "pdf", "acrobat", "calculator",
        "calendar", "dialer", "phone", "contacts"
    )

    fun isDefaultLauncher(context: Context): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = runCatching {
            context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }.getOrNull()
        return resolved?.activityInfo?.packageName == context.packageName
    }

    /** Opens Android's system chooser/settings to pick Focus Lock as the default Home app. */
    fun createDefaultLauncherIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_HOME)) {
                return roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME)
            }
        }
        return Intent(Settings.ACTION_HOME_SETTINGS)
    }

    fun openDefaultLauncherSettings(context: Context) {
        val intent = Intent(Settings.ACTION_HOME_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
            .onFailure {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
    }

    fun openLauncherPreview(context: Context) {
        runCatching {
            val intent = Intent(context, StudentLauncherActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            context.startActivity(intent)
        }
    }

    fun openFocusLockApp(context: Context) {
        runCatching {
            val intent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            context.startActivity(intent)
        }
    }

    fun launchApp(context: Context, packageName: String): Boolean {
        return runCatching {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
                ?: return false
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }

    fun openDialer(context: Context) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun openCamera(context: Context) {
        runCatching {
            context.startActivity(
                Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun openClock(context: Context) {
        runCatching {
            context.startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun openAppInfo(context: Context, packageName: String) {
        runCatching {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:$packageName")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    /** Returns days remaining until [examDateIso] (`YYYY-MM-DD`), or null if unset/invalid. */
    fun computeDaysUntilExam(examDateIso: String, today: LocalDate = LocalDate.now()): Long? {
        val raw = examDateIso.trim()
        if (raw.isBlank()) return null
        val target = runCatching { LocalDate.parse(raw) }.getOrNull() ?: return null
        return ChronoUnit.DAYS.between(today, target)
    }

    fun formatExamCountdown(examName: String, examDateIso: String, today: LocalDate = LocalDate.now()): String? {
        val cleanName = examName.trim()
        val days = computeDaysUntilExam(examDateIso, today) ?: return null
        val label = if (cleanName.isNotBlank()) cleanName else "Exam"
        return when {
            days > 1L -> "$label · $days days left"
            days == 1L -> "$label · Tomorrow"
            days == 0L -> "$label · Today"
            else -> "$label · Completed"
        }
    }

    fun formatClock(hour24: Int, minute: Int, is24Hour: Boolean): String {
        val h = hour24.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)
        return if (is24Hour) {
            String.format(Locale.US, "%02d:%02d", h, m)
        } else {
            val hour12 = when {
                h == 0 -> 12
                h > 12 -> h - 12
                else -> h
            }
            String.format(Locale.US, "%d:%02d", hour12, m)
        }
    }

    /** Formats total studied minutes cleanly: "0m", "45m", "2h", "3h 20m". */
    fun formatStudyTotal(totalMinutes: Int): String {
        val safe = totalMinutes.coerceAtLeast(0)
        val hours = safe / 60
        val mins = safe % 60
        return when {
            hours == 0 -> "${mins}m"
            mins == 0 -> "${hours}h"
            else -> "${hours}h ${mins}m"
        }
    }

    /** Formats Pomodoro countdown seconds as `MM:SS`. */
    fun formatPomodoroCountdown(remainingSeconds: Int): String {
        val safe = remainingSeconds.coerceAtLeast(0)
        return String.format(Locale.US, "%02d:%02d", safe / 60, safe % 60)
    }

    /** Sums study session minutes completed on [today] in the given [zoneId]. */
    fun sumTodayStudyMinutes(
        records: List<StudySessionRecord>,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Int {
        var total = 0
        for (record in records) {
            val recordDate = Instant.ofEpochMilli(record.endedAtEpochMs).atZone(zoneId).toLocalDate()
            if (recordDate == today) {
                total += record.minutes.coerceAtLeast(0)
            }
        }
        return total
    }

    /** Groups [today]'s completed study minutes by subject, sorted descending by time. */
    fun summarizeTodayBySubject(
        records: List<StudySessionRecord>,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<Pair<String, Int>> {
        val totals = LinkedHashMap<String, Int>()
        for (record in records) {
            val recordDate = Instant.ofEpochMilli(record.endedAtEpochMs).atZone(zoneId).toLocalDate()
            if (recordDate == today) {
                val subject = record.subject.trim().ifBlank { "General Study" }
                totals[subject] = (totals[subject] ?: 0) + record.minutes.coerceAtLeast(0)
            }
        }
        return totals.entries
            .filter { it.value > 0 }
            .sortedByDescending { it.value }
            .map { it.key to it.value }
    }

    fun openCalculator(context: Context): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_APP_CALCULATOR)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    /** Picks calm, study-friendly default pinned apps when the user hasn't customized pins yet. */
    fun pickDefaultPinnedPackages(apps: List<AppInfo>, maxCount: Int = MAX_PINNED_APPS): List<String> {
        if (apps.isEmpty()) return emptyList()
        val matched = mutableListOf<String>()
        for (keyword in PREFERRED_DEFAULT_KEYWORDS) {
            val candidate = apps.firstOrNull { app ->
                app.packageName !in matched &&
                    (app.label.lowercase().contains(keyword) || app.packageName.lowercase().contains(keyword))
            }
            if (candidate != null) matched.add(candidate.packageName)
            if (matched.size >= maxCount) break
        }
        return matched
    }

    /**
     * Builds the minimal text-only drawer list.
     * - When [hideBlocked] is true, blocked distracting apps are omitted completely (and never searchable).
     * - Reports [DrawerFilterResult.queryMatchedHidden] so the UI can show a calm non-clickable notice
     *   when a user searches for an app that is currently locked by location, time, or daily limit.
     * - Essential system apps (phone, settings, keyboard, etc.) are never hidden or marked blocked.
     */
    fun buildDrawerItems(
        apps: List<AppInfo>,
        pinnedPackages: Set<String>,
        query: String,
        isBlockedCheck: (String) -> Boolean,
        isEssentialCheck: (String) -> Boolean,
        hideBlocked: Boolean
    ): DrawerFilterResult {
        val q = query.trim().lowercase()
        var hiddenCount = 0
        var matchedHidden = false
        val items = mutableListOf<LauncherAppItem>()

        for (app in apps) {
            val essential = isEssentialCheck(app.packageName)
            val blocked = !essential && isBlockedCheck(app.packageName)
            val matchesQuery = q.isBlank() ||
                app.label.lowercase().contains(q) ||
                app.packageName.lowercase().contains(q)

            if (blocked && hideBlocked) {
                hiddenCount++
                if (q.isNotBlank() && matchesQuery) {
                    matchedHidden = true
                }
                continue
            }
            if (!matchesQuery) continue

            items.add(
                LauncherAppItem(
                    packageName = app.packageName,
                    label = app.label,
                    isPinned = app.packageName in pinnedPackages,
                    isBlocked = blocked,
                    isEssential = essential
                )
            )
        }

        val sorted = items.sortedBy { it.label.lowercase() }
        return DrawerFilterResult(
            items = sorted,
            totalHiddenCount = hiddenCount,
            queryMatchedHidden = matchedHidden
        )
    }

    /**
     * Builds the minimal text-only Home list (max 6 pinned apps).
     * - Blocked apps are ALWAYS omitted while blocked (whether by ALLOWLIST, BLOCKLIST,
     *   location, schedule, Bedtime, Pomodoro Study, Quick Focus, or daily limits) when
     *   [hideBlocked] is true — without modifying the saved pin order.
     * - The moment a blocked app unlocks again, it automatically reappears in its original slot.
     */
    fun buildHomeItems(
        apps: List<AppInfo>,
        pinnedPackages: List<String>,
        allowlistActive: Boolean,
        isBlockedCheck: (String) -> Boolean,
        isEssentialCheck: (String) -> Boolean,
        hideBlocked: Boolean = true,
        maxCount: Int = MAX_PINNED_APPS
    ): List<LauncherAppItem> {
        val byPkg = apps.associateBy { it.packageName }
        if (allowlistActive) {
            return apps
                .filter { !isBlockedCheck(it.packageName) || isEssentialCheck(it.packageName) }
                .sortedWith(
                    compareByDescending<AppInfo> { it.packageName in pinnedPackages }
                        .thenBy { it.label.lowercase() }
                )
                .take(maxCount)
                .map { app ->
                    LauncherAppItem(
                        packageName = app.packageName,
                        label = app.label,
                        isPinned = app.packageName in pinnedPackages,
                        isBlocked = false,
                        isEssential = isEssentialCheck(app.packageName)
                    )
                }
        }

        val effectivePins = if (pinnedPackages.isNotEmpty()) {
            pinnedPackages
        } else {
            pickDefaultPinnedPackages(apps, maxCount)
        }

        return effectivePins
            .mapNotNull { pkg -> byPkg[pkg] }
            .distinctBy { it.packageName }
            .mapNotNull { app ->
                val essential = isEssentialCheck(app.packageName)
                val blocked = !essential && isBlockedCheck(app.packageName)
                if (blocked && hideBlocked) return@mapNotNull null
                LauncherAppItem(
                    packageName = app.packageName,
                    label = app.label,
                    isPinned = true,
                    isBlocked = blocked,
                    isEssential = essential
                )
            }
            .take(maxCount)
    }
}
