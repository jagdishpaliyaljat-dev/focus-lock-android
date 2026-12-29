package com.focuslock.service.location

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.focuslock.domain.model.Rule
import com.focuslock.domain.model.RuleTriggerType
import com.focuslock.receiver.GeofenceBroadcastReceiver
import com.focuslock.util.PermissionUtils
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Registers Play Services wake-up geofences for enabled location rules.
 *
 * Google Play Services geofencing is unreliable below 100m (frequently missing
 * ENTER/EXIT events on 10m-50m rooms). For small radii we register a >=100m outer
 * wake-up fence and let [GeofenceBroadcastReceiver] + [LocationStateRefresher]
 * verify the true radius (e.g. 25m) using high-accuracy GPS.
 */
@Singleton
class GeofenceManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val geofencingClient = LocationServices.getGeofencingClient(context)
    private val lock = Any()
    private val registeredIds = mutableSetOf<String>()

    @android.annotation.SuppressLint("MissingPermission")
    fun registerRules(rules: List<Rule>) {
        val eligible = rules.filter {
            it.isEnabled &&
                it.triggerType == RuleTriggerType.LOCATION_OR_WIFI &&
                isValidCoordinate(it.latitude, it.longitude)
        }
        if (eligible.isEmpty()) {
            removeAll()
            return
        }

        if (!PermissionUtils.hasBackgroundLocation(context)) {
            Timber.w("Cannot register OS geofences: fine/background location permission missing (foreground precision tracking still applies)")
            return
        }

        if (!PermissionUtils.isLocationServicesEnabled(context)) {
            Timber.w("Device location services are OFF; geofences may not fire until enabled")
        }

        val geofences = eligible.map { rule ->
            val osRadius = outerGeofenceRadiusMeters(rule.radiusMeters)
            Geofence.Builder()
                .setRequestId(rule.id)
                .setCircularRegion(rule.latitude, rule.longitude, osRadius)
                .setExpirationDuration(Geofence.NEVER_EXPIRE)
                .setTransitionTypes(
                    Geofence.GEOFENCE_TRANSITION_ENTER or
                        Geofence.GEOFENCE_TRANSITION_DWELL or
                        Geofence.GEOFENCE_TRANSITION_EXIT
                )
                .setLoiteringDelay(10_000)
                // 0 gives fastest possible wake-up delivery from Play Services.
                .setNotificationResponsiveness(0)
                .build()
        }

        val newIds = eligible.mapTo(mutableSetOf()) { it.id }
        val staleIds: List<String> = synchronized(lock) {
            (registeredIds - newIds).toList()
        }

        val request = GeofencingRequest.Builder()
            .setInitialTrigger(
                GeofencingRequest.INITIAL_TRIGGER_ENTER or GeofencingRequest.INITIAL_TRIGGER_DWELL
            )
            .addGeofences(geofences)
            .build()

        runCatching {
            if (staleIds.isNotEmpty()) {
                geofencingClient.removeGeofences(staleIds)
                    .addOnFailureListener { Timber.w(it, "Failed removing stale geofences: $staleIds") }
            }
            geofencingClient.addGeofences(request, pendingIntent())
                .addOnSuccessListener {
                    synchronized(lock) {
                        registeredIds.clear()
                        registeredIds.addAll(newIds)
                    }
                    Timber.i("Registered ${geofences.size} wake-up geofences (min OS radius=${MIN_OS_GEOFENCE_RADIUS_METERS.toInt()}m)")
                }
                .addOnFailureListener { Timber.e(it, "Failed to register geofences") }
        }.onFailure { Timber.e(it, "Geofence registration exception") }
    }

    fun removeAll() {
        runCatching {
            geofencingClient.removeGeofences(pendingIntent())
                .addOnSuccessListener {
                    synchronized(lock) { registeredIds.clear() }
                    Timber.i("Removed all geofences")
                }
                .addOnFailureListener { Timber.e(it, "Failed to remove geofences") }
        }
    }

    fun removeRule(ruleId: String) {
        runCatching {
            geofencingClient.removeGeofences(listOf(ruleId))
                .addOnSuccessListener {
                    synchronized(lock) { registeredIds.remove(ruleId) }
                    Timber.i("Removed geofence for $ruleId")
                }
        }
    }

    private fun pendingIntent(): PendingIntent {
        val intent = Intent(context, GeofenceBroadcastReceiver::class.java).apply {
            action = ACTION_GEOFENCE_EVENT
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        return PendingIntent.getBroadcast(context, 0, intent, flags)
    }

    companion object {
        const val ACTION_GEOFENCE_EVENT = "com.focuslock.action.GEOFENCE_EVENT"
        const val MIN_OS_GEOFENCE_RADIUS_METERS = 100f

        fun outerGeofenceRadiusMeters(ruleRadiusMeters: Int): Float =
            ruleRadiusMeters.toFloat().coerceAtLeast(MIN_OS_GEOFENCE_RADIUS_METERS)

        fun requiresExactGpsVerification(ruleRadiusMeters: Int): Boolean =
            ruleRadiusMeters < MIN_OS_GEOFENCE_RADIUS_METERS.toInt()

        fun isValidCoordinate(latitude: Double, longitude: Double): Boolean {
            if (!latitude.isFinite() || !longitude.isFinite()) return false
            if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return false
            return latitude != 0.0 || longitude != 0.0
        }
    }
}
