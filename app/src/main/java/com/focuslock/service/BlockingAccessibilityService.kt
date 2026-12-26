package com.focuslock.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.focuslock.data.repository.BlockLogRepository
import com.focuslock.domain.model.BlockLog
import com.focuslock.domain.model.BlockType
import com.focuslock.presentation.ui.lockscreen.MindfulPauseActivity
import com.focuslock.service.blocking.BlockingStateStore
import com.focuslock.service.blocking.MindfulPauseManager
import com.focuslock.service.blocking.ShortFormBlocker
import com.focuslock.service.blocking.UsageLimitChecker
import com.focuslock.service.location.LocationStateRefresher
import com.focuslock.service.security.TamperScreenDetector
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@AndroidEntryPoint
class BlockingAccessibilityService : AccessibilityService() {

    @Inject lateinit var blockingStateStore: BlockingStateStore
    @Inject lateinit var blockLogRepository: BlockLogRepository
    @Inject lateinit var locationStateRefresher: LocationStateRefresher
    @Inject lateinit var usageLimitChecker: UsageLimitChecker
    @Inject lateinit var mindfulPauseManager: MindfulPauseManager

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Timber.e(throwable, "Uncaught coroutine error in BlockingAccessibilityService")
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + exceptionHandler)

    @Volatile private var lastBlockedPackage: String? = null
    @Volatile private var lastBlockedAt: Long = 0L
    @Volatile private var lastStateRefreshAt: Long = 0L
    @Volatile private var lastContentInspectAt: Long = 0L
    @Volatile private var lastShortFormBounceAt: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        runCatching {
            serviceInfo = serviceInfo?.apply {
                eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
                        AccessibilityEvent.TYPE_WINDOWS_CHANGED or
                        AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
                feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
                // Removed FLAG_INCLUDE_NOT_IMPORTANT_VIEWS to drastically cut CPU/battery overhead.
                flags = AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
                notificationTimeout = 150
                // CRITICAL: null = receive events from every app. An empty packageNames
                // array filters out all packages, so the service would never see app launches.
                packageNames = null
            }
        }.onFailure { Timber.w(it, "Failed updating accessibility serviceInfo") }
        runCatching { blockingStateStore.refresh() }
        runCatching { locationStateRefresher.requestRefresh(freshFix = false) }
        Timber.i("BlockingAccessibilityService connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        runCatching { handleAccessibilityEvent(event) }
            .onFailure { Timber.w(it, "Error handling accessibility event") }
    }

    private fun handleAccessibilityEvent(event: AccessibilityEvent?) {
        val eventType = event?.eventType ?: return
        if (eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            eventType != AccessibilityEvent.TYPE_WINDOWS_CHANGED &&
            eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        ) return

        val packageName = event.packageName?.toString() ?: return
        if (packageName == this.packageName) return
        if (isIgnoredPackage(packageName)) return

        val isWindowTransition = eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
                eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED
        val now = SystemClock.elapsedRealtime()
        val prefs = blockingStateStore.focusModePrefs

        // Fast-path: throttle high-frequency content-changed events and only inspect them
        // for Settings tamper screens or short-form video apps.
        val isSettings = TamperScreenDetector.isSettingsPackage(packageName)
        val isOemSecurity = TamperScreenDetector.isOemSecurityPackage(packageName)
        val isInstaller = TamperScreenDetector.isInstallerPackage(packageName)
        val isShortFormApp = prefs.shortFormBlockerEnabled && ShortFormBlocker.isSupportedPackage(packageName)

        if (!isWindowTransition) {
            if (!isSettings && !isOemSecurity && !isInstaller && !isShortFormApp) return
            if (now - lastContentInspectAt < CONTENT_INSPECT_THROTTLE_MS) return
            lastContentInspectAt = now
        }

        refreshStateIfStale()

        // 1. Uninstall protection: block uninstall/installer flows, except Focus Lock's own
        //    update dialog. In Settings and OEM security/battery apps block ONLY sensitive
        //    anti-tamper sub-pages so Wi-Fi, Bluetooth, Hotspot, and Battery settings still work.
        val uninstallProtectionActive = blockingStateStore.isUninstallProtectionActive()
        if (uninstallProtectionActive && isInstaller) {
            val texts = collectVisibleTexts(maxNodes = MAX_SETTINGS_NODES)
            if (TamperScreenDetector.isFocusLockUpdateScreen(event.className?.toString(), texts)) {
                return
            }
            bouncePackage(packageName, BlockType.SETTINGS_ACCESS, "Uninstall protection (installer)")
            return
        }

        if ((isSettings || isOemSecurity) && uninstallProtectionActive) {
            val texts = collectVisibleTexts(maxNodes = MAX_SETTINGS_NODES)
            if (TamperScreenDetector.isSensitiveSettingsScreen(event.className?.toString(), texts)) {
                bouncePackage(packageName, BlockType.SETTINGS_ACCESS, "Protected Settings page")
                return
            }
            if (isWindowTransition && isSettings && blockingStateStore.activeRuleCount.value > 0) {
                logEvent(BlockType.SETTINGS_ACCESS, packageName)
            }
            return
        }

        // 2. Full app blocking from active focus rules or Quick Focus session.
        if (blockingStateStore.isBlocked(packageName)) {
            val reason = blockingStateStore.reasonFor(packageName) ?: "Focus rule"
            bouncePackage(packageName, BlockType.APP_LAUNCH, reason)
            return
        }

        // 3. Daily usage limit enforcement (uses cached UsageStatsManager lookups).
        if (prefs.dailyLimits.containsKey(packageName)) {
            if (usageLimitChecker.isLimitExceeded(packageName, prefs.dailyLimits)) {
                bouncePackage(packageName, BlockType.DAILY_LIMIT_REACHED, "Daily time limit reached")
                return
            }
            // Mindful breathing pause before entering a time-limited app.
            if (isWindowTransition && prefs.mindfulPauseEnabled &&
                mindfulPauseManager.shouldShowPause(packageName, now)
            ) {
                launchMindfulPause(packageName, prefs.mindfulPauseSeconds)
                return
            }
        }

        // 5. In-app Shorts / Reels / Explore blocker (keeps DMs, calls, lectures usable).
        if (isShortFormApp && now - lastShortFormBounceAt >= SHORT_FORM_COOLDOWN_MS) {
            val viewIds = collectViewIds(maxNodes = MAX_SHORT_FORM_NODES)
            val matched = ShortFormBlocker.detect(packageName, viewIds, event.className?.toString())
            if (matched != null) {
                lastShortFormBounceAt = now
                Timber.i("Blocked short-form feed: $matched ($packageName)")
                logEvent(BlockType.SHORT_FORM_CONTENT, packageName)
                runCatching { performGlobalAction(GLOBAL_ACTION_BACK) }
            }
        }
    }

    private fun bouncePackage(packageName: String, type: BlockType, reason: String) {
        val now = SystemClock.elapsedRealtime()
        if (packageName == lastBlockedPackage && now - lastBlockedAt < BLOCK_COOLDOWN_MS) return
        lastBlockedPackage = packageName
        lastBlockedAt = now

        Timber.i("Blocked $packageName ($reason)")
        logEvent(type, packageName)

        val wentBack = runCatching { performGlobalAction(GLOBAL_ACTION_BACK) }.getOrDefault(false)
        if (!wentBack) {
            runCatching { performGlobalAction(GLOBAL_ACTION_HOME) }
        }
    }

    private fun launchMindfulPause(targetPackage: String, seconds: Int) {
        runCatching {
            val intent = Intent(this, MindfulPauseActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NO_HISTORY)
                putExtra(MindfulPauseActivity.EXTRA_TARGET_PACKAGE, targetPackage)
                putExtra(MindfulPauseActivity.EXTRA_SECONDS, seconds)
            }
            startActivity(intent)
        }.onFailure { Timber.w(it, "Could not launch MindfulPauseActivity") }
    }

    private fun logEvent(type: BlockType, packageName: String) {
        scope.launch {
            runCatching {
                blockLogRepository.logBlock(
                    BlockLog(
                        ruleId = null,
                        type = type,
                        targetPackage = packageName,
                        targetDomain = null
                    )
                )
            }
        }
    }

    private fun collectVisibleTexts(maxNodes: Int): List<String> {
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return emptyList()
        val result = ArrayList<String>(24)
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)
        var visited = 0
        try {
            while (stack.isNotEmpty() && visited < maxNodes) {
                val node = stack.removeLast()
                visited++
                node.text?.toString()?.takeIf { it.isNotBlank() }?.let(result::add)
                node.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let(result::add)
                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let(stack::add)
                }
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && node !== root) {
                    @Suppress("DEPRECATION")
                    runCatching { node.recycle() }
                }
            }
        } catch (_: Throwable) {
            // Window may vanish mid-traversal.
        } finally {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                while (stack.isNotEmpty()) {
                    val leftover = stack.removeLast()
                    if (leftover !== root) {
                        @Suppress("DEPRECATION")
                        runCatching { leftover.recycle() }
                    }
                }
            }
        }
        return result
    }

    private fun collectViewIds(maxNodes: Int): List<String> {
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return emptyList()
        val result = ArrayList<String>(32)
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)
        var visited = 0
        try {
            while (stack.isNotEmpty() && visited < maxNodes) {
                val node = stack.removeLast()
                visited++
                node.viewIdResourceName?.let(result::add)
                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let(stack::add)
                }
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && node !== root) {
                    @Suppress("DEPRECATION")
                    runCatching { node.recycle() }
                }
            }
        } catch (_: Throwable) {
            // Window may vanish mid-traversal.
        } finally {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                while (stack.isNotEmpty()) {
                    val leftover = stack.removeLast()
                    if (leftover !== root) {
                        @Suppress("DEPRECATION")
                        runCatching { leftover.recycle() }
                    }
                }
            }
        }
        return result
    }

    override fun onInterrupt() {
        Timber.w("BlockingAccessibilityService interrupted")
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun refreshStateIfStale() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastStateRefreshAt < 1_000L) return
        lastStateRefreshAt = now
        blockingStateStore.refresh()
    }

    private fun isIgnoredPackage(packageName: String): Boolean {
        return packageName == "com.android.systemui" ||
                packageName == "com.android.launcher" ||
                packageName == "com.google.android.apps.nexuslauncher" ||
                packageName == "com.sec.android.app.launcher" ||
                packageName == "com.miui.home" ||
                packageName == "com.oppo.launcher" ||
                packageName == "com.vivo.launcher" ||
                packageName.startsWith("com.android.inputmethod")
    }

    companion object {
        private const val BLOCK_COOLDOWN_MS = 1_500L
        private const val CONTENT_INSPECT_THROTTLE_MS = 400L
        private const val SHORT_FORM_COOLDOWN_MS = 1_200L
        private const val MAX_SETTINGS_NODES = 80
        private const val MAX_SHORT_FORM_NODES = 120
    }
}
