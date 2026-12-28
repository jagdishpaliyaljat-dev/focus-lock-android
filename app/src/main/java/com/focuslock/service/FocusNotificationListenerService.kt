package com.focuslock.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.focuslock.data.repository.BlockLogRepository
import com.focuslock.domain.model.BlockLog
import com.focuslock.domain.model.BlockType
import com.focuslock.service.blocking.BlockingStateStore
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * Notification Shield: silently dismisses distracting notifications from blocked apps
 * while a focus rule or Quick Focus session is active, while keeping calls, alarms,
 * ongoing notifications, and Focus Lock's own notifications untouched.
 */
@AndroidEntryPoint
class FocusNotificationListenerService : NotificationListenerService() {

    @Inject lateinit var blockingStateStore: BlockingStateStore
    @Inject lateinit var blockLogRepository: BlockLogRepository

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Timber.e(throwable, "Uncaught coroutine error in FocusNotificationListenerService")
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + exceptionHandler)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        runCatching {
            val notification = sbn ?: return
            val pkg = notification.packageName ?: return
            if (pkg == packageName) return

            val prefs = blockingStateStore.focusModePrefs
            if (!prefs.notificationShieldEnabled) return

            // Preserve calls, alarms, and ongoing/foreground service notifications.
            if (notification.isOngoing) return
            val category = notification.notification?.category
            if (category == Notification.CATEGORY_CALL ||
                category == Notification.CATEGORY_ALARM ||
                category == Notification.CATEGORY_REMINDER ||
                category == Notification.CATEGORY_NAVIGATION
            ) return

            if (!blockingStateStore.isBlocked(pkg)) return

            cancelNotification(notification.key)
            Timber.i("Notification muted during focus: $pkg")
            scope.launch {
                runCatching {
                    blockLogRepository.logBlock(
                        BlockLog(
                            ruleId = null,
                            type = BlockType.NOTIFICATION_MUTED,
                            targetPackage = pkg,
                            targetDomain = null
                        )
                    )
                }
            }
        }.onFailure { Timber.w(it, "Failed handling posted notification") }
    }

    override fun onDestroy() {
        runCatching { scope.cancel() }
        super.onDestroy()
    }
}
