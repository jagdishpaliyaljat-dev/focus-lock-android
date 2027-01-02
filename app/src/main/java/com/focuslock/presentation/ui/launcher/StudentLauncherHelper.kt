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
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Single row model shown in the minimal text-only Student Launcher. */
data class LauncherAppItem(
    val packageName: String,
    val label: String,
    val isPinned: Boolean = false,
    val isBlocked: Boolean = false,
    val isEssential: Boolean = false
)

object StudentLauncherHelper {
    const val MAX_PINNED_APPS = 6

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
            String.format("%02d:%02d", h, m)
        } else {
            val hour12 = when {
                h == 0 -> 12
                h > 12 -> h - 12
                else -> h
            }
            String.format("%d:%02d", hour12, m)
        }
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
     * - When [hideBlocked] is true, blocked distracting apps are omitted completely to break dopamine loops.
     * - Essential system apps (phone, settings, keyboard, etc.) are never marked blocked.
     */
    fun buildDrawerItems(
        apps: List<AppInfo>,
        pinnedPackages: Set<String>,
        query: String,
        isBlockedCheck: (String) -> Boolean,
        isEssentialCheck: (String) -> Boolean,
        hideBlocked: Boolean
    ): Pair<List<LauncherAppItem>, Int> {
        val q = query.trim().lowercase()
        var hiddenCount = 0
        val items = mutableListOf<LauncherAppItem>()

        for (app in apps) {
            val essential = isEssentialCheck(app.packageName)
            val blocked = !essential && isBlockedCheck(app.packageName)
            if (blocked && hideBlocked) {
                hiddenCount++
                continue
            }
            if (q.isNotBlank() &&
                !app.label.lowercase().contains(q) &&
                !app.packageName.lowercase().contains(q)
            ) {
                continue
            }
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
        return sorted to hiddenCount
    }

    /** Builds the minimal text-only Home list (max 6 pinned apps, filtered to allowed apps during Study Room). */
    fun buildHomeItems(
        apps: List<AppInfo>,
        pinnedPackages: List<String>,
        allowlistActive: Boolean,
        isBlockedCheck: (String) -> Boolean,
        isEssentialCheck: (String) -> Boolean,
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
            .take(maxCount)
            .map { app ->
                val essential = isEssentialCheck(app.packageName)
                LauncherAppItem(
                    packageName = app.packageName,
                    label = app.label,
                    isPinned = true,
                    isBlocked = !essential && isBlockedCheck(app.packageName),
                    isEssential = essential
                )
            }
    }
}
