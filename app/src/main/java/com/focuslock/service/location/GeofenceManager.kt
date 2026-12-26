package com.focuslock.service.location

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.focuslock.domain.model.Rule
import com.focuslock.receiver.GeofenceBroadcastReceiver
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GeofenceManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val geofencingClient = LocationServices.getGeofencingClient(context)

    fun registerRules(rules: List<Rule>) {
        val enabled = rules.filter { it.isEnabled }
        if (enabled.isEmpty()) {
            removeAll()
            return
        }

        if (!hasLocationPermission()) {
            Timber.w("Cannot register geofences: location permission missing")
            return
        }

        val geofences = enabled.map { rule ->
            Geofence.Builder()
                .setRequestId(rule.id)
                .setCircularRegion(rule.latitude, rule.longitude, rule.radiusMeters.toFloat())
                .setExpirationDuration(Geofence.NEVER_EXPIRE)
                .setTransitionTypes(
                    Geofence.GEOFENCE_TRANSITION_ENTER or
                        Geofence.GEOFENCE_TRANSITION_DWELL or
                        Geofence.GEOFENCE_TRANSITION_EXIT
                )
                .setLoiteringDelay(10_000)
                // Faster delivery matters for small Study Room radii (10-50m).
                .setNotificationResponsiveness(5_000)
                .build()
        }

        val request = GeofencingRequest.Builder()
            .setInitialTrigger(
                GeofencingRequest.INITIAL_TRIGGER_ENTER or GeofencingRequest.INITIAL_TRIGGER_DWELL
            )
            .addGeofences(geofences)
            .build()

        runCatching {
            geofencingClient.addGeofences(request, pendingIntent())
                .addOnSuccessListener { Timber.i("Registered ${geofences.size} geofences") }
                .addOnFailureListener { Timber.e(it, "Failed to register geofences") }
        }.onFailure { Timber.e(it, "Geofence registration exception") }
    }

    fun removeAll() {
        runCatching {
            geofencingClient.removeGeofences(pendingIntent())
                .addOnSuccessListener { Timber.i("Removed geofences") }
                .addOnFailureListener { Timber.e(it, "Failed to remove geofences") }
        }
    }

    fun removeRule(ruleId: String) {
        runCatching {
            geofencingClient.removeGeofences(listOf(ruleId))
                .addOnSuccessListener { Timber.i("Removed geofence for $ruleId") }
        }
    }

    private fun pendingIntent(): PendingIntent {
        val intent = Intent(context, GeofenceBroadcastReceiver::class.java).apply {
            action = ACTION_GEOFENCE_EVENT
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        return PendingIntent.getBroadcast(context, 0, intent, flags)
    }

    private fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val bg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
        } else true
        return fine && bg
    }

    companion object {
        const val ACTION_GEOFENCE_EVENT = "com.focuslock.action.GEOFENCE_EVENT"
    }
}
