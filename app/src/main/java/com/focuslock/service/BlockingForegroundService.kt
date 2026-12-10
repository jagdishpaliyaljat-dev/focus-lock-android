package com.focuslock.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.focuslock.R
import com.focuslock.data.repository.RuleRepository
import com.focuslock.data.repository.BlockLogRepository
import com.focuslock.presentation.ui.MainActivity
import com.focuslock.presentation.ui.lockscreen.LockOverlayActivity
import com.focuslock.service.blocking.BlockingStateStore
import com.focuslock.service.location.GeofenceManager
import com.focuslock.service.location.WifiTriggerMonitor
import com.focuslock.util.PermissionUtils
import com.focuslock.domain.model.BlockLog
import com.focuslock.domain.model.BlockType
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@AndroidEntryPoint
class BlockingForegroundService : Service() {

    @Inject lateinit var blockingStateStore: BlockingStateStore
    @Inject lateinit var wifiTriggerMonitor: WifiTriggerMonitor
    @Inject lateinit var ruleRepository: RuleRepository
    @Inject lateinit var geofenceManager: GeofenceManager
    @Inject lateinit var blockLogRepository: BlockLogRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        wifiTriggerMonitor.start()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                buildNotification(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, buildNotification())
        }
        Timber.d("BlockingForegroundService started")

        scope.launch {
            runCatching {
                geofenceManager.registerRules(ruleRepository.getEnabledRulesSync())
                wifiTriggerMonitor.evaluateWifi()
            }.onFailure { Timber.e(it, "Failed initial geofence/wifi sync") }
            while (true) {
                blockingStateStore.refresh() // schedule/location state changes over time
                checkTamper()
                delay(30_000L)
            }
        }

        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        Timber.d("BlockingForegroundService destroyed")
        super.onDestroy()
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Focus Lock Protection",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps Focus Lock active for blocking and location rules"
            setShowBadge(false)
        }
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)
    }

    private fun checkTamper() {
        val enabledRules = runCatching { kotlinx.coroutines.runBlocking { ruleRepository.getEnabledRulesSync() } }.getOrDefault(emptyList())
        if (enabledRules.isEmpty()) return

        val accessibilityOk = PermissionUtils.isAccessibilityEnabled(this)
        val hasBackgroundLocation = PermissionUtils.hasBackgroundLocation(this)
        if (!accessibilityOk || !hasBackgroundLocation) {
            val reason = when {
                !accessibilityOk && !hasBackgroundLocation -> "Accessibility and background location were disabled."
                !accessibilityOk -> "Accessibility service was disabled."
                else -> "Background location permission was disabled."
            }
            scope.launch {
                runCatching {
                    blockLogRepository.logBlock(BlockLog(ruleId = null, type = BlockType.PERMISSION_DISABLED, targetPackage = null, targetDomain = null))
                }
            }
            val intent = android.content.Intent(this, LockOverlayActivity::class.java).apply {
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(LockOverlayActivity.EXTRA_REASON, "$reason Re-enable protection.")
            }
            runCatching { startActivity(intent) }
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("Focus protection is active")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "focus_lock_protection"
        const val NOTIFICATION_ID = 1001
        const val ACTION_STOP = "com.focuslock.action.STOP_PROTECTION"

        fun start(context: Context) {
            val intent = Intent(context, BlockingForegroundService::class.java)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, BlockingForegroundService::class.java).apply { action = ACTION_STOP }
            context.startService(intent)
        }
    }
}
