package com.focuslock.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.focuslock.data.repository.RuleRepository
import com.focuslock.service.BlockingForegroundService
import com.focuslock.service.blocking.BlockingStateStore
import com.focuslock.service.location.GeofenceManager
import com.focuslock.service.location.LocationStateRefresher
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import javax.inject.Inject

/**
 * Handles Play Services wake-up geofence transitions.
 *
 * For small-radius rules (< 100m, such as 10m-50m rooms), the OS geofence is expanded to
 * >= 100m for reliability. Therefore this receiver NEVER blindly locks/unlocks those rules
 * from the outer wake-up event; instead it wakes [BlockingForegroundService] and performs
 * a fresh high-accuracy GPS burst under [goAsync] to verify the true distance.
 */
@AndroidEntryPoint
class GeofenceBroadcastReceiver : BroadcastReceiver() {

    @Inject lateinit var blockingStateStore: BlockingStateStore
    @Inject lateinit var locationStateRefresher: LocationStateRefresher
    @Inject lateinit var ruleRepository: RuleRepository

    override fun onReceive(context: Context, intent: Intent) {
        val event = GeofencingEvent.fromIntent(intent) ?: return
        if (event.hasError()) {
            Timber.e("Geofence error: ${event.errorCode}")
            return
        }

        val triggerLoc = event.triggeringLocation
        if (triggerLoc != null && LocationStateRefresher.isMock(triggerLoc)) {
            Timber.w("Ignoring geofence event from mock location provider")
            return
        }

        val transition = event.geofenceTransition
        val triggering = event.triggeringGeofences ?: emptyList()
        val triggeringIds = triggering.mapTo(mutableSetOf()) { it.requestId }
        val accuracy = triggerLoc?.accuracy ?: -1f
        Timber.i("Geofence wake-up transition=$transition count=${triggering.size} acc=${accuracy}m")

        // Wake the foreground service immediately so it can hold location FGS type and finish
        // high-accuracy verification even if the broadcast window expires indoors.
        val isEntry = transition == Geofence.GEOFENCE_TRANSITION_ENTER ||
            transition == Geofence.GEOFENCE_TRANSITION_DWELL
        if (isEntry || transition == Geofence.GEOFENCE_TRANSITION_EXIT) {
            if (com.focuslock.util.PermissionUtils.hasBackgroundLocation(context)) {
                BlockingForegroundService.verifyLocation(context)
            }
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                withTimeoutOrNull(8_500L) {
                    val rulesById = runCatching { ruleRepository.getEnabledRulesSync() }
                        .getOrDefault(emptyList())
                        .associateBy { it.id }

                    when (transition) {
                        Geofence.GEOFENCE_TRANSITION_ENTER, Geofence.GEOFENCE_TRANSITION_DWELL -> {
                            triggeringIds.forEach { ruleId ->
                                val rule = rulesById[ruleId] ?: return@forEach
                                if (!GeofenceManager.requiresExactGpsVerification(rule.radiusMeters)) {
                                    // For >= 100m zones, OS geofence equals the real radius.
                                    blockingStateStore.setLocationActive(ruleId, true)
                                    Timber.i("Rule active by large geofence ENTER/DWELL: ${rule.name}")
                                } else {
                                    Timber.i("Outer wake-up ENTER/DWELL for ${rule.name} (${rule.radiusMeters}m); verifying exact GPS distance")
                                }
                            }
                            locationStateRefresher.refreshNow(freshFix = true, forcePrecision = true)
                        }
                        Geofence.GEOFENCE_TRANSITION_EXIT -> {
                            Timber.i("Geofence EXIT wake-up; verifying with fresh high-accuracy burst")
                            locationStateRefresher.refreshNow(freshFix = true, forcePrecision = false)
                        }
                        else -> Timber.w("Unknown geofence transition: $transition")
                    }
                }
            } catch (t: Throwable) {
                Timber.e(t, "Failed processing geofence broadcast")
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }
}
