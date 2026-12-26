package com.focuslock.service.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import com.focuslock.data.repository.RuleRepository
import com.focuslock.domain.model.Rule
import com.focuslock.domain.model.RuleTriggerType
import com.focuslock.service.blocking.BlockingStateStore
import com.google.android.gms.location.Granularity
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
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
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/** Pure sample model used by the inverse-variance weighted centroid smoother. */
data class GeoSample(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val timestampMs: Long
)

/**
 * High-accuracy, battery-aware location refresher with:
 * - Multi-sample inverse-variance weighted averaging (smooths indoor GPS bounce)
 * - Mock/spoofed location rejection
 * - Smart power scaling (BALANCED when far, HIGH_ACCURACY when within 250m or fresh check)
 * - 2-hit debounce hysteresis before deactivating a zone (eliminates false drift exits)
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

    // Consecutive clearly-outside accurate fix counts per rule (debounce against indoor drift).
    private val outsideStreak = ConcurrentHashMap<String, Int>()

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

            val rules = runCatching { ruleRepository.getEnabledRulesSync() }
                .getOrDefault(emptyList())
                .filter { it.triggerType == RuleTriggerType.LOCATION_OR_WIFI }
            if (rules.isEmpty()) {
                outsideStreak.clear()
                return@withLock 0
            }

            val lastKnown = lastKnownLocation()?.takeUnless { isMock(it) }
            val nearZone = lastKnown != null && isNearAnyZone(lastKnown, rules)
            val useHighAccuracy = freshFix || nearZone

            val resolved: GeoSample = when {
                useHighAccuracy -> {
                    sampleBestFix(maxSamples = MAX_BURST_SAMPLES, timeoutMs = BURST_TIMEOUT_MS)
                        ?: singleCurrentLocation(highAccuracy = true)?.let(::toGeoSample)
                        ?: lastKnown?.let(::toGeoSample)
                }
                else -> {
                    lastKnown?.let(::toGeoSample)
                        ?: singleCurrentLocation(highAccuracy = false)?.let(::toGeoSample)
                }
            } ?: return@withLock 0

            val ageMs = (System.currentTimeMillis() - resolved.timestampMs).coerceAtLeast(0L)
            val canDeactivateWithFix = isAcceptableForDeactivation(ageMs, resolved.accuracyMeters)
            var activated = 0

            rules.forEach { rule ->
                val distance = FloatArray(1)
                Location.distanceBetween(
                    resolved.latitude,
                    resolved.longitude,
                    rule.latitude,
                    rule.longitude,
                    distance
                )
                val inside = isInside(distance[0], rule.radiusMeters, resolved.accuracyMeters)
                val clearlyOutside = canDeactivateWithFix &&
                    isClearlyOutside(distance[0], rule.radiusMeters, resolved.accuracyMeters)

                when {
                    inside -> {
                        outsideStreak.remove(rule.id)
                        blockingStateStore.setLocationActive(rule.id, true)
                        activated++
                    }
                    clearlyOutside -> {
                        val count = (outsideStreak[rule.id] ?: 0) + 1
                        outsideStreak[rule.id] = count
                        if (count >= EXIT_DEBOUNCE_HITS) {
                            outsideStreak.remove(rule.id)
                            blockingStateStore.setLocationActive(rule.id, false)
                        } else {
                            Timber.d("Rule ${rule.name}: exit hit $count/$EXIT_DEBOUNCE_HITS (waiting for confirmation)")
                        }
                    }
                    else -> {
                        // Ambiguous/noisy reading: keep current state unchanged.
                        outsideStreak.remove(rule.id)
                    }
                }
            }

            Timber.i(
                "Location refresh (%s): %.5f,%.5f acc=%.1fm age=%dms rules=%d activated=%d",
                if (useHighAccuracy) "HIGH-BURST" else "BALANCED",
                resolved.latitude, resolved.longitude, resolved.accuracyMeters, ageMs, rules.size, activated
            )
            activated
        }
    }

    /**
     * Collects a short burst of fine GPS fixes and computes an accuracy-weighted centroid.
     * Exits early as soon as a crisp fix (<= 8m) arrives or maxSamples is reached.
     */
    private suspend fun sampleBestFix(maxSamples: Int, timeoutMs: Long): GeoSample? {
        val samples = mutableListOf<GeoSample>()
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<GeoSample?> { cont ->
                val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1_200L)
                    .setMinUpdateIntervalMillis(800L)
                    .setGranularity(Granularity.GRANULARITY_FINE)
                    .setWaitForAccurateLocation(true)
                    .setMaxUpdates(maxSamples)
                    .build()

                val callback = object : LocationCallback() {
                    override fun onLocationResult(result: LocationResult) {
                        for (loc in result.locations) {
                            if (isMock(loc)) {
                                Timber.w("Rejected mock location fix")
                                continue
                            }
                            if (loc.accuracy > 0f) {
                                samples.add(toGeoSample(loc))
                            }
                        }
                        val bestAcc = samples.minOfOrNull { it.accuracyMeters } ?: Float.MAX_VALUE
                        if (samples.size >= maxSamples || (samples.size >= 2 && bestAcc <= CRISP_FIX_METERS)) {
                            fusedClient.removeLocationUpdates(this)
                            if (cont.isActive) cont.resume(computeWeightedCentroid(samples))
                        }
                    }
                }

                runCatching {
                    fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
                        .addOnFailureListener {
                            fusedClient.removeLocationUpdates(callback)
                            if (cont.isActive) cont.resume(computeWeightedCentroid(samples))
                        }
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }

                cont.invokeOnCancellation {
                    runCatching { fusedClient.removeLocationUpdates(callback) }
                }
            }
        } ?: computeWeightedCentroid(samples)
    }

    private fun isNearAnyZone(location: Location, rules: List<Rule>): Boolean {
        val distance = FloatArray(1)
        return rules.any { rule ->
            Location.distanceBetween(
                location.latitude,
                location.longitude,
                rule.latitude,
                rule.longitude,
                distance
            )
            distance[0] <= rule.radiusMeters + HIGH_ACCURACY_PROXIMITY_METERS
        }
    }

    private fun hasFineLocation(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private suspend fun singleCurrentLocation(highAccuracy: Boolean): Location? {
        val priority = if (highAccuracy) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }
        return runCatching {
            val token = CancellationTokenSource().token
            fusedClient.getCurrentLocation(priority, token)
                .awaitOrNull(10_000L)
                ?.takeUnless { isMock(it) }
        }.getOrNull()
    }

    private suspend fun lastKnownLocation(): Location? {
        val fused = runCatching {
            fusedClient.lastLocation.awaitOrNull(5_000L)
        }.getOrNull()?.takeUnless { isMock(it) }

        val managerLocation = runCatching {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                ?: return@runCatching null
            listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
                .mapNotNull { provider ->
                    runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
                }
                .filterNot { isMock(it) }
                .maxByOrNull { it.time }
        }.getOrNull()

        return listOfNotNull(fused, managerLocation).maxByOrNull { it.time }
    }

    private fun toGeoSample(loc: Location): GeoSample = GeoSample(
        latitude = loc.latitude,
        longitude = loc.longitude,
        accuracyMeters = loc.accuracy.takeIf { it > 0f } ?: 100f,
        timestampMs = loc.time
    )

    private suspend fun <T> Task<T>.awaitOrNull(timeoutMs: Long): T? =
        withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<T?> { continuation ->
                addOnSuccessListener { if (continuation.isActive) continuation.resume(it) }
                addOnFailureListener { if (continuation.isActive) continuation.resume(null) }
                addOnCanceledListener { if (continuation.isActive) continuation.resume(null) }
            }
        }

    companion object {
        private const val HIGH_ACCURACY_PROXIMITY_METERS = 250f
        private const val MAX_BURST_SAMPLES = 4
        private const val BURST_TIMEOUT_MS = 8_000L
        private const val CRISP_FIX_METERS = 8f
        private const val MAX_DEACTIVATION_AGE_MS = 60_000L
        const val MAX_DEACTIVATION_ACCURACY_METERS = 35f
        private const val EXIT_DEBOUNCE_HITS = 2

        @Suppress("DEPRECATION")
        fun isMock(location: Location): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                location.isMock
            } else {
                location.isFromMockProvider
            }
        }

        /**
         * Inverse-variance weighted centroid (`w = 1 / acc^2`). Drops noisy outliers (> 45m)
         * whenever higher-quality fixes are available so indoor jumps don't skew the result.
         */
        internal fun computeWeightedCentroid(samples: List<GeoSample>): GeoSample? {
            if (samples.isEmpty()) return null
            if (samples.size == 1) return samples.first()

            val crisp = samples.filter { it.accuracyMeters <= 45f }
            val usable = if (crisp.isNotEmpty()) crisp else samples

            var weightSum = 0.0
            var latSum = 0.0
            var lngSum = 0.0
            var bestAcc = Float.MAX_VALUE
            var latestTime = 0L

            for (s in usable) {
                val acc = s.accuracyMeters.coerceAtLeast(1f).toDouble()
                val w = 1.0 / (acc * acc)
                weightSum += w
                latSum += s.latitude * w
                lngSum += s.longitude * w
                if (s.accuracyMeters < bestAcc) bestAcc = s.accuracyMeters
                if (s.timestampMs > latestTime) latestTime = s.timestampMs
            }

            return GeoSample(
                latitude = latSum / weightSum,
                longitude = lngSum / weightSum,
                accuracyMeters = bestAcc,
                timestampMs = latestTime
            )
        }

        /**
         * Only fresh (<= 60s) and reasonably accurate (<= 35m) fixes may deactivate a zone;
         * noisy indoor drift will never silently unlock Study Room mode.
         */
        internal fun isAcceptableForDeactivation(ageMs: Long, accuracyMeters: Float): Boolean =
            ageMs <= MAX_DEACTIVATION_AGE_MS && accuracyMeters in 0.1f..MAX_DEACTIVATION_ACCURACY_METERS

        internal fun accuracyQualityLabel(accuracyMeters: Float): String = when {
            accuracyMeters <= 10f -> "±${accuracyMeters.toInt()}m · High"
            accuracyMeters <= 25f -> "±${accuracyMeters.toInt()}m · Good"
            else -> "±${accuracyMeters.toInt()}m · Weak"
        }

        internal fun isInside(distanceMeters: Float, radiusMeters: Int, accuracyMeters: Float): Boolean =
            distanceMeters <= radiusMeters + accuracyMeters.coerceIn(0f, 10f)

        internal fun isClearlyOutside(distanceMeters: Float, radiusMeters: Int, accuracyMeters: Float): Boolean =
            distanceMeters > radiusMeters + accuracyMeters.coerceIn(0f, 10f) + 8f
    }
}
