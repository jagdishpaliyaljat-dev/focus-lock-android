package com.focuslock.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.focuslock.service.blocking.BlockingStateStore
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import dagger.hilt.android.AndroidEntryPoint
import timber.log.Timber
import javax.inject.Inject

@AndroidEntryPoint
class GeofenceBroadcastReceiver : BroadcastReceiver() {

    @Inject lateinit var blockingStateStore: BlockingStateStore

    override fun onReceive(context: Context, intent: Intent) {
        val event = GeofencingEvent.fromIntent(intent) ?: return
        if (event.hasError()) {
            Timber.e("Geofence error: ${event.errorCode}")
            return
        }

        val transition = event.geofenceTransition
        val triggering = event.triggeringGeofences ?: emptyList()
        Timber.i("Geofence transition=$transition count=${triggering.size}")

        when (transition) {
            Geofence.GEOFENCE_TRANSITION_ENTER, Geofence.GEOFENCE_TRANSITION_DWELL -> {
                triggering.forEach { geofence ->
                    blockingStateStore.setLocationActive(geofence.requestId, true)
                    Timber.i("Rule active by geofence ENTER: ${geofence.requestId}")
                }
            }
            Geofence.GEOFENCE_TRANSITION_EXIT -> {
                triggering.forEach { geofence ->
                    blockingStateStore.setLocationActive(geofence.requestId, false)
                    Timber.i("Rule inactive by geofence EXIT: ${geofence.requestId}")
                }
            }
            else -> Timber.w("Unknown geofence transition: $transition")
        }
    }
}
