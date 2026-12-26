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
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.focuslock.R
import com.focuslock.data.repository.BlockLogRepository
import com.focuslock.data.repository.RuleRepository
import com.focuslock.domain.model.BlockLog
import com.focuslock.domain.model.BlockType
import com.focuslock.domain.model.RuleTriggerType
import com.focuslock.presentation.ui.MainActivity
import com.focuslock.service.blocking.BlockingStateStore
import com.focuslock.service.location.GeofenceManager
import com.focuslock.service.location.LocationStateRefresher
import com.focuslock.service.location.WifiTriggerMonitor
import com.focuslock.service.security.PendingRuleChangeManager
import com.focuslock.util.PermissionUtils
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
    @Inject lateinit var locationStateRefresher: LocationStateRefresher
    @Inject lateinit var blockLogRepository: BlockLogRepository
    @Inject lateinit var pendingRuleChangeManager: PendingRuleChangeManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var monitorJob: Job? = null
    private var lastTamperNoticeAt = 0L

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
            val notification = buildNotification()
            val desiredTypes = ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            runCatching {
                startForeground(NOTIFICATION_ID, notification, desiredTypes)
            }.onFailure { t ->
                Timber.w(t, "Location FGS type unavailable; falling back to dataSync")
                runCatching {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                    )
                }.onFailure { fallback ->
                    Timber.e(fallback, "Unable to start foreground service")
                }
            }
        } else {
            startForeground(NOTIFICATION_ID, buildNotification())
        }
        Timber.d("BlockingForegroundService started")

        monitorJob?.cancel()
        monitorJob = scope.launch {
            // Apply any matured 24h pending rule changes immediately on startup.
            val appliedInit = pendingRuleChangeManager.applyDueChanges()
            val initialRules = ruleRepository.getEnabledRulesSync()
            val locationRules = initialRules.filter { it.triggerType == RuleTriggerType.LOCATION_OR_WIFI }
            if (locationRules.isNotEmpty()) {
                runCatching { geofenceManager.registerRules(locationRules) }
                    .onFailure { Timber.e(it, "Failed initial geofence sync") }
                wifiTriggerMonitor.evaluateWifi()
                runCatching { locationStateRefresher.refreshNow(freshFix = true) }
                    .onFailure { Timber.w(it, "Initial location refresh failed") }
            }
            if (appliedInit > 0) {
                blockingStateStore.refresh()
            }

            var lastLocationRefresh = SystemClock.elapsedRealtime()
            var lastPendingCheck = 0L
            while (true) {
                val now = SystemClock.elapsedRealtime()

                // Apply any delayed weakening/disable/delete rules whose 24h window matured.
                if (now - lastPendingCheck >= 60_000L) {
                    lastPendingCheck = now
                    val applied = pendingRuleChangeManager.applyDueChanges()
                    if (applied > 0) {
                        val refreshed = ruleRepository.getEnabledRulesSync()
                            .filter { it.triggerType == RuleTriggerType.LOCATION_OR_WIFI }
                        runCatching { geofenceManager.registerRules(refreshed) }
                    }
                }

                // Single consolidated state refresh aligned to minute boundaries.
                blockingStateStore.refresh()
                checkTamper()

                // Skip periodic location checks completely when no location-based rules exist.
                if (blockingStateStore.hasEnabledLocationRules() &&
                    now - lastLocationRefresh >= LOCATION_REFRESH_INTERVAL_MS
                ) {
                    lastLocationRefresh = now
                    runCatching { locationStateRefresher.refreshNow(freshFix = false) }
                        .onFailure { Timber.w(it, "Periodic location refresh failed") }
                }

                delay(blockingStateStore.msUntilNextMinuteBoundary())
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
        val alerts = NotificationChannel(
            ALERT_CHANNEL_ID,
            "Protection Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Warns when blocking permissions are disabled"
        }
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)
        manager.createNotificationChannel(alerts)
    }

    private suspend fun checkTamper() {
        val enabledRules = runCatching { ruleRepository.getEnabledRulesSync() }.getOrDefault(emptyList())
        if (enabledRules.isEmpty()) return

        val needsLocation = enabledRules.any { it.triggerType == RuleTriggerType.LOCATION_OR_WIFI }
        val accessibilityOk = PermissionUtils.isAccessibilityEnabled(this)
        val hasBackgroundLocation = !needsLocation || PermissionUtils.hasBackgroundLocation(this)
        if (accessibilityOk && hasBackgroundLocation) {
            runCatching {
                val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                manager.cancel(ALERT_NOTIFICATION_ID)
            }
            return
        }

        val now = SystemClock.elapsedRealtime()
        if (now - lastTamperNoticeAt < 10 * 60_000L) return
        lastTamperNoticeAt = now

        val reason = when {
            !accessibilityOk && !hasBackgroundLocation -> "Accessibility and background location were disabled."
            !accessibilityOk -> "Accessibility service was disabled."
            else -> "Background location permission was disabled."
        }
        Timber.w("Protection degraded: $reason")

        runCatching {
            blockLogRepository.logBlock(
                BlockLog(
                    ruleId = null,
                    type = BlockType.PERMISSION_DISABLED,
                    targetPackage = null,
                    targetDomain = null
                )
            )
        }
        showProtectionAlert(reason)
    }

    private fun showProtectionAlert(reason: String) {
        val openIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 1, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
            .setContentTitle("Focus Lock protection is off")
            .setContentText("$reason Tap to fix in Settings.")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching { manager.notify(ALERT_NOTIFICATION_ID, notification) }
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
        const val ALERT_CHANNEL_ID = "focus_lock_alerts"
        const val NOTIFICATION_ID = 1001
        const val ALERT_NOTIFICATION_ID = 1002
        const val ACTION_STOP = "com.focuslock.action.STOP_PROTECTION"
        private const val LOCATION_REFRESH_INTERVAL_MS = 120_000L

        fun start(context: Context) {
            runCatching {
                val intent = Intent(context, BlockingForegroundService::class.java)
                context.startForegroundService(intent)
            }.onFailure { Timber.w(it, "Could not start BlockingForegroundService") }
        }

        fun stop(context: Context) {
            val intent = Intent(context, BlockingForegroundService::class.java).apply { action = ACTION_STOP }
            context.startService(intent)
        }
    }
}
