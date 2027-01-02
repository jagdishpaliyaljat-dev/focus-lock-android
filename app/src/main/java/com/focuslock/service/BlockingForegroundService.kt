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
import androidx.core.content.ContextCompat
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
import com.focuslock.service.security.SecurityStateStore
import com.focuslock.service.study.PomodoroEngine
import com.focuslock.service.study.PomodoroPhase
import com.focuslock.util.DndHelper
import com.focuslock.util.PermissionUtils
import com.focuslock.widget.FocusWidgetProvider
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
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
    @Inject lateinit var securityStateStore: SecurityStateStore

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Timber.e(throwable, "Uncaught coroutine error in BlockingForegroundService")
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + exceptionHandler)
    private var monitorJob: Job? = null
    private var lastTamperNoticeAt = 0L
    private var lastDndActive: Boolean? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        runCatching { createChannel() }
            .onFailure { Timber.w(it, "Failed to create notification channels") }
        runCatching { wifiTriggerMonitor.start() }
            .onFailure { Timber.w(it, "Failed to start WifiTriggerMonitor") }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        when (action) {
            ACTION_STOP -> {
                locationStateRefresher.stopPrecisionTracking()
                runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
                stopSelf()
                return START_NOT_STICKY
            }
        }

        // Re-evaluate desired foreground service types on every start/sync command so
        // granting fine location permission later upgrades dataSync -> dataSync|location.
        // If Android forbids FGS startup right now (e.g. background/boot restrictions),
        // stop cleanly instead of crashing with ForegroundServiceDidNotStartInTimeException.
        if (!startForegroundWithBestType()) {
            Timber.w("Stopping BlockingForegroundService because startForeground was disallowed")
            stopSelf(startId)
            return START_NOT_STICKY
        }
        Timber.d("BlockingForegroundService started (action=${action ?: "START"})")

        if (action == ACTION_VERIFY_LOCATION) {
            scope.launch {
                runCatching {
                    wifiTriggerMonitor.evaluateWifi()
                    locationStateRefresher.activatePrecisionWindow()
                    locationStateRefresher.refreshNow(freshFix = true, forcePrecision = true)
                }.onFailure { Timber.w(it, "Geofence verification refresh failed") }
            }
        }

        if (monitorJob?.isActive != true || action == ACTION_SYNC_RULES) {
            monitorJob?.cancel()
            monitorJob = scope.launch {
                // Apply any matured 24h pending rule changes immediately on startup.
                val appliedInit = runCatching { pendingRuleChangeManager.applyDueChanges() }.getOrDefault(0)
                runCatching { syncLocationPipeline(freshFix = true) }
                    .onFailure { Timber.w(it, "Initial location sync failed") }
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
                        val applied = runCatching { pendingRuleChangeManager.applyDueChanges() }.getOrDefault(0)
                        if (applied > 0) {
                            runCatching { syncLocationPipeline(freshFix = true) }
                                .onFailure { Timber.w(it, "Location sync after pending change failed") }
                        }
                    }

                    // Single consolidated state refresh aligned to minute boundaries (or 15s during Pomodoro).
                    runCatching { blockingStateStore.refresh() }
                    // Advance Pomodoro timer, log finished study sessions, sync DND & home widget.
                    val pomoActive = runCatching { syncPomodoroAndDnd() }.getOrDefault(false)
                    runCatching { FocusWidgetProvider.refreshAll(this@BlockingForegroundService) }
                    runCatching { checkTamper() }
                        .onFailure { Timber.w(it, "Tamper check failed") }

                    val hasLocationRules = blockingStateStore.hasEnabledLocationRules()
                    if (!hasLocationRules) {
                        locationStateRefresher.stopPrecisionTracking()
                    } else if (!locationStateRefresher.isPrecisionTrackingActive() &&
                        now - lastLocationRefresh >= LOCATION_REFRESH_INTERVAL_MS
                    ) {
                        lastLocationRefresh = now
                        runCatching { locationStateRefresher.refreshNow(freshFix = false) }
                            .onFailure { Timber.w(it, "Periodic location refresh failed") }
                    }

                    val nextDelay = if (pomoActive) {
                        minOf(15_000L, blockingStateStore.msUntilNextMinuteBoundary())
                    } else {
                        blockingStateStore.msUntilNextMinuteBoundary()
                    }
                    delay(nextDelay)
                }
            }
        }

        return START_STICKY
    }

    private suspend fun syncPomodoroAndDnd(): Boolean {
        val prefs = securityStateStore.focusModePrefsFlow.first()
        val nowEpoch = System.currentTimeMillis()
        val currentPomo = prefs.pomodoroState
        val (nextPomo, completedMinutes) = PomodoroEngine.advanceIfDue(currentPomo, nowEpoch)
        if (nextPomo != currentPomo) {
            securityStateStore.updatePomodoroState(nextPomo)
            if (completedMinutes != null && completedMinutes > 0) {
                securityStateStore.recordStudySession(currentPomo.subject, completedMinutes, nowEpoch)
            }
        }

        val shouldEnableDnd = prefs.autoDndEnabled && (
            nextPomo.phase == PomodoroPhase.STUDY ||
                prefs.isQuickFocusActive() ||
                prefs.isBedtimeActive(nowEpoch) ||
                blockingStateStore.activeRuleCount.value > 0
            )
        if (prefs.autoDndEnabled && lastDndActive != shouldEnableDnd) {
            lastDndActive = shouldEnableDnd
            DndHelper.setStudyDndActive(this, shouldEnableDnd)
        } else if (!prefs.autoDndEnabled && lastDndActive == true) {
            lastDndActive = false
            DndHelper.setStudyDndActive(this, false)
        }

        // Enforce or auto-restore system-wide 2h Grayscale lock (if WRITE_SECURE_SETTINGS is granted).
        if (prefs.isGrayscaleLocked(nowEpoch)) {
            if (com.focuslock.service.study.SystemGrayscaleController.hasWriteSecureSettings(this) &&
                !com.focuslock.service.study.SystemGrayscaleController.isSystemGrayscaleOn(this)
            ) {
                if (com.focuslock.service.study.SystemGrayscaleController.setSystemGrayscale(this, true)) {
                    securityStateStore.setGrayscaleSystemEnabledByApp(true)
                }
            }
        } else if (prefs.grayscaleLockUntilEpochMs > 0L) {
            val shouldRestore = securityStateStore.clearExpiredGrayscaleLock(nowEpoch)
            if (shouldRestore) {
                com.focuslock.service.study.SystemGrayscaleController.setSystemGrayscale(this, false)
            }
        }

        return nextPomo.phase != PomodoroPhase.IDLE
    }

    override fun onTimeout(startId: Int) {
        Timber.w("BlockingForegroundService hit foreground timeout; stopping cleanly")
        locationStateRefresher.stopPrecisionTracking()
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf(startId)
    }

    private suspend fun syncLocationPipeline(freshFix: Boolean) {
        val initialRules = runCatching { ruleRepository.getEnabledRulesSync() }
            .onFailure { Timber.w(it, "Failed reading rules for location sync") }
            .getOrDefault(emptyList())
        val locationRules = initialRules.filter { it.triggerType == RuleTriggerType.LOCATION_OR_WIFI }
        if (locationRules.isNotEmpty()) {
            runCatching { geofenceManager.registerRules(locationRules) }
                .onFailure { Timber.e(it, "Failed geofence sync") }
            wifiTriggerMonitor.evaluateWifi()
            runCatching { locationStateRefresher.refreshNow(freshFix = freshFix) }
                .onFailure { Timber.w(it, "Location refresh failed during sync") }
        } else {
            runCatching { geofenceManager.removeAll() }
                .onFailure { Timber.w(it, "Failed clearing geofences") }
            locationStateRefresher.stopPrecisionTracking()
        }
    }

    private fun startForegroundWithBestType(): Boolean {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Request location FGS type only when both fine AND background location are granted,
            // so background/boot restarts on Android 14+ never hit SecurityException.
            val canUseLocationType = PermissionUtils.hasFineLocation(this) &&
                PermissionUtils.hasBackgroundLocation(this)
            val desiredTypes = if (canUseLocationType) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            }
            val primaryOk = runCatching {
                startForeground(NOTIFICATION_ID, notification, desiredTypes)
                true
            }.onFailure { t ->
                Timber.w(t, "Primary FGS type unavailable; falling back to dataSync")
            }.getOrDefault(false)
            if (primaryOk) return true

            val dataSyncOk = runCatching {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
                true
            }.onFailure { fallback ->
                Timber.w(fallback, "dataSync FGS type unavailable; trying default")
            }.getOrDefault(false)
            if (dataSyncOk) return true
        }
        return runCatching {
            startForeground(NOTIFICATION_ID, notification)
            true
        }.onFailure {
            Timber.e(it, "Unable to start foreground service")
        }.getOrDefault(false)
    }

    override fun onDestroy() {
        locationStateRefresher.stopPrecisionTracking()
        runCatching { scope.cancel() }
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
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        manager.createNotificationChannel(channel)
        manager.createNotificationChannel(alerts)
    }

    private suspend fun checkTamper() {
        val enabledRules = runCatching { ruleRepository.getEnabledRulesSync() }.getOrDefault(emptyList())
        if (enabledRules.isEmpty()) return

        val needsLocation = enabledRules.any { it.triggerType == RuleTriggerType.LOCATION_OR_WIFI }
        val accessibilityOk = PermissionUtils.isAccessibilityEnabled(this)
        val hasBackgroundLocation = !needsLocation || PermissionUtils.hasBackgroundLocation(this)
        val gpsEnabled = !needsLocation || PermissionUtils.isLocationServicesEnabled(this)
        if (accessibilityOk && hasBackgroundLocation && gpsEnabled) {
            runCatching {
                val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                manager?.cancel(ALERT_NOTIFICATION_ID)
            }
            return
        }

        val now = SystemClock.elapsedRealtime()
        if (now - lastTamperNoticeAt < 10 * 60_000L) return
        lastTamperNoticeAt = now

        val reason = when {
            !accessibilityOk && !hasBackgroundLocation -> "Accessibility and background location were disabled."
            !accessibilityOk -> "Accessibility service was disabled."
            !gpsEnabled -> "Device Location (GPS) is turned off."
            PermissionUtils.hasOnlyCoarseLocation(this) -> "Precise location is required for small zones."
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
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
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
        const val ACTION_SYNC_RULES = "com.focuslock.action.SYNC_RULES"
        const val ACTION_VERIFY_LOCATION = "com.focuslock.action.VERIFY_LOCATION"
        private const val LOCATION_REFRESH_INTERVAL_MS = 60_000L

        fun start(context: Context) {
            runCatching {
                val intent = Intent(context, BlockingForegroundService::class.java)
                ContextCompat.startForegroundService(context, intent)
            }.onFailure { Timber.w(it, "Could not start BlockingForegroundService") }
        }

        fun syncRules(context: Context) {
            runCatching {
                val intent = Intent(context, BlockingForegroundService::class.java).apply {
                    action = ACTION_SYNC_RULES
                }
                ContextCompat.startForegroundService(context, intent)
            }.onFailure { Timber.w(it, "Could not sync rules in BlockingForegroundService") }
        }

        fun verifyLocation(context: Context) {
            runCatching {
                val intent = Intent(context, BlockingForegroundService::class.java).apply {
                    action = ACTION_VERIFY_LOCATION
                }
                ContextCompat.startForegroundService(context, intent)
            }.onFailure { Timber.w(it, "Could not wake BlockingForegroundService for location verification") }
        }

        fun stop(context: Context) {
            runCatching {
                val intent = Intent(context, BlockingForegroundService::class.java).apply { action = ACTION_STOP }
                context.startService(intent)
            }.onFailure { Timber.w(it, "Could not stop BlockingForegroundService") }
        }
    }
}
