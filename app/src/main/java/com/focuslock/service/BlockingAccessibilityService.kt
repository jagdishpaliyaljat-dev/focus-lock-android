package com.focuslock.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import com.focuslock.data.repository.BlockLogRepository
import com.focuslock.data.repository.SettingsRepository
import com.focuslock.domain.model.BlockLog
import com.focuslock.domain.model.BlockType
import com.focuslock.presentation.ui.lockscreen.LockOverlayActivity
import com.focuslock.service.blocking.BlockingStateStore
import com.focuslock.service.location.LocationStateRefresher
import com.focuslock.service.security.PolicyGuard
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@AndroidEntryPoint
class BlockingAccessibilityService : AccessibilityService() {

    @Inject lateinit var blockingStateStore: BlockingStateStore
    @Inject lateinit var blockLogRepository: BlockLogRepository
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var locationStateRefresher: LocationStateRefresher

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile private var lastBlockedPackage: String? = null
    @Volatile private var lastBlockedAt: Long = 0L
    @Volatile private var lastStateRefreshAt: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        serviceInfo = serviceInfo?.apply {
            eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
                    AccessibilityEvent.TYPE_WINDOWS_CHANGED or
                    AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            flags = AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS or
                    AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
            notificationTimeout = 100
            // CRITICAL: null = receive events from every app. An empty packageNames
            // array filters out all packages, so the service would never see app launches.
            packageNames = null
        }
        blockingStateStore.refresh()
        // Seed location-active rules too, in case the foreground service is not up yet.
        locationStateRefresher.requestRefresh(freshFix = false)
        Timber.i("BlockingAccessibilityService connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val eventType = event?.eventType ?: return
        if (eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            eventType != AccessibilityEvent.TYPE_WINDOWS_CHANGED &&
            eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        ) return

        val packageName = event.packageName?.toString() ?: return
        if (packageName == this.packageName) return
        // Phase 5: block the Settings app only while a focus rule is actually active.
        // Outside a session the user must be able to grant/repair permissions.
        // Only window transitions are checked to avoid disk work on content-change floods.
        val isWindowTransition = eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
                eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED
        if (isWindowTransition && isSettingsPackage(packageName) &&
            blockingStateStore.activeRuleCount.value > 0
        ) {
            val shouldBlockSettings = runCatching {
                val settings = kotlinx.coroutines.runBlocking { settingsRepository.getSettingsSync() }
                !PolicyGuard.canModifySettings(settings)
            }.getOrDefault(false)
            if (shouldBlockSettings) {
                scope.launch {
                    runCatching {
                        blockLogRepository.logBlock(BlockLog(ruleId = null, type = BlockType.SETTINGS_ACCESS, targetPackage = packageName, targetDomain = null))
                    }
                }
                val intent = Intent(this, LockOverlayActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra(LockOverlayActivity.EXTRA_REASON, "Settings access is blocked outside the unlock window.")
                }
                startActivity(intent)
                return
            }
        }

        if (isIgnoredPackage(packageName)) return

        // Refresh schedule-based state opportunistically (cheap in-memory check),
        // throttled because content-changed events can arrive many times per second.
        refreshStateIfStale()

        if (!blockingStateStore.isBlocked(packageName)) return

        val now = SystemClock.elapsedRealtime()
        if (packageName == lastBlockedPackage && now - lastBlockedAt < 1500) return
        lastBlockedPackage = packageName
        lastBlockedAt = now

        val reason = blockingStateStore.reasonFor(packageName) ?: "Focus rule"
        Timber.i("Blocked app launch: $packageName ($reason)")

        scope.launch {
            runCatching {
                blockLogRepository.logBlock(
                    BlockLog(
                        ruleId = null,
                        type = BlockType.APP_LAUNCH,
                        targetPackage = packageName,
                        targetDomain = null
                    )
                )
            }
        }

        val intent = Intent(this, LockOverlayActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(LockOverlayActivity.EXTRA_REASON, "This app is blocked by \"$reason\".")
            putExtra(LockOverlayActivity.EXTRA_BLOCKED_PACKAGE, packageName)
        }
        startActivity(intent)
    }

    override fun onInterrupt() {
        Timber.w("BlockingAccessibilityService interrupted")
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

    private fun isSettingsPackage(packageName: String): Boolean {
        return packageName == "com.android.settings" || packageName.endsWith(".settings")
    }
}
