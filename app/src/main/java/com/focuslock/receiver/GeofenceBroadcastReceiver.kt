package com.focuslock.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.focuslock.service.blocking.BlockingStateStore
import com.focuslock.service.location.LocationStateRefresher
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import dagger.hilt.android.AndroidEntryPoint
import timber.log.Timber
import javax.inject.Inject

@AndroidEntryPoint
class GeofenceBroadcastReceiver : BroadcastReceiver() {

    @Inject lateinit var blockingStateStore: BlockingStateStore
    @Inject lateinit var locationStateRefresher: LocationStateRefresher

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
        val accuracy = triggerLoc?.accuracy ?: -1f
        Timber.i("Geofence transition=$transition count=${triggering.size} acc=${accuracy}m")

        when (transition) {
            Geofence.GEOFENCE_TRANSITION_ENTER, Geofence.GEOFENCE_TRANSITION_DWELL -> {
                triggering.forEach { geofence ->
                    blockingStateStore.setLocationActive(geofence.requestId, true)
                    Timber.i("Rule active by geofence ENTER/DWELL: ${geofence.requestId}")
                }
            }
            Geofence.GEOFENCE_TRANSITION_EXIT -> {
                // Guard against noisy cell-tower exits falsely unlocking a small Study Room zone:
                // verify with a fresh multi-sample high-accuracy burst before deactivating.
                if (triggerLoc != null && accuracy > LocationStateRefresher.MAX_DEACTIVATION_ACCURACY_METERS) {
                    Timber.i("Noisy EXIT fix (acc=${accuracy}m); verifying with fresh high-accuracy burst")
                    locationStateRefresher.requestRefresh(freshFix = true)
                    return
                }
                triggering.forEach { geofence ->
                    blockingStateStore.setLocationActive(geofence.requestId, false)
                    Timber.i("Rule inactive by geofence EXIT: ${geofence.requestId}")
                }
            }
            else -> Timber.w("Unknown geofence transition: $transition")
        }
    }
}
