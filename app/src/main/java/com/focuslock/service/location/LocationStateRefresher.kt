package com.focuslock.service.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.focuslock.data.repository.RuleRepository
import com.focuslock.service.blocking.BlockingStateStore
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.gms.tasks.Task
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * Seeds and refreshes location-active rule state from the device's current/last known
 * position. Google's geofence ENTER broadcast can lag by minutes and is not delivered
 * at all after a process restart while the user is already inside the zone, so this
 * closes that gap. Geofence EXIT remains the authority for leaving a zone.
 */
@Singleton
class LocationStateRefresher @Inject constructor(
    @ApplicationContext private val context: Context,
    private val ruleRepository: RuleRepository,
    private val blockingStateStore: BlockingStateStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val fusedClient by lazy { LocationServices.getFusedLocationProviderClient(context) }

    fun requestRefresh(freshFix: Boolean = false) {
        scope.launch {
            runCatching { refreshNow(freshFix) }
                .onFailure { Timber.w(it, "Location state refresh failed") }
        }
    }

    /** Returns how many rules were activated. Safe to call from a ViewModel coroutine. */
    suspend fun refreshNow(freshFix: Boolean = false): Int = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!hasFineLocation()) return@withLock 0

            val location = if (freshFix) {
                currentLocation() ?: lastKnownLocation()
            } else {
                lastKnownLocation() ?: currentLocation()
            } ?: return@withLock 0

            val rules = runCatching { ruleRepository.getEnabledRulesSync() }.getOrDefault(emptyList())
            if (rules.isEmpty()) return@withLock 0

            val ageMs = (System.currentTimeMillis() - location.time).coerceAtLeast(0L)
            // A stale last-known fix may activate, but only a fresh fix may deactivate.
            val freshEnoughForDeactivation = ageMs <= 2 * 60_000L
            val accuracy = location.accuracy.takeIf { it > 0f } ?: 100f
            var activated = 0

            rules.forEach { rule ->
                val distance = FloatArray(1)
                Location.distanceBetween(
                    location.latitude,
                    location.longitude,
                    rule.latitude,
                    rule.longitude,
                    distance
                )
                val inside = isInside(distance[0], rule.radiusMeters, accuracy)
                val clearlyOutside = freshEnoughForDeactivation &&
                        isClearlyOutside(distance[0], rule.radiusMeters, accuracy)

                when {
                    inside -> {
                        blockingStateStore.setLocationActive(rule.id, true)
                        activated++
                    }
                    // WiFi-only rules are owned by WifiTriggerMonitor; geofence EXIT clears the rest.
                    clearlyOutside && rule.wifiSsid.isNullOrBlank() ->
                        blockingStateStore.setLocationActive(rule.id, false)
                }
            }

            Timber.i(
                "Location refresh: %.5f,%.5f acc=%.0fm age=%dms rules=%d activated=%d",
                location.latitude, location.longitude, location.accuracy, ageMs, rules.size, activated
            )
            activated
        }
    }

    private fun hasFineLocation(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED

    private suspend fun currentLocation(): Location? {
        return runCatching {
            val token = CancellationTokenSource().token
            fusedClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, token)
                .awaitOrNull(12_000L)
        }.getOrNull()
    }

    private suspend fun lastKnownLocation(): Location? {
        val fused = runCatching {
            fusedClient.lastLocation.awaitOrNull(5_000L)
        }.getOrNull()

        val managerLocation = runCatching {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                ?: return@runCatching null
            listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
                .mapNotNull { provider ->
                    runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
                }
                .maxByOrNull { it.time }
        }.getOrNull()

        return listOfNotNull(fused, managerLocation).maxByOrNull { it.time }
    }

    private suspend fun <T> Task<T>.awaitOrNull(timeoutMs: Long): T? =
        withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<T?> { continuation ->
                addOnSuccessListener { if (continuation.isActive) continuation.resume(it) }
                addOnFailureListener { if (continuation.isActive) continuation.resume(null) }
                addOnCanceledListener { if (continuation.isActive) continuation.resume(null) }
            }
        }

    companion object {
        /**
         * Strict 10m-zone entry: inside when distance is within radius plus a capped
         * GPS accuracy allowance (max 10m). Capping prevents a noisy fix from inflating a
         * small zone too much.
         */
        internal fun isInside(distanceMeters: Float, radiusMeters: Int, accuracyMeters: Float): Boolean =
            distanceMeters <= radiusMeters + accuracyMeters.coerceIn(0f, 10f)

        /**
         * Exit requires a clear hysteresis margin beyond the (capped-accuracy) entry edge.
         * This avoids GPS jitter flapping while keeping 10m zones tight.
         */
        internal fun isClearlyOutside(distanceMeters: Float, radiusMeters: Int, accuracyMeters: Float): Boolean =
            distanceMeters > radiusMeters + accuracyMeters.coerceIn(0f, 10f) + 8f
    }
}
