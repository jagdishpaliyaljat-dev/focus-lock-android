package com.focuslock.service.location

import android.location.LocationManager
import kotlin.math.sqrt

/**
 * Lightweight 2D scalar-variance Kalman filter tailored for smartphone GNSS tracking
 * around small (10m–50m) focus zones:
 * - Stationary fixes smoothly converge toward the true center and reduce random jitter.
 * - Walking/moving updates inflate process variance proportional to elapsed time so position tracks live.
 * - Single noisy multipath/cell spikes are heavily damped instead of yanking the state.
 * - Provider-aware measurement noise trusts satellite GPS fixes more than Wi-Fi/cell triangulation.
 */
class GeoKalmanFilter(
    private val processNoiseSpeedMps: Float = 1.4f,
    private val minAccuracyFloorMeters: Float = 3.0f
) {
    private var lat: Double = 0.0
    private var lng: Double = 0.0
    private var varianceM2: Double = -1.0
    private var lastWallMs: Long = 0L
    private var lastElapsedMs: Long? = null
    private var lastProvider: String? = null

    @Synchronized
    fun reset() {
        lat = 0.0
        lng = 0.0
        varianceM2 = -1.0
        lastWallMs = 0L
        lastElapsedMs = null
        lastProvider = null
    }

    @Synchronized
    fun seed(sample: GeoSample) {
        val acc = sample.accuracyMeters.coerceAtLeast(minAccuracyFloorMeters).toDouble()
        lat = sample.latitude
        lng = sample.longitude
        varianceM2 = acc * acc
        lastWallMs = sample.timestampMs
        lastElapsedMs = sample.elapsedRealtimeMs
        lastProvider = sample.provider
    }

    @Synchronized
    fun process(sample: GeoSample): GeoSample {
        val rawAcc = sample.accuracyMeters.coerceAtLeast(minAccuracyFloorMeters)
        val providerScale = providerNoiseMultiplier(sample.provider)
        val measuredAcc = rawAcc * providerScale
        var measurementVar = (measuredAcc * measuredAcc).toDouble()

        if (varianceM2 < 0.0) {
            lat = sample.latitude
            lng = sample.longitude
            varianceM2 = measurementVar
            lastWallMs = sample.timestampMs
            lastElapsedMs = sample.elapsedRealtimeMs
            lastProvider = sample.provider
            return sample.copy(accuracyMeters = sqrt(varianceM2).toFloat().coerceAtLeast(minAccuracyFloorMeters))
        }

        val dtMs = computeDeltaMs(sample)
        if (dtMs > 30_000L) {
            // Long gap — start fresh from the new sample rather than blending stale state.
            seed(sample)
            return sample.copy(accuracyMeters = rawAcc)
        }

        // Predict step: grow position uncertainty based on realistic human movement speed.
        val dtSec = (dtMs / 1000.0).coerceAtLeast(0.0)
        val effectiveSpeed = if ((sample.speedMps ?: 0f) > processNoiseSpeedMps) {
            sample.speedMps!!.toDouble().coerceAtMost(25.0)
        } else {
            processNoiseSpeedMps.toDouble()
        }
        if (dtSec > 0.0) {
            varianceM2 += (dtSec * effectiveSpeed) * (dtSec * effectiveSpeed)
        }

        // Innovation (residual) gating: damp multipath/cell outliers; snap only on crisp fixes.
        val residualMeters = LocationStateRefresher.haversineMeters(lat, lng, sample.latitude, sample.longitude)
        val expectedSpread = sqrt(varianceM2 + measurementVar).toFloat()
        if (residualMeters > maxOf(20f, expectedSpread * 3.0f)) {
            if (rawAcc <= 15f) {
                seed(sample)
                return sample.copy(accuracyMeters = rawAcc)
            }
            measurementVar *= 9.0
        }

        val gain = varianceM2 / (varianceM2 + measurementVar)
        lat += gain * (sample.latitude - lat)
        lng += gain * (sample.longitude - lng)
        varianceM2 = ((1.0 - gain) * varianceM2).coerceAtLeast((minAccuracyFloorMeters * minAccuracyFloorMeters).toDouble())

        lastWallMs = maxOf(lastWallMs, sample.timestampMs)
        if (sample.elapsedRealtimeMs != null && (lastElapsedMs == null || sample.elapsedRealtimeMs > lastElapsedMs!!)) {
            lastElapsedMs = sample.elapsedRealtimeMs
        }
        if (gain >= 0.35 || sample.provider.equals(LocationManager.GPS_PROVIDER, ignoreCase = true)) {
            lastProvider = sample.provider ?: lastProvider
        }

        val filteredAcc = sqrt(varianceM2).toFloat().coerceAtLeast(minAccuracyFloorMeters)
        return GeoSample(
            latitude = lat,
            longitude = lng,
            accuracyMeters = filteredAcc,
            timestampMs = lastWallMs,
            elapsedRealtimeMs = lastElapsedMs,
            speedMps = sample.speedMps,
            provider = lastProvider
        )
    }

    private fun computeDeltaMs(sample: GeoSample): Long {
        val elapsedPrev = lastElapsedMs
        val elapsedCurr = sample.elapsedRealtimeMs
        val raw = if (elapsedPrev != null && elapsedCurr != null && elapsedPrev > 0L && elapsedCurr > 0L) {
            elapsedCurr - elapsedPrev
        } else {
            sample.timestampMs - lastWallMs
        }
        return raw.coerceAtLeast(0L)
    }

    companion object {
        internal fun providerNoiseMultiplier(provider: String?): Float = when {
            provider.equals(LocationManager.GPS_PROVIDER, ignoreCase = true) -> 0.85f
            provider.equals(LocationManager.NETWORK_PROVIDER, ignoreCase = true) -> 1.6f
            else -> 1.0f
        }
    }
}
