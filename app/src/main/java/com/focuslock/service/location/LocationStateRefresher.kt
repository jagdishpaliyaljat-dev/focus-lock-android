package com.focuslock.service.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import com.focuslock.data.repository.RuleRepository
import com.focuslock.domain.model.Rule
import com.focuslock.domain.model.RuleTriggerType
import com.focuslock.service.BlockingForegroundService
import com.focuslock.service.blocking.BlockingStateStore
import com.focuslock.util.PermissionUtils
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.FusedLocationProviderClient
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Pure sample model used by the inverse-variance weighted centroid smoother. */
data class GeoSample(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val timestampMs: Long
)

/** Live diagnostic state for rules UI and troubleshooting. */
data class LocationDiagnostic(
    val lastSample: GeoSample? = null,
    val ruleDistancesMeters: Map<String, Float> = emptyMap(),
    val precisionTrackingActive: Boolean = false,
    val gpsEnabled: Boolean = true
)

/**
 * High-accuracy, battery-aware location engine built to make small zones (10-50m) reliable:
 * - Multi-sample inverse-variance weighted centroid averaging with spatial outlier rejection
 * - Accuracy-aware last-known selection (never lets a newer 500m cell fix beat a fresh 8m GPS fix)
 * - Zero-stale high-accuracy CurrentLocationRequest fallback
 * - Mock/spoofed location rejection
 * - Adaptive continuous high-accuracy tracking when near/inside a zone, auto-stopping when far
 * - Accuracy-gated activation (rejects coarse cell fixes) & 2-hit debounce hysteresis on exit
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
    private val ruleDistances = ConcurrentHashMap<String, Float>()

    // Rolling window for continuous precision tracking fixes.
    private val rollingLock = Any()
    private val rollingSamples = mutableListOf<GeoSample>()

    private val trackingLock = Any()
    @Volatile private var precisionCallback: LocationCallback? = null
    @Volatile private var precisionKeepAliveUntilElapsedMs: Long = 0L

    private val _diagnosticFlow = MutableStateFlow(LocationDiagnostic())
    val diagnosticFlow: StateFlow<LocationDiagnostic> = _diagnosticFlow.asStateFlow()

    fun isPrecisionTrackingActive(): Boolean = precisionCallback != null

    fun requestRefresh(freshFix: Boolean = false, forcePrecision: Boolean = false) {
        scope.launch {
            runCatching { refreshNow(freshFix, forcePrecision) }
                .onFailure { Timber.w(it, "Location state refresh failed") }
        }
    }

    /** Clears debounce/distance state when a rule's location or radius is edited. */
    fun resetRuleState(ruleId: String) {
        outsideStreak.remove(ruleId)
        ruleDistances.remove(ruleId)
    }

    /** Removes stale state for deleted or disabled rules. */
    fun pruneRuleStates(validIds: Set<String>) {
        outsideStreak.keys.retainAll(validIds)
        ruleDistances.keys.retainAll(validIds)
    }

    /** Re-syncs foreground service geofences, FGS location type, and adaptive tracking. */
    fun onRulesChanged() {
        BlockingForegroundService.syncRules(context)
    }

    /** Extends continuous precision tracking window (e.g., on outer geofence ENTER/DWELL). */
    fun activatePrecisionWindow(durationMs: Long = PRECISION_WINDOW_MS) {
        precisionKeepAliveUntilElapsedMs = maxOf(
            precisionKeepAliveUntilElapsedMs,
            SystemClock.elapsedRealtime() + durationMs
        )
        startPrecisionTracking()
    }

    /** Returns how many rules were activated. Safe to call from a ViewModel or receiver coroutine. */
    suspend fun refreshNow(
        freshFix: Boolean = false,
        forcePrecision: Boolean = false
    ): Int = withContext(Dispatchers.IO) {
        mutex.withLock {
            val gpsEnabled = PermissionUtils.isLocationServicesEnabled(context)
            if (!PermissionUtils.hasFineLocation(context)) {
                stopPrecisionTracking()
                _diagnosticFlow.value = _diagnosticFlow.value.copy(
                    precisionTrackingActive = false,
                    gpsEnabled = gpsEnabled
                )
                return@withLock 0
            }

            val rules = eligibleLocationRules()
            if (rules.isEmpty()) {
                outsideStreak.clear()
                ruleDistances.clear()
                stopPrecisionTracking()
                _diagnosticFlow.value = LocationDiagnostic(
                    lastSample = _diagnosticFlow.value.lastSample,
                    ruleDistancesMeters = emptyMap(),
                    precisionTrackingActive = false,
                    gpsEnabled = gpsEnabled
                )
                return@withLock 0
            }
            pruneRuleStates(rules.mapTo(mutableSetOf()) { it.id })

            val nowMs = System.currentTimeMillis()
            val allLastKnown = collectLastKnownSamples()
            val freshLastKnown = selectBestLastKnown(allLastKnown, nowMs, MAX_LAST_KNOWN_AGE_MS)
            val staleFallback = allLastKnown.maxByOrNull { it.timestampMs }

            val anyRuleActive = rules.any { it.id in blockingStateStore.locationActiveRuleIdsFlow.value }
            val nearZone = (freshLastKnown ?: staleFallback)?.let { isNearAnyZone(it, rules) } ?: false
            val useHighAccuracy = freshFix || forcePrecision || nearZone || anyRuleActive

            val resolved: GeoSample = when {
                useHighAccuracy -> {
                    sampleBestFix(fusedClient, maxSamples = MAX_BURST_SAMPLES, timeoutMs = BURST_TIMEOUT_MS)
                        ?: singleCurrentLocation(fusedClient, highAccuracy = true, timeoutMs = CURRENT_LOC_TIMEOUT_MS)
                        ?: freshLastKnown
                        ?: staleFallback
                }
                freshLastKnown != null -> freshLastKnown
                else -> {
                    // Never silently reuse a stale fix from earlier in the day!
                    singleCurrentLocation(fusedClient, highAccuracy = false, timeoutMs = CURRENT_LOC_TIMEOUT_MS)
                        ?: sampleBestFix(fusedClient, maxSamples = 3, timeoutMs = 8_000L)
                        ?: staleFallback
                }
            } ?: run {
                _diagnosticFlow.value = _diagnosticFlow.value.copy(gpsEnabled = gpsEnabled)
                return@withLock 0
            }

            val resolvedAgeMs = (System.currentTimeMillis() - resolved.timestampMs).coerceAtLeast(0L)
            val activated = evaluateSampleInternal(resolved, rules, resolvedAgeMs, gpsEnabled)

            if (forcePrecision) {
                activatePrecisionWindow()
            } else {
                updateAdaptiveTracking(resolved, rules, resolvedAgeMs)
            }

            Timber.i(
                "Location refresh (%s): %.5f,%.5f acc=%.1fm age=%dms rules=%d activated=%d precision=%s",
                if (useHighAccuracy) "HIGH-BURST" else "BALANCED",
                resolved.latitude,
                resolved.longitude,
                resolved.accuracyMeters,
                resolvedAgeMs,
                rules.size,
                activated,
                isPrecisionTrackingActive()
            )
            activated
        }
    }

    @SuppressLint("MissingPermission")
    fun startPrecisionTracking() {
        if (!PermissionUtils.hasFineLocation(context)) return
        synchronized(trackingLock) {
            if (precisionCallback != null) return
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, PRECISION_INTERVAL_MS)
                .setMinUpdateIntervalMillis(PRECISION_MIN_INTERVAL_MS)
                .setGranularity(Granularity.GRANULARITY_FINE)
                // Always deliver fixes immediately instead of stalling indefinitely indoors.
                .setWaitForAccurateLocation(false)
                .build()

            val callback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    val nowMs = System.currentTimeMillis()
                    val validNew = result.locations
                        .filterNot { isMock(it) }
                        .filter { it.accuracy > 0f }
                        .map(::toGeoSample)
                    if (validNew.isEmpty()) return

                    val smoothed = synchronized(rollingLock) {
                        rollingSamples.addAll(validNew)
                        rollingSamples.removeAll { (nowMs - it.timestampMs) > ROLLING_WINDOW_MS }
                        while (rollingSamples.size > MAX_ROLLING_SAMPLES) {
                            rollingSamples.removeAt(0)
                        }
                        computeWeightedCentroid(rollingSamples.toList())
                    } ?: return

                    scope.launch {
                        mutex.withLock {
                            val rules = eligibleLocationRules()
                            if (rules.isEmpty()) {
                                stopPrecisionTracking()
                                return@withLock
                            }
                            pruneRuleStates(rules.mapTo(mutableSetOf()) { it.id })
                            val ageMs = (System.currentTimeMillis() - smoothed.timestampMs).coerceAtLeast(0L)
                            val gpsEnabled = PermissionUtils.isLocationServicesEnabled(context)
                            evaluateSampleInternal(smoothed, rules, ageMs, gpsEnabled)
                            updateAdaptiveTracking(smoothed, rules, ageMs)
                        }
                    }
                }
            }

            runCatching {
                fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
                    .addOnSuccessListener {
                        Timber.i("Started continuous precision tracking (${PRECISION_INTERVAL_MS / 1000}s interval)")
                    }
                    .addOnFailureListener { e ->
                        Timber.w(e, "Failed to start precision tracking")
                        synchronized(trackingLock) {
                            if (precisionCallback === callback) precisionCallback = null
                        }
                        _diagnosticFlow.value = _diagnosticFlow.value.copy(precisionTrackingActive = false)
                    }
                precisionCallback = callback
                _diagnosticFlow.value = _diagnosticFlow.value.copy(precisionTrackingActive = true)
            }.onFailure { e ->
                Timber.w(e, "Precision tracking request exception")
            }
        }
    }

    fun stopPrecisionTracking() {
        val toRemove = synchronized(trackingLock) {
            val cb = precisionCallback
            precisionCallback = null
            cb
        } ?: return
        synchronized(rollingLock) { rollingSamples.clear() }
        runCatching { fusedClient.removeLocationUpdates(toRemove) }
        _diagnosticFlow.value = _diagnosticFlow.value.copy(precisionTrackingActive = false)
        Timber.i("Stopped continuous precision tracking (returned to low-power geofence mode)")
    }

    private fun updateAdaptiveTracking(sample: GeoSample, rules: List<Rule>, ageMs: Long) {
        val activeIds = blockingStateStore.locationActiveRuleIdsFlow.value
        val anyRuleActive = rules.any { it.id in activeIds }
        val nearAnyZone = isNearAnyZone(sample, rules)
        val inKeepAliveWindow = SystemClock.elapsedRealtime() < precisionKeepAliveUntilElapsedMs
        val reliableFixForExit = ageMs <= MAX_DEACTIVATION_AGE_MS && sample.accuracyMeters <= MAX_ACTIVATION_ACCURACY_FLOOR_METERS

        when {
            anyRuleActive || nearAnyZone || inKeepAliveWindow -> {
                startPrecisionTracking()
            }
            reliableFixForExit && !isWithinStopBuffer(sample, rules) -> {
                stopPrecisionTracking()
            }
        }
    }

    private fun evaluateSampleInternal(
        resolved: GeoSample,
        rules: List<Rule>,
        ageMs: Long,
        gpsEnabled: Boolean
    ): Int {
        val canDeactivateWithFix = isAcceptableForDeactivation(ageMs, resolved.accuracyMeters)
        val distanceBuffer = FloatArray(1)
        var activated = 0

        rules.forEach { rule ->
            Location.distanceBetween(
                resolved.latitude,
                resolved.longitude,
                rule.latitude,
                rule.longitude,
                distanceBuffer
            )
            val dist = distanceBuffer[0]
            ruleDistances[rule.id] = dist

            val canActivateWithFix = isAcceptableForActivation(ageMs, resolved.accuracyMeters, rule.radiusMeters)
            val inside = canActivateWithFix && isInside(dist, rule.radiusMeters, resolved.accuracyMeters)
            val clearlyOutside = canDeactivateWithFix &&
                isClearlyOutside(dist, rule.radiusMeters, resolved.accuracyMeters)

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
                        Timber.d(
                            "Rule %s: exit hit %d/%d (dist=%.1fm, radius=%dm, acc=%.1fm)",
                            rule.name,
                            count,
                            EXIT_DEBOUNCE_HITS,
                            dist,
                            rule.radiusMeters,
                            resolved.accuracyMeters
                        )
                    }
                }
                else -> {
                    // Ambiguous/noisy reading: keep current state unchanged.
                    outsideStreak.remove(rule.id)
                }
            }
        }

        _diagnosticFlow.value = LocationDiagnostic(
            lastSample = resolved,
            ruleDistancesMeters = ruleDistances.toMap(),
            precisionTrackingActive = isPrecisionTrackingActive(),
            gpsEnabled = gpsEnabled
        )
        return activated
    }

    private suspend fun eligibleLocationRules(): List<Rule> =
        runCatching { ruleRepository.getEnabledRulesSync() }
            .getOrDefault(emptyList())
            .filter {
                it.triggerType == RuleTriggerType.LOCATION_OR_WIFI &&
                    GeofenceManager.isValidCoordinate(it.latitude, it.longitude)
            }

    private fun isNearAnyZone(sample: GeoSample, rules: List<Rule>): Boolean {
        val distance = FloatArray(1)
        // Include capped accuracy so a coarse fix landing near the edge still wakes high-accuracy GPS.
        val uncertaintyPad = sample.accuracyMeters.coerceIn(0f, MAX_NEAR_UNCERTAINTY_PAD_METERS)
        return rules.any { rule ->
            Location.distanceBetween(
                sample.latitude,
                sample.longitude,
                rule.latitude,
                rule.longitude,
                distance
            )
            distance[0] <= rule.radiusMeters + HIGH_ACCURACY_PROXIMITY_METERS + uncertaintyPad
        }
    }

    private fun isWithinStopBuffer(sample: GeoSample, rules: List<Rule>): Boolean {
        val distance = FloatArray(1)
        return rules.any { rule ->
            Location.distanceBetween(
                sample.latitude,
                sample.longitude,
                rule.latitude,
                rule.longitude,
                distance
            )
            distance[0] <= rule.radiusMeters + STOP_PRECISION_BUFFER_METERS
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun collectLastKnownSamples(): List<GeoSample> {
        val candidates = mutableListOf<GeoSample>()
        runCatching {
            fusedClient.lastLocation.awaitOrNull(4_000L)
                ?.takeUnless { isMock(it) }
                ?.takeIf { it.accuracy > 0f }
                ?.let { candidates.add(toGeoSample(it)) }
        }
        runCatching {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                ?: return@runCatching
            listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).forEach { provider ->
                runCatching { lm.getLastKnownLocation(provider) }
                    .getOrNull()
                    ?.takeUnless { isMock(it) }
                    ?.takeIf { it.accuracy > 0f }
                    ?.let { candidates.add(toGeoSample(it)) }
            }
        }
        return candidates
    }

    companion object {
        private const val HIGH_ACCURACY_PROXIMITY_METERS = 250f
        private const val STOP_PRECISION_BUFFER_METERS = 350f
        private const val MAX_NEAR_UNCERTAINTY_PAD_METERS = 1_500f

        private const val MAX_BURST_SAMPLES = 5
        private const val BURST_TIMEOUT_MS = 12_000L
        private const val CURRENT_LOC_TIMEOUT_MS = 10_000L
        private const val CRISP_FIX_METERS = 12f
        private const val GOOD_FIX_METERS = 25f
        private const val USABLE_BURST_MAX_ACCURACY_METERS = 100f

        private const val PRECISION_INTERVAL_MS = 10_000L
        private const val PRECISION_MIN_INTERVAL_MS = 5_000L
        private const val PRECISION_WINDOW_MS = 90_000L
        private const val ROLLING_WINDOW_MS = 25_000L
        private const val MAX_ROLLING_SAMPLES = 3

        private const val MAX_LAST_KNOWN_AGE_MS = 45_000L
        private const val MAX_ACTIVATION_AGE_MS = 90_000L
        private const val MAX_ACTIVATION_ACCURACY_FLOOR_METERS = 50f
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

        private fun toGeoSample(loc: Location): GeoSample = GeoSample(
            latitude = loc.latitude,
            longitude = loc.longitude,
            accuracyMeters = loc.accuracy.takeIf { it > 0f } ?: 100f,
            timestampMs = loc.time
        )

        /**
         * Shared high-accuracy multi-sample fetcher used by both background evaluation
         * and [com.focuslock.presentation.ui.rules.MapPickerScreen] so pins saved for 25m
         * zones are centered on an accurate GPS centroid rather than a stale cached fix.
         */
        @SuppressLint("MissingPermission")
        suspend fun fetchAccurateFix(
            context: Context,
            maxSamples: Int = 4,
            timeoutMs: Long = 10_000L
        ): GeoSample? {
            if (!PermissionUtils.hasFineLocation(context) && !PermissionUtils.hasCoarseLocation(context)) {
                return null
            }
            val client = LocationServices.getFusedLocationProviderClient(context)
            return sampleBestFix(client, maxSamples = maxSamples, timeoutMs = timeoutMs)
                ?: singleCurrentLocation(client, highAccuracy = PermissionUtils.hasFineLocation(context), timeoutMs = CURRENT_LOC_TIMEOUT_MS)
        }

        @SuppressLint("MissingPermission")
        private suspend fun sampleBestFix(
            fusedClient: FusedLocationProviderClient,
            maxSamples: Int,
            timeoutMs: Long
        ): GeoSample? {
            val usableSamples = mutableListOf<GeoSample>()
            val fallbackSamples = mutableListOf<GeoSample>()
            val lock = Any()

            val completed = withTimeoutOrNull(timeoutMs) {
                suspendCancellableCoroutine<GeoSample?> { cont ->
                    val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1_000L)
                        .setMinUpdateIntervalMillis(500L)
                        .setGranularity(Granularity.GRANULARITY_FINE)
                        // Crucial for indoor 25m zones: receive fused fixes immediately instead of stalling to timeout.
                        .setWaitForAccurateLocation(false)
                        .setMaxUpdates(maxSamples + 2)
                        .build()

                    val callback = object : LocationCallback() {
                        override fun onLocationResult(result: LocationResult) {
                            val doneSample = synchronized(lock) {
                                for (loc in result.locations) {
                                    if (isMock(loc)) {
                                        Timber.w("Rejected mock location fix")
                                        continue
                                    }
                                    if (loc.accuracy <= 0f) continue
                                    val sample = toGeoSample(loc)
                                    fallbackSamples.add(sample)
                                    if (sample.accuracyMeters <= USABLE_BURST_MAX_ACCURACY_METERS) {
                                        usableSamples.add(sample)
                                    }
                                }
                                val crispCount = usableSamples.count { it.accuracyMeters <= CRISP_FIX_METERS }
                                val goodCount = usableSamples.count { it.accuracyMeters <= GOOD_FIX_METERS }
                                when {
                                    usableSamples.size >= maxSamples -> computeWeightedCentroid(usableSamples.toList())
                                    crispCount >= 2 -> computeWeightedCentroid(usableSamples.toList())
                                    goodCount >= 3 -> computeWeightedCentroid(usableSamples.toList())
                                    else -> null
                                }
                            }
                            if (doneSample != null) {
                                runCatching { fusedClient.removeLocationUpdates(this) }
                                if (cont.isActive) cont.resume(doneSample)
                            }
                        }
                    }

                    runCatching {
                        fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
                            .addOnFailureListener {
                                runCatching { fusedClient.removeLocationUpdates(callback) }
                                val best = synchronized(lock) {
                                    computeWeightedCentroid(if (usableSamples.isNotEmpty()) usableSamples.toList() else fallbackSamples.toList())
                                }
                                if (cont.isActive) cont.resume(best)
                            }
                    }.onFailure {
                        if (cont.isActive) cont.resume(null)
                    }

                    cont.invokeOnCancellation {
                        runCatching { fusedClient.removeLocationUpdates(callback) }
                    }
                }
            }
            return completed ?: synchronized(lock) {
                computeWeightedCentroid(if (usableSamples.isNotEmpty()) usableSamples.toList() else fallbackSamples.toList())
            }
        }

        @SuppressLint("MissingPermission")
        private suspend fun singleCurrentLocation(
            fusedClient: FusedLocationProviderClient,
            highAccuracy: Boolean,
            timeoutMs: Long
        ): GeoSample? {
            val request = CurrentLocationRequest.Builder()
                .setPriority(if (highAccuracy) Priority.PRIORITY_HIGH_ACCURACY else Priority.PRIORITY_BALANCED_POWER_ACCURACY)
                .setGranularity(if (highAccuracy) Granularity.GRANULARITY_FINE else Granularity.GRANULARITY_COARSE)
                .setMaxUpdateAgeMillis(if (highAccuracy) 0L else 30_000L)
                .setDurationMillis(timeoutMs)
                .build()

            val cts = CancellationTokenSource()
            return try {
                fusedClient.getCurrentLocation(request, cts.token)
                    .awaitOrNull(timeoutMs + 1_000L)
                    ?.takeUnless { isMock(it) }
                    ?.takeIf { it.accuracy > 0f }
                    ?.let(::toGeoSample)
            } catch (t: Throwable) {
                Timber.w(t, "getCurrentLocation failed")
                null
            } finally {
                cts.cancel()
            }
        }

        private suspend fun <T> Task<T>.awaitOrNull(timeoutMs: Long): T? =
            withTimeoutOrNull(timeoutMs) {
                suspendCancellableCoroutine<T?> { continuation ->
                    addOnSuccessListener { if (continuation.isActive) continuation.resume(it) }
                    addOnFailureListener { if (continuation.isActive) continuation.resume(null) }
                    addOnCanceledListener { if (continuation.isActive) continuation.resume(null) }
                }
            }

        /**
         * Selects the best recent last-known fix by accuracy with a mild age penalty so a
         * 5-second-old 8m GPS fix always beats a 1-second-old 500m cell-tower fix.
         */
        internal fun selectBestLastKnown(
            candidates: List<GeoSample>,
            nowMs: Long,
            maxAgeMs: Long = MAX_LAST_KNOWN_AGE_MS
        ): GeoSample? {
            val fresh = candidates.filter { sample ->
                sample.accuracyMeters > 0f && (nowMs - sample.timestampMs) in 0L..maxAgeMs
            }
            if (fresh.isEmpty()) return null
            return fresh.minByOrNull { sample ->
                val ageSeconds = ((nowMs - sample.timestampMs).coerceAtLeast(0L)) / 1000f
                sample.accuracyMeters + ageSeconds * 0.25f
            }
        }

        /**
         * Inverse-variance weighted centroid (`w = 1 / acc^2`). Drops noisy outliers (> 45m)
         * and spatial multipath spikes far from the median sample when cleaner fixes exist.
         */
        internal fun computeWeightedCentroid(samples: List<GeoSample>): GeoSample? {
            if (samples.isEmpty()) return null
            if (samples.size == 1) return samples.first()

            val crisp = samples.filter { it.accuracyMeters <= 45f }
            val qualityFiltered = when {
                crisp.isNotEmpty() -> crisp
                else -> samples.filter { it.accuracyMeters <= USABLE_BURST_MAX_ACCURACY_METERS }.ifEmpty { samples }
            }

            // Spatial outlier rejection when >= 3 samples exist.
            val usable = if (qualityFiltered.size >= 3) {
                val sortedLats = qualityFiltered.map { it.latitude }.sorted()
                val sortedLngs = qualityFiltered.map { it.longitude }.sorted()
                val sortedAcc = qualityFiltered.map { it.accuracyMeters }.sorted()
                val medLat = sortedLats[sortedLats.size / 2]
                val medLng = sortedLngs[sortedLngs.size / 2]
                val medAcc = sortedAcc[sortedAcc.size / 2]
                val maxSpread = maxOf(45f, medAcc * 2.5f)
                qualityFiltered.filter {
                    haversineMeters(it.latitude, it.longitude, medLat, medLng) <= maxSpread
                }.ifEmpty { qualityFiltered }
            } else {
                qualityFiltered
            }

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

        /** Pure JVM great-circle distance helper in meters. */
        internal fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Float {
            val earthRadius = 6_371_000.0
            val dLat = Math.toRadians(lat2 - lat1)
            val dLng = Math.toRadians(lng2 - lng1)
            val rLat1 = Math.toRadians(lat1)
            val rLat2 = Math.toRadians(lat2)
            val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(rLat1) * cos(rLat2) * sin(dLng / 2) * sin(dLng / 2)
            val c = 2 * asin(sqrt(a.coerceIn(0.0, 1.0)))
            return (earthRadius * c).toFloat()
        }

        /**
         * Prevents ultra-coarse cell-tower fixes (e.g., ±300m) or stale fixes from falsely
         * activating a small 10m-50m focus zone.
         */
        internal fun isAcceptableForActivation(ageMs: Long, accuracyMeters: Float, radiusMeters: Int): Boolean {
            val maxAcc = maxOf(MAX_ACTIVATION_ACCURACY_FLOOR_METERS, radiusMeters * 1.5f)
            return ageMs in 0L..MAX_ACTIVATION_AGE_MS && accuracyMeters in 0.1f..maxAcc
        }

        /**
         * Only fresh (<= 60s) and reasonably accurate (<= 35m) fixes may deactivate a zone;
         * noisy indoor drift will never silently unlock Study Room mode.
         */
        internal fun isAcceptableForDeactivation(ageMs: Long, accuracyMeters: Float): Boolean =
            ageMs in 0L..MAX_DEACTIVATION_AGE_MS && accuracyMeters in 0.1f..MAX_DEACTIVATION_ACCURACY_METERS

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
