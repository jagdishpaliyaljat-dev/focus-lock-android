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
import com.focuslock.service.blocking.AppLaunchTracker
import com.focuslock.service.blocking.BlockingStateStore
import com.focuslock.service.blocking.BrowserUrlBlocker
import com.focuslock.service.blocking.MindfulPauseManager
import com.focuslock.service.blocking.ShortFormBlocker
import com.focuslock.service.blocking.UsageLimitChecker
import com.focuslock.service.location.LocationStateRefresher
import com.focuslock.service.security.SettingsFeatureGuard
import com.focuslock.service.security.TamperScreenDetector
import com.focuslock.service.study.GrayscaleHelper
import com.focuslock.service.study.SystemGrayscaleController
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
    @Inject lateinit var appLaunchTracker: AppLaunchTracker

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Timber.e(throwable, "Uncaught coroutine error in BlockingAccessibilityService")
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + exceptionHandler)

    @Volatile private var lastBlockedPackage: String? = null
    @Volatile private var lastBlockedAt: Long = 0L
    @Volatile private var lastForegroundPackage: String? = null
    @Volatile private var lastStateRefreshAt: Long = 0L
    @Volatile private var lastContentInspectAt: Long = 0L
    @Volatile private var lastTamperInspectAt: Long = 0L
    @Volatile private var lastShortFormBounceAt: Long = 0L
    @Volatile private var lastUrlBounceAt: Long = 0L
    @Volatile private var lastSplitBounceAt: Long = 0L
    @Volatile private var lastGrayscaleCheckAt: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        runCatching {
            serviceInfo = serviceInfo?.apply {
                eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
                        AccessibilityEvent.TYPE_WINDOWS_CHANGED or
                        AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
                feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
                // FLAG_RETRIEVE_INTERACTIVE_WINDOWS lets us detect split-screen / pop-up / PiP bypasses.
                flags = AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                        AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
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

        val isWindowStateChanged = eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        val isWindowTransition = isWindowStateChanged || eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED
        val isNewForegroundApp = isWindowStateChanged && packageName != lastForegroundPackage
        if (isWindowStateChanged) {
            lastForegroundPackage = packageName
        }

        val now = SystemClock.elapsedRealtime()
        val prefs = blockingStateStore.focusModePrefs
        val studyOrFocusActive = blockingStateStore.isStudyOrFocusActive()
        val shortFormEnforced = blockingStateStore.isShortFormShieldEnforced()

        // Fast-path: throttle high-frequency content-changed events and only inspect them
        // for Settings/OEM tamper screens, short-form video apps, or browsers/WebViews.
        val isSettings = TamperScreenDetector.isSettingsPackage(packageName)
        val isOemSecurity = TamperScreenDetector.isOemSecurityPackage(packageName)
        val isInstaller = TamperScreenDetector.isInstallerPackage(packageName)
        val isTamperSensitivePkg = isSettings || isOemSecurity || isInstaller
        val isShortFormApp = shortFormEnforced && ShortFormBlocker.isSupportedPackage(packageName)
        val isBrowser = BrowserUrlBlocker.isBrowserOrWebViewPackage(packageName)

        if (!isWindowTransition) {
            if (!isTamperSensitivePkg && !isShortFormApp && !isBrowser) return
            // Separate tamper throttle so switching from a browser to Settings never skips tamper checks.
            if (isTamperSensitivePkg) {
                if (now - lastTamperInspectAt < TAMPER_INSPECT_THROTTLE_MS) return
                lastTamperInspectAt = now
            } else {
                if (now - lastContentInspectAt < CONTENT_INSPECT_THROTTLE_MS) return
                lastContentInspectAt = now
            }
        }

        refreshStateIfStale()

        val uninstallProtectionActive = blockingStateStore.isUninstallProtectionActive()

        // 0. Split-screen / Pop-up View / PiP bypass blocker while focus rules/study mode are active.
        if (studyOrFocusActive && isWindowTransition && now - lastSplitBounceAt >= BLOCK_COOLDOWN_MS) {
            val blockedMultiWindowPkg = findBlockedMultiWindowPackage()
            if (blockedMultiWindowPkg != null) {
                lastSplitBounceAt = now
                bouncePackage(blockedMultiWindowPkg, BlockType.APP_LAUNCH, "Split-screen / Pop-up blocked")
                return
            }
        }

        val zenModeActive = blockingStateStore.isZenModeActiveNow()
        val grayscaleLocked = blockingStateStore.isGrayscaleLockedNow()

        if (grayscaleLocked && now - lastGrayscaleCheckAt >= 3_000L) {
            lastGrayscaleCheckAt = now
            if (SystemGrayscaleController.hasWriteSecureSettings(this) &&
                !SystemGrayscaleController.isSystemGrayscaleOn(this)
            ) {
                SystemGrayscaleController.setSystemGrayscale(this, true)
            }
        }

        // 0b. Zen Mode (2h no-bypass): only calls remain available — bounce Settings, OEM Security,
        //     and Package Installer immediately with no exceptions.
        if (zenModeActive && (isInstaller || isSettings || isOemSecurity)) {
            bouncePackage(packageName, BlockType.SETTINGS_ACCESS, "Zen Mode · Only calls available")
            return
        }

        // 1. Uninstall protection: block ONLY Focus Lock's own uninstall/remove dialog in Package
        //    Installer, and only Focus Lock's own protected Settings/Device Care sub-pages so
        //    other apps can be installed/uninstalled and general Settings/Accessibility work normally.
        if (uninstallProtectionActive && isInstaller) {
            val texts = collectVisibleTexts(maxNodes = MAX_SETTINGS_NODES)
            if (TamperScreenDetector.isFocusLockUninstallScreen(event.className?.toString(), texts)) {
                bouncePackage(packageName, BlockType.SETTINGS_ACCESS, "Uninstall protection (Focus Lock)")
            }
            return
        }

        if (isSettings || isOemSecurity) {
            val checkFeatureGuard = prefs.blockedSettingsFeatures.isNotEmpty() &&
                (!prefs.settingsFeaturesOnlyDuringFocus || studyOrFocusActive)
            if (uninstallProtectionActive || checkFeatureGuard || grayscaleLocked) {
                val texts = collectVisibleTexts(maxNodes = MAX_SETTINGS_NODES)
                val cls = event.className?.toString()
                if (grayscaleLocked && GrayscaleHelper.isColorCorrectionSettingsScreen(cls, texts)) {
                    bouncePackage(packageName, BlockType.SETTINGS_ACCESS, "Grayscale locked · 2h")
                    return
                }
                if (uninstallProtectionActive && TamperScreenDetector.isSensitiveSettingsScreen(cls, texts)) {
                    bouncePackage(packageName, BlockType.SETTINGS_ACCESS, "Protected Focus Lock settings page")
                    return
                }
                if (checkFeatureGuard) {
                    val matchedFeature = SettingsFeatureGuard.findBlockedFeature(
                        className = cls,
                        visibleTexts = texts,
                        blockedFeatureIds = prefs.blockedSettingsFeatures
                    )
                    if (matchedFeature != null) {
                        bouncePackage(packageName, BlockType.SETTINGS_ACCESS, "Blocked setting: ${matchedFeature.title}")
                        return
                    }
                }
            }
            return
        }

        // 1b. Competing VPN / Tor bypass shield.
        if (prefs.vpnBypassGuardEnabled &&
            (uninstallProtectionActive || studyOrFocusActive) &&
            TamperScreenDetector.isCompetingVpnPackage(packageName)
        ) {
            bouncePackage(packageName, BlockType.SETTINGS_ACCESS, "VPN bypass app blocked")
            return
        }

        // 1c. Play Store / Galaxy Store install lock during study/focus/exam lock.
        if (prefs.storeLockEnabled &&
            studyOrFocusActive &&
            TamperScreenDetector.isStorePackage(packageName)
        ) {
            bouncePackage(packageName, BlockType.APP_LAUNCH, "Store install lock active")
            return
        }

        // 2. Full app blocking from active focus rules, Quick Focus, Pomodoro Study, or Bedtime Shield.
        if (blockingStateStore.isBlocked(packageName)) {
            val reason = blockingStateStore.reasonFor(packageName) ?: "Focus rule"
            bouncePackage(packageName, BlockType.APP_LAUNCH, reason)
            return
        }

        // 3. Daily usage limit & daily app launch count quota enforcement.
        // Only increment launch counter on a true foreground app switch (not shade/keyboard window events).
        if (isNewForegroundApp && prefs.dailyLaunchLimits.containsKey(packageName)) {
            if (appLaunchTracker.recordAndCheckExceeded(packageName, prefs.dailyLaunchLimits)) {
                bouncePackage(packageName, BlockType.DAILY_LIMIT_REACHED, "Daily open limit reached")
                return
            }
        }

        if (prefs.dailyLimits.containsKey(packageName)) {
            if (usageLimitChecker.isLimitExceeded(packageName, prefs.dailyLimits)) {
                bouncePackage(packageName, BlockType.DAILY_LIMIT_REACHED, "Daily time limit reached")
                return
            }
            // Mindful breathing pause before entering a time-limited app.
            if (isNewForegroundApp && prefs.mindfulPauseEnabled &&
                mindfulPauseManager.shouldShowPause(packageName, now)
            ) {
                launchMindfulPause(packageName, prefs.mindfulPauseSeconds)
                return
            }
        }

        // 4. Browser address-bar & in-app WebView URL blocker (beats Private DNS / DoH bypasses).
        if (isBrowser && now - lastUrlBounceAt >= SHORT_FORM_COOLDOWN_MS) {
            val urls = collectUrlBarTexts(maxNodes = MAX_URL_NODES)
            if (urls.isNotEmpty()) {
                val reason = BrowserUrlBlocker.detectBlockedUrl(
                    candidateTexts = urls,
                    blockedDomains = blockingStateStore.snapshotBlockedDomains(),
                    blockedKeywords = blockingStateStore.snapshotBlockedKeywords(),
                    allowlistMode = prefs.websiteAllowlistEnabled,
                    allowedDomains = prefs.allowedWebsites,
                    blockBypassPages = uninstallProtectionActive || prefs.vpnBypassGuardEnabled
                )
                if (reason != null) {
                    lastUrlBounceAt = now
                    Timber.i("Blocked browser URL: $reason ($packageName)")
                    logEvent(BlockType.WEBSITE_ACCESS, packageName)
                    runCatching { performGlobalAction(GLOBAL_ACTION_BACK) }
                    return
                }
            }
        }

        // 5. In-app Shorts / Reels / Explore / Study-Only feed blocker.
        if (isShortFormApp && now - lastShortFormBounceAt >= SHORT_FORM_COOLDOWN_MS) {
            val viewIds = collectViewIds(maxNodes = MAX_SHORT_FORM_NODES)
            val matched = ShortFormBlocker.detect(
                packageName = packageName,
                viewIds = viewIds,
                className = event.className?.toString(),
                youtubeStudyOnly = prefs.youtubeStudyOnlyEnabled
            )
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
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.addLast(root)
        var visited = 0
        try {
            while (queue.isNotEmpty() && visited < maxNodes) {
                val node = queue.removeFirst()
                visited++
                node.text?.toString()?.takeIf { it.isNotBlank() }?.let(result::add)
                node.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let(result::add)
                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let(queue::addLast)
                }
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    @Suppress("DEPRECATION")
                    runCatching { node.recycle() }
                }
            }
        } catch (_: Throwable) {
            // Window may vanish mid-traversal.
        } finally {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                while (queue.isNotEmpty()) {
                    @Suppress("DEPRECATION")
                    runCatching { queue.removeFirst().recycle() }
                }
            }
        }
        return result
    }

    private fun collectViewIds(maxNodes: Int): List<String> {
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return emptyList()
        val result = ArrayList<String>(32)
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.addLast(root)
        var visited = 0
        try {
            while (queue.isNotEmpty() && visited < maxNodes) {
                val node = queue.removeFirst()
                visited++
                node.viewIdResourceName?.let(result::add)
                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let(queue::addLast)
                }
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    @Suppress("DEPRECATION")
                    runCatching { node.recycle() }
                }
            }
        } catch (_: Throwable) {
            // Window may vanish mid-traversal.
        } finally {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                while (queue.isNotEmpty()) {
                    @Suppress("DEPRECATION")
                    runCatching { queue.removeFirst().recycle() }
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

    private fun findBlockedMultiWindowPackage(): String? {
        val visibleWindows = runCatching { windows }.getOrNull() ?: return null
        var appWindowCount = 0
        for (window in visibleWindows) {
            if (window.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION) {
                appWindowCount++
            }
        }
        // Only inspect when 2+ application windows exist simultaneously (split-screen, pop-up view, PiP).
        if (appWindowCount < 2) return null
        for (window in visibleWindows) {
            if (window.type != android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION) continue
            val root = runCatching { window.root }.getOrNull() ?: continue
            val pkg = root.packageName?.toString()
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                @Suppress("DEPRECATION")
                runCatching { root.recycle() }
            }
            if (pkg.isNullOrBlank() || pkg == this.packageName || isIgnoredPackage(pkg)) continue
            if (blockingStateStore.isBlocked(pkg)) {
                return pkg
            }
        }
        return null
    }

    private fun collectUrlBarTexts(maxNodes: Int): List<String> {
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return emptyList()
        val result = ArrayList<String>(6)
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.addLast(root)
        var visited = 0
        try {
            while (queue.isNotEmpty() && visited < maxNodes) {
                val node = queue.removeFirst()
                visited++
                if (BrowserUrlBlocker.isUrlBarViewId(node.viewIdResourceName)) {
                    node.text?.toString()?.takeIf { it.isNotBlank() }?.let(result::add)
                }
                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let(queue::addLast)
                }
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    @Suppress("DEPRECATION")
                    runCatching { node.recycle() }
                }
            }
        } catch (_: Throwable) {
            // Window may vanish mid-traversal.
        } finally {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                while (queue.isNotEmpty()) {
                    @Suppress("DEPRECATION")
                    runCatching { queue.removeFirst().recycle() }
                }
            }
        }
        return result
    }

    companion object {
        private const val BLOCK_COOLDOWN_MS = 1_500L
        private const val CONTENT_INSPECT_THROTTLE_MS = 400L
        private const val TAMPER_INSPECT_THROTTLE_MS = 250L
        private const val SHORT_FORM_COOLDOWN_MS = 1_200L
        private const val MAX_SETTINGS_NODES = 80
        private const val MAX_SHORT_FORM_NODES = 120
        private const val MAX_URL_NODES = 100
    }
}
