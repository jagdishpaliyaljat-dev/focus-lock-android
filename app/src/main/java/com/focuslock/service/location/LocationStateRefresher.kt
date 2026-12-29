package com.focuslock.service.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.GnssStatus
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Handler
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
import kotlinx.coroutines.CoroutineExceptionHandler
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
    val timestampMs: Long,
    /** Monotonic elapsedRealtime timestamp (ms) when available; avoids wall-clock skew. */
    val elapsedRealtimeMs: Long? = null,
    val speedMps: Float? = null,
    /** Android location provider (e.g. "gps", "network", "fused") for confidence weighting. */
    val provider: String? = null
)

/** Live GNSS satellite telemetry for diagnosing indoor/outdoor lock quality. */
data class GnssSignalSummary(
    val usedInFix: Int,
    val totalVisible: Int,
    val avgCn0DbHz: Float? = null,
    val dualFrequencyCount: Int = 0
)

/** Live diagnostic state for rules UI and troubleshooting. */
data class LocationDiagnostic(
    val lastSample: GeoSample? = null,
    val ruleDistancesMeters: Map<String, Float> = emptyMap(),
    val precisionTrackingActive: Boolean = false,
    val gpsEnabled: Boolean = true,
    val isRefreshing: Boolean = false,
    val lastUpdatedWallMs: Long = 0L
)

/**
 * High-accuracy, battery-aware location engine built to make small zones (10-50m) reliable:
 * - Multi-sample inverse-variance + time-decay weighted centroid with spatial outlier rejection
 * - 2D Kalman filter smoothing continuous tracking with velocity-gated multipath damping
 * - Motion-aware rolling buffer reset (never smears old positions when walking in/out)
 * - Accuracy-aware last-known selection with monotonic age handling (no negative-age drops)
 * - High-accuracy burst combining FusedLocationProvider (zero batching) + raw GPS_PROVIDER assist
 * - Mock/spoofed location rejection
 * - Adaptive continuous high-accuracy tracking (5s) when near/inside a zone, auto-stopping when far
 * - Accuracy-gated activation, guaranteed far-outside exit, & 2-hit debounce hysteresis
 */
@Singleton
class LocationStateRefresher @Inject constructor(
    @ApplicationContext private val context: Context,
    private val ruleRepository: RuleRepository,
    private val blockingStateStore: BlockingStateStore
) {
    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Timber.e(throwable, "Uncaught coroutine error in LocationStateRefresher")
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    private val mutex = Mutex()
    private val fusedClient by lazy { LocationServices.getFusedLocationProviderClient(context) }

    // Consecutive clearly-outside accurate fix counts per rule (debounce against indoor drift).
    private val outsideStreak = ConcurrentHashMap<String, Int>()
    private val ruleDistances = ConcurrentHashMap<String, Float>()

    // Rolling window + 2D Kalman filter for continuous precision tracking fixes.
    private val rollingLock = Any()
    private val rollingSamples = mutableListOf<GeoSample>()
    private val kalmanFilter = GeoKalmanFilter()

    private val trackingLock = Any()
    @Volatile private var precisionCallback: LocationCallback? = null
    @Volatile private var rawPrecisionListener: android.location.LocationListener? = null
    @Volatile private var precisionKeepAliveUntilElapsedMs: Long = 0L
    @Volatile private var lastRefreshCompletedElapsedMs: Long = 0L

    private val _diagnosticFlow = MutableStateFlow(LocationDiagnostic())
    val diagnosticFlow: StateFlow<LocationDiagnostic> = _diagnosticFlow.asStateFlow()

    fun isPrecisionTrackingActive(): Boolean = precisionCallback != null

    fun requestRefresh(
        freshFix: Boolean = false,
        forcePrecision: Boolean = false,
        minIntervalMs: Long = 0L
    ) {
        val nowElapsed = SystemClock.elapsedRealtime()
        if (minIntervalMs > 0L && nowElapsed - lastRefreshCompletedElapsedMs < minIntervalMs) {
            return
        }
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
                    gpsEnabled = gpsEnabled,
                    isRefreshing = false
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
                    gpsEnabled = gpsEnabled,
                    isRefreshing = false,
                    lastUpdatedWallMs = _diagnosticFlow.value.lastUpdatedWallMs
                )
                return@withLock 0
            }
            pruneRuleStates(rules.mapTo(mutableSetOf()) { it.id })

            _diagnosticFlow.value = _diagnosticFlow.value.copy(
                gpsEnabled = gpsEnabled,
                isRefreshing = true
            )

            try {
                val nowMs = System.currentTimeMillis()
                val nowElapsed = SystemClock.elapsedRealtime()
                val allLastKnown = collectLastKnownSamples()
                val freshLastKnown = selectBestLastKnown(
                    candidates = allLastKnown,
                    nowMs = nowMs,
                    maxAgeMs = MAX_LAST_KNOWN_AGE_MS,
                    nowElapsedMs = nowElapsed
                )
                val staleFallback = allLastKnown.maxByOrNull { it.timestampMs }

                val anyRuleActive = rules.any { it.id in blockingStateStore.locationActiveRuleIdsFlow.value }
                val nearZone = (freshLastKnown ?: staleFallback)?.let { isNearAnyZone(it, rules) } ?: false
                val useHighAccuracy = freshFix || forcePrecision || nearZone || anyRuleActive ||
                    (freshLastKnown != null && freshLastKnown.accuracyMeters > GOOD_FIX_METERS)

                val resolved: GeoSample = when {
                    useHighAccuracy -> {
                        sampleBestFix(
                            context = context,
                            fusedClient = fusedClient,
                            maxSamples = MAX_BURST_SAMPLES,
                            timeoutMs = BURST_TIMEOUT_MS,
                            onProgress = { progressSample ->
                                // Push live refining accuracy to diagnostics while sampling.
                                _diagnosticFlow.value = _diagnosticFlow.value.copy(
                                    lastSample = progressSample,
                                    gpsEnabled = gpsEnabled,
                                    isRefreshing = true,
                                    lastUpdatedWallMs = System.currentTimeMillis()
                                )
                            }
                        )
                            ?: singleCurrentLocation(fusedClient, highAccuracy = true, timeoutMs = CURRENT_LOC_TIMEOUT_MS)
                            ?: freshLastKnown
                            ?: staleFallback
                    }
                    freshLastKnown != null -> freshLastKnown
                    else -> {
                        // Never silently reuse a stale fix from earlier in the day.
                        singleCurrentLocation(fusedClient, highAccuracy = false, timeoutMs = CURRENT_LOC_TIMEOUT_MS)
                            ?: sampleBestFix(context, fusedClient, maxSamples = 4, timeoutMs = 8_000L)
                            ?: staleFallback
                    }
                } ?: run {
                    _diagnosticFlow.value = _diagnosticFlow.value.copy(
                        gpsEnabled = gpsEnabled,
                        isRefreshing = false
                    )
                    return@withLock 0
                }

                // Seed rolling buffer and Kalman filter with fresh burst fix so subsequent tracking starts accurately.
                synchronized(rollingLock) {
                    rollingSamples.clear()
                    rollingSamples.add(resolved)
                    kalmanFilter.seed(resolved)
                }

                val resolvedAgeMs = computeAgeMs(resolved, System.currentTimeMillis(), SystemClock.elapsedRealtime())
                val activated = evaluateSampleInternal(resolved, rules, resolvedAgeMs, gpsEnabled)
                lastRefreshCompletedElapsedMs = SystemClock.elapsedRealtime()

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
            } finally {
                _diagnosticFlow.value = _diagnosticFlow.value.copy(isRefreshing = false)
            }
        }
    }

    private fun processPrecisionLocations(locations: List<Location>) {
        val nowMs = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val validNew = locations
            .filterNot { isMock(it) }
            .filter { it.accuracy > 0f }
            .map(::toGeoSample)
            .filter { computeAgeMs(it, nowMs, nowElapsed) <= MAX_PRECISION_FIX_AGE_MS }
        if (validNew.isEmpty()) return

        val smoothed = synchronized(rollingLock) {
            rollingSamples.removeAll { computeAgeMs(it, nowMs, nowElapsed) > ROLLING_WINDOW_MS }
            for (sample in validNew) {
                val prev = rollingSamples.lastOrNull()
                if (prev != null && isImplausibleJump(prev, sample, nowMs, nowElapsed)) {
                    Timber.d("Rejected implausible GPS jump (acc=%.1fm, provider=%s)", sample.accuracyMeters, sample.provider)
                    continue
                }
                // Clear old rolling fixes if user is genuinely moving so distance never lags.
                if (prev != null && shouldResetRollingWindow(prev, sample)) {
                    rollingSamples.clear()
                }
                rollingSamples.add(sample)
            }
            while (rollingSamples.size > MAX_ROLLING_SAMPLES) {
                rollingSamples.removeAt(0)
            }
            val centroid = computeWeightedCentroid(rollingSamples.toList(), nowMs = nowMs, nowElapsedMs = nowElapsed)
                ?: return@synchronized null
            kalmanFilter.process(centroid)
        } ?: return

        scope.launch {
            mutex.withLock {
                val rules = eligibleLocationRules()
                if (rules.isEmpty()) {
                    stopPrecisionTracking()
                    return@withLock
                }
                pruneRuleStates(rules.mapTo(mutableSetOf()) { it.id })
                val ageMs = computeAgeMs(smoothed, System.currentTimeMillis(), SystemClock.elapsedRealtime())
                val gpsEnabled = PermissionUtils.isLocationServicesEnabled(context)
                evaluateSampleInternal(smoothed, rules, ageMs, gpsEnabled)
                lastRefreshCompletedElapsedMs = SystemClock.elapsedRealtime()
                updateAdaptiveTracking(smoothed, rules, ageMs)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startPrecisionTracking() {
        if (!PermissionUtils.hasFineLocation(context)) return
        synchronized(trackingLock) {
            if (precisionCallback != null) return
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, PRECISION_INTERVAL_MS)
                .setMinUpdateIntervalMillis(PRECISION_MIN_INTERVAL_MS)
                .setMaxUpdateDelayMillis(0L) // Deliver live; never batch updates
                .setGranularity(Granularity.GRANULARITY_FINE)
                // Always deliver fixes immediately instead of stalling indefinitely indoors.
                .setWaitForAccurateLocation(false)
                .build()

            val callback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    processPrecisionLocations(result.locations)
                }
            }

            // Parallel raw GPS_PROVIDER listener prevents OEM blended Wi-Fi/cell fixes
            // from dominating continuous tracking inside/near 10m-25m zones.
            val lm = runCatching {
                context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            }.getOrNull()
            if (lm != null && runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)) {
                val listener = object : android.location.LocationListener {
                    override fun onLocationChanged(location: Location) {
                        processPrecisionLocations(listOf(location))
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
                    override fun onProviderEnabled(provider: String) {}
                    override fun onProviderDisabled(provider: String) {}
                }
                rawPrecisionListener = listener
                runCatching {
                    lm.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER,
                        PRECISION_INTERVAL_MS,
                        0f,
                        listener,
                        Looper.getMainLooper()
                    )
                }.onFailure { rawPrecisionListener = null }
            }

            runCatching {
                fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
                    .addOnSuccessListener {
                        Timber.i("Started continuous precision tracking (${PRECISION_INTERVAL_MS / 1000}s fused + raw GPS)")
                    }
                    .addOnFailureListener { e ->
                        Timber.w(e, "Failed to start precision tracking")
                        synchronized(trackingLock) {
                            if (precisionCallback === callback) precisionCallback = null
                        }
                        if (rawPrecisionListener == null) {
                            _diagnosticFlow.value = _diagnosticFlow.value.copy(precisionTrackingActive = false)
                        }
                    }
                precisionCallback = callback
                _diagnosticFlow.value = _diagnosticFlow.value.copy(precisionTrackingActive = true)
            }.onFailure { e ->
                Timber.w(e, "Precision tracking request exception")
                rawPrecisionListener?.let { listener ->
                    rawPrecisionListener = null
                    runCatching { lm?.removeUpdates(listener) }
                }
            }
        }
    }

    fun stopPrecisionTracking() {
        val (toRemove, rawToRemove) = synchronized(trackingLock) {
            val cb = precisionCallback
            val raw = rawPrecisionListener
            precisionCallback = null
            rawPrecisionListener = null
            cb to raw
        }
        if (toRemove == null && rawToRemove == null) return
        synchronized(rollingLock) {
            rollingSamples.clear()
            kalmanFilter.reset()
        }
        toRemove?.let { runCatching { fusedClient.removeLocationUpdates(it) } }
        rawToRemove?.let { listener ->
            runCatching {
                val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                lm?.removeUpdates(listener)
            }
        }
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
            val guaranteedFarOutside = isGuaranteedFarOutside(ageMs, dist, rule.radiusMeters, resolved.accuracyMeters)
            val clearlyOutside = (canDeactivateWithFix &&
                isClearlyOutside(dist, rule.radiusMeters, resolved.accuracyMeters)) ||
                guaranteedFarOutside

            when {
                inside -> {
                    outsideStreak.remove(rule.id)
                    blockingStateStore.setLocationActive(rule.id, true)
                    activated++
                }
                clearlyOutside -> {
                    val count = (outsideStreak[rule.id] ?: 0) + 1
                    outsideStreak[rule.id] = count
                    // If guaranteed mathematically far outside, unlock immediately on 1st hit.
                    if (guaranteedFarOutside || count >= EXIT_DEBOUNCE_HITS) {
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
            gpsEnabled = gpsEnabled,
            isRefreshing = _diagnosticFlow.value.isRefreshing,
            lastUpdatedWallMs = System.currentTimeMillis()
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

        private const val MAX_BURST_SAMPLES = 6
        private const val BURST_TIMEOUT_MS = 12_000L
        private const val CURRENT_LOC_TIMEOUT_MS = 10_000L
        private const val ULTRA_CRISP_FIX_METERS = 6f
        private const val CRISP_FIX_METERS = 10f
        private const val PRECISE_15M_FIX_METERS = 15f
        private const val GOOD_FIX_METERS = 20f
        private const val USABLE_BURST_MAX_ACCURACY_METERS = 50f

        private const val PRECISION_INTERVAL_MS = 5_000L
        private const val PRECISION_MIN_INTERVAL_MS = 2_500L
        private const val PRECISION_WINDOW_MS = 90_000L
        private const val MAX_PRECISION_FIX_AGE_MS = 20_000L
        private const val ROLLING_WINDOW_MS = 15_000L
        private const val MAX_ROLLING_SAMPLES = 3
        private const val MOTION_SPEED_THRESHOLD_MPS = 0.9f
        private const val TIME_DECAY_TAU_SECONDS = 12.0

        private const val MAX_LAST_KNOWN_AGE_MS = 25_000L
        private const val MAX_BURST_SAMPLE_AGE_MS = 12_000L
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
            timestampMs = loc.time,
            elapsedRealtimeMs = runCatching { loc.elapsedRealtimeNanos / 1_000_000L }.getOrNull()?.takeIf { it > 0L },
            speedMps = if (loc.hasSpeed()) loc.speed else null,
            provider = loc.provider
        )

        /**
         * Monotonic-first sample age calculation. Clamps slight future clock skew (<= 5s) to 0ms
         * so valid fresh fixes are never discarded due to GNSS/wall-clock drift.
         */
        internal fun computeAgeMs(
            sample: GeoSample,
            nowWallMs: Long,
            nowElapsedMs: Long? = null
        ): Long {
            val raw = if (sample.elapsedRealtimeMs != null && nowElapsedMs != null && nowElapsedMs > 0L) {
                nowElapsedMs - sample.elapsedRealtimeMs
            } else {
                nowWallMs - sample.timestampMs
            }
            return if (raw in -5_000L..-1L) 0L else raw
        }

        /**
         * Rejects single-frame multipath/cell teleport jumps (> 40 m/s implied speed with worse
         * accuracy than the previous fix) so one noisy reflection cannot wipe good GPS samples.
         */
        internal fun isImplausibleJump(
            previous: GeoSample,
            current: GeoSample,
            nowWallMs: Long = maxOf(previous.timestampMs, current.timestampMs),
            nowElapsedMs: Long? = null,
            maxSpeedMps: Float = 40f
        ): Boolean {
            val prevElapsed = previous.elapsedRealtimeMs
            val currElapsed = current.elapsedRealtimeMs
            val dtMs = if (prevElapsed != null && currElapsed != null && prevElapsed > 0L && currElapsed > 0L) {
                (currElapsed - prevElapsed).coerceAtLeast(0L)
            } else {
                (current.timestampMs - previous.timestampMs).coerceAtLeast(0L)
            }
            if (dtMs > 15_000L) return false
            val dtSec = (dtMs / 1000f).coerceAtLeast(1f)
            val dist = haversineMeters(previous.latitude, previous.longitude, current.latitude, current.longitude)
            val impliedSpeed = dist / dtSec
            val isMuchWorseAcc = current.accuracyMeters > previous.accuracyMeters * 1.4f || current.accuracyMeters > 25f
            return dist > 35f && impliedSpeed > maxSpeedMps && isMuchWorseAcc
        }

        /** True for L5 / E5a / E5b / B2a dual-frequency bands that drastically reduce building multipath. */
        internal fun isDualFrequencyL5(carrierFrequencyHz: Float): Boolean =
            carrierFrequencyHz in 1_160_000_000f..1_240_000_000f

        /**
         * Observes live GNSS satellite lock quality (used-in-fix, visible, average CN0 dB-Hz,
         * and dual-frequency L5 count) for the map picker HUD.
         * Returns a cleanup lambda that unregisters the callback cleanly.
         */
        @SuppressLint("MissingPermission")
        fun observeGnssStatus(
            context: Context,
            onStatus: (GnssSignalSummary) -> Unit
        ): () -> Unit {
            if (!PermissionUtils.hasFineLocation(context)) return {}
            val lm = runCatching {
                context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            }.getOrNull() ?: return {}
            val callback = object : GnssStatus.Callback() {
                override fun onSatelliteStatusChanged(status: GnssStatus) {
                    var used = 0
                    var dualFreq = 0
                    var cn0Sum = 0.0
                    var cn0Count = 0
                    val total = status.satelliteCount
                    for (idx in 0 until total) {
                        val isUsed = status.usedInFix(idx)
                        if (isUsed) {
                            used++
                            val cn0 = status.getCn0DbHz(idx)
                            if (cn0 > 0f) {
                                cn0Sum += cn0
                                cn0Count++
                            }
                        }
                        if (status.hasCarrierFrequencyHz(idx) && isDualFrequencyL5(status.getCarrierFrequencyHz(idx))) {
                            dualFreq++
                        }
                    }
                    val avgCn0 = if (cn0Count > 0) (cn0Sum / cn0Count).toFloat() else null
                    onStatus(
                        GnssSignalSummary(
                            usedInFix = used,
                            totalVisible = total,
                            avgCn0DbHz = avgCn0,
                            dualFrequencyCount = dualFreq
                        )
                    )
                }
            }
            val registered = runCatching {
                lm.registerGnssStatusCallback(callback, Handler(Looper.getMainLooper()))
            }.getOrDefault(false)
            return if (registered) {
                { runCatching { lm.unregisterGnssStatusCallback(callback) } }
            } else {
                {}
            }
        }

        /**
         * Detects real movement so the rolling average never drags distance backward toward an
         * old position when the user walks out of (or into) a 10m/25m zone.
         */
        internal fun shouldResetRollingWindow(previous: GeoSample, current: GeoSample): Boolean {
            val speed = current.speedMps ?: 0f
            if (speed >= MOTION_SPEED_THRESHOLD_MPS && current.accuracyMeters <= 25f) return true
            val dist = haversineMeters(previous.latitude, previous.longitude, current.latitude, current.longitude)
            val threshold = maxOf(12f, minOf(previous.accuracyMeters, current.accuracyMeters) * 1.25f)
            return dist >= threshold && current.accuracyMeters <= 25f
        }

        /**
         * Shared high-accuracy multi-sample fetcher used by both background evaluation
         * and [com.focuslock.presentation.ui.rules.MapPickerScreen] so pins saved for 10m/25m
         * zones are centered on a live accurate GPS centroid rather than a coarse cached fix.
         */
        @SuppressLint("MissingPermission")
        suspend fun fetchAccurateFix(
            context: Context,
            maxSamples: Int = 6,
            timeoutMs: Long = 12_000L,
            targetAccuracyMeters: Float? = null,
            onProgress: ((GeoSample) -> Unit)? = null
        ): GeoSample? {
            if (!PermissionUtils.hasFineLocation(context) && !PermissionUtils.hasCoarseLocation(context)) {
                return null
            }
            val client = LocationServices.getFusedLocationProviderClient(context)
            return sampleBestFix(
                context = context,
                fusedClient = client,
                maxSamples = maxSamples,
                timeoutMs = timeoutMs,
                targetAccuracyMeters = targetAccuracyMeters,
                onProgress = onProgress
            ) ?: singleCurrentLocation(
                fusedClient = client,
                highAccuracy = PermissionUtils.hasFineLocation(context),
                timeoutMs = CURRENT_LOC_TIMEOUT_MS
            )
        }

        @SuppressLint("MissingPermission")
        private suspend fun sampleBestFix(
            context: Context,
            fusedClient: FusedLocationProviderClient,
            maxSamples: Int,
            timeoutMs: Long,
            targetAccuracyMeters: Float? = null,
            onProgress: ((GeoSample) -> Unit)? = null
        ): GeoSample? {
            val usableSamples = mutableListOf<GeoSample>()
            val fallbackSamples = mutableListOf<GeoSample>()
            val lock = Any()
            var finished = false
            var lastReportedAcc = Float.MAX_VALUE
            val locationManager = runCatching {
                context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            }.getOrNull()

            val completed = withTimeoutOrNull(timeoutMs) {
                suspendCancellableCoroutine<GeoSample?> { cont ->
                    val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1_000L)
                        .setMinUpdateIntervalMillis(500L)
                        .setMaxUpdateDelayMillis(0L)
                        .setGranularity(Granularity.GRANULARITY_FINE)
                        // Crucial for indoor 10-25m zones: receive fixes immediately instead of stalling to timeout.
                        .setWaitForAccurateLocation(false)
                        .setMaxUpdates(maxSamples + 4)
                        .build()

                    var rawGpsListener: android.location.LocationListener? = null

                    fun processLocation(loc: Location, fusedCallback: LocationCallback) {
                        if (isMock(loc)) {
                            Timber.w("Rejected mock location fix")
                            return
                        }
                        if (loc.accuracy <= 0f) return
                        val nowWall = System.currentTimeMillis()
                        val nowElapsed = SystemClock.elapsedRealtime()
                        val sample = toGeoSample(loc)
                        val ageMs = computeAgeMs(sample, nowWall, nowElapsed)
                        if (ageMs > MAX_BURST_SAMPLE_AGE_MS) return

                        var progressUpdate: GeoSample? = null
                        val doneSample = synchronized(lock) {
                            if (finished) return@synchronized null
                            fallbackSamples.add(sample)
                            if (sample.accuracyMeters <= USABLE_BURST_MAX_ACCURACY_METERS) {
                                usableSamples.add(sample)
                            }
                            val currentBest = computeWeightedCentroid(
                                if (usableSamples.isNotEmpty()) usableSamples.toList() else fallbackSamples.toList(),
                                nowMs = nowWall,
                                nowElapsedMs = nowElapsed
                            )
                            val improvementStep = if (targetAccuracyMeters != null) 0.25f else 0.5f
                            if (currentBest != null && currentBest.accuracyMeters < lastReportedAcc - improvementStep) {
                                lastReportedAcc = currentBest.accuracyMeters
                                progressUpdate = currentBest
                            }
                            val ultraCrispCount = usableSamples.count { it.accuracyMeters <= ULTRA_CRISP_FIX_METERS }
                            val crispCount = usableSamples.count { it.accuracyMeters <= CRISP_FIX_METERS }
                            val precise15Count = usableSamples.count { it.accuracyMeters <= PRECISE_15M_FIX_METERS }
                            val goodCount = usableSamples.count { it.accuracyMeters <= GOOD_FIX_METERS }
                            val meetsTarget = targetAccuracyMeters == null ||
                                (currentBest != null && currentBest.accuracyMeters <= targetAccuracyMeters)
                            val completedFix = when {
                                ultraCrispCount >= 2 && meetsTarget -> currentBest
                                crispCount >= 3 && meetsTarget -> currentBest
                                targetAccuracyMeters != null && targetAccuracyMeters <= PRECISE_15M_FIX_METERS &&
                                    precise15Count >= 4 && meetsTarget -> currentBest
                                goodCount >= maxSamples && meetsTarget -> currentBest
                                usableSamples.size >= maxSamples + 2 -> currentBest
                                else -> null
                            }
                            if (completedFix != null) finished = true
                            completedFix
                        }

                        progressUpdate?.let { p -> runCatching { onProgress?.invoke(p) } }

                        if (doneSample != null) {
                            runCatching { fusedClient.removeLocationUpdates(fusedCallback) }
                            rawGpsListener?.let { l -> runCatching { locationManager?.removeUpdates(l) } }
                            if (cont.isActive) cont.resume(doneSample)
                        }
                    }

                    val callback = object : LocationCallback() {
                        override fun onLocationResult(result: LocationResult) {
                            for (loc in result.locations) {
                                processLocation(loc, this)
                            }
                        }
                    }

                    // Parallel raw GPS_PROVIDER listener helps on OEM ROMs where Play Services
                    // blends coarse Wi-Fi/cell fixes under battery saver mode.
                    if (PermissionUtils.hasFineLocation(context) && locationManager != null) {
                        val gpsEnabled = runCatching {
                            locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
                        }.getOrDefault(false)
                        if (gpsEnabled) {
                            val listener = object : android.location.LocationListener {
                                override fun onLocationChanged(location: Location) {
                                    processLocation(location, callback)
                                }
                                @Deprecated("Deprecated in Java")
                                override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
                                override fun onProviderEnabled(provider: String) {}
                                override fun onProviderDisabled(provider: String) {}
                            }
                            rawGpsListener = listener
                            runCatching {
                                locationManager.sendExtraCommand(LocationManager.GPS_PROVIDER, "force_xtra_injection", null)
                                locationManager.sendExtraCommand(LocationManager.GPS_PROVIDER, "force_time_injection", null)
                            }
                            runCatching {
                                locationManager.requestLocationUpdates(
                                    LocationManager.GPS_PROVIDER,
                                    1_000L,
                                    0f,
                                    listener,
                                    Looper.getMainLooper()
                                )
                            }.onFailure { rawGpsListener = null }
                        }
                    }

                    runCatching {
                        fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
                            .addOnFailureListener {
                                runCatching { fusedClient.removeLocationUpdates(callback) }
                                rawGpsListener?.let { l -> runCatching { locationManager?.removeUpdates(l) } }
                                val best = synchronized(lock) {
                                    computeWeightedCentroid(
                                        if (usableSamples.isNotEmpty()) usableSamples.toList() else fallbackSamples.toList(),
                                        nowMs = System.currentTimeMillis(),
                                        nowElapsedMs = SystemClock.elapsedRealtime()
                                    )
                                }
                                if (cont.isActive) cont.resume(best)
                            }
                    }.onFailure {
                        rawGpsListener?.let { l -> runCatching { locationManager?.removeUpdates(l) } }
                        if (cont.isActive) cont.resume(null)
                    }

                    cont.invokeOnCancellation {
                        runCatching { fusedClient.removeLocationUpdates(callback) }
                        rawGpsListener?.let { l -> runCatching { locationManager?.removeUpdates(l) } }
                    }
                }
            }
            return completed ?: synchronized(lock) {
                computeWeightedCentroid(
                    if (usableSamples.isNotEmpty()) usableSamples.toList() else fallbackSamples.toList(),
                    nowMs = System.currentTimeMillis(),
                    nowElapsedMs = SystemClock.elapsedRealtime()
                )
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
                .setMaxUpdateAgeMillis(if (highAccuracy) 0L else 20_000L)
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
            maxAgeMs: Long = MAX_LAST_KNOWN_AGE_MS,
            nowElapsedMs: Long? = null
        ): GeoSample? {
            val fresh = candidates.filter { sample ->
                val age = computeAgeMs(sample, nowMs, nowElapsedMs)
                sample.accuracyMeters > 0f && age in 0L..maxAgeMs
            }
            if (fresh.isEmpty()) return null
            return fresh.minByOrNull { sample ->
                val ageSeconds = computeAgeMs(sample, nowMs, nowElapsedMs).coerceAtLeast(0L) / 1000f
                sample.accuracyMeters + ageSeconds * 0.35f
            }
        }

        /**
         * Inverse-variance + mild time-decay weighted centroid (`w = exp(-age/tau) / acc^2`).
         * Drops noisy outliers (> 45m) and spatial multipath spikes far from the median sample
         * when cleaner fixes exist, and reports a realistic weighted uncertainty rather than
         * blindly claiming the best historical accuracy.
         */
        internal fun computeWeightedCentroid(
            samples: List<GeoSample>,
            nowMs: Long? = null,
            nowElapsedMs: Long? = null
        ): GeoSample? {
            if (samples.isEmpty()) return null
            if (samples.size == 1) return samples.first()

            val crisp = samples.filter { it.accuracyMeters <= 45f }
            val qualityFiltered = when {
                crisp.isNotEmpty() -> crisp
                else -> samples.filter { it.accuracyMeters <= USABLE_BURST_MAX_ACCURACY_METERS }.ifEmpty { samples }
            }

            // When at least 2 crisp satellite GPS fixes exist, drop non-GPS (Wi-Fi/cell/fused)
            // fixes so indoor network triangulation never pulls a true satellite pin sideways.
            val crispGps = qualityFiltered.filter {
                it.provider.equals(LocationManager.GPS_PROVIDER, ignoreCase = true) && it.accuracyMeters <= 20f
            }
            val providerFiltered = if (crispGps.size >= 2) crispGps else qualityFiltered

            // Tighter spatial outlier rejection when >= 3 samples exist.
            val usable = if (providerFiltered.size >= 3) {
                val sortedLats = providerFiltered.map { it.latitude }.sorted()
                val sortedLngs = providerFiltered.map { it.longitude }.sorted()
                val sortedAcc = providerFiltered.map { it.accuracyMeters }.sorted()
                val medLat = sortedLats[sortedLats.size / 2]
                val medLng = sortedLngs[sortedLngs.size / 2]
                val medAcc = sortedAcc[sortedAcc.size / 2]
                val maxSpread = maxOf(25f, medAcc * 2.0f)
                providerFiltered.filter {
                    haversineMeters(it.latitude, it.longitude, medLat, medLng) <= maxSpread
                }.ifEmpty { providerFiltered }
            } else {
                providerFiltered
            }

            val refWallMs = nowMs ?: usable.maxOf { it.timestampMs }
            var weightSum = 0.0
            var latSum = 0.0
            var lngSum = 0.0
            var weightedAccSum = 0.0
            var latestTime = 0L
            var latestElapsed: Long? = null
            var bestProviderWeight = -1.0
            var bestProvider: String? = null

            for (s in usable) {
                val acc = s.accuracyMeters.coerceAtLeast(1f).toDouble()
                val ageSec = (computeAgeMs(s, refWallMs, nowElapsedMs).coerceAtLeast(0L)) / 1000.0
                val decay = kotlin.math.exp(-ageSec / TIME_DECAY_TAU_SECONDS)
                val providerFactor = when {
                    s.provider.equals(LocationManager.GPS_PROVIDER, ignoreCase = true) -> 1.4
                    s.provider.equals(LocationManager.NETWORK_PROVIDER, ignoreCase = true) -> 0.65
                    else -> 1.0
                }
                val w = (decay * providerFactor) / (acc * acc)
                weightSum += w
                latSum += s.latitude * w
                lngSum += s.longitude * w
                weightedAccSum += acc * w
                if (s.timestampMs > latestTime) latestTime = s.timestampMs
                if (s.elapsedRealtimeMs != null && (latestElapsed == null || s.elapsedRealtimeMs > latestElapsed!!)) {
                    latestElapsed = s.elapsedRealtimeMs
                }
                if (w > bestProviderWeight && !s.provider.isNullOrBlank()) {
                    bestProviderWeight = w
                    bestProvider = s.provider
                }
            }

            val effectiveAcc = (weightedAccSum / weightSum).toFloat()
            return GeoSample(
                latitude = latSum / weightSum,
                longitude = lngSum / weightSum,
                accuracyMeters = effectiveAcc,
                timestampMs = latestTime,
                elapsedRealtimeMs = latestElapsed,
                provider = bestProvider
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

        /**
         * Even if accuracy is weaker than 35m (e.g. ±45m on a moving bus), a user whose distance
         * minus full uncertainty exceeds the radius + buffer is mathematically guaranteed outside.
         */
        internal fun isGuaranteedFarOutside(
            ageMs: Long,
            distanceMeters: Float,
            radiusMeters: Int,
            accuracyMeters: Float
        ): Boolean =
            ageMs in 0L..MAX_DEACTIVATION_AGE_MS &&
                accuracyMeters > 0.1f &&
                (distanceMeters - accuracyMeters) > (radiusMeters + 15f)

        internal fun meetsRadiusTarget(accuracyMeters: Float, radiusMeters: Int): Boolean =
            accuracyMeters > 0f && accuracyMeters <= radiusMeters.coerceAtLeast(15).toFloat()

        internal fun formatAccuracyMeters(accuracyMeters: Float): String =
            if (accuracyMeters < 10f) "±${String.format(java.util.Locale.US, "%.1f", accuracyMeters)}m"
            else "±${accuracyMeters.toInt()}m"

        internal fun shortProviderLabel(provider: String?): String = when {
            provider.equals(LocationManager.GPS_PROVIDER, ignoreCase = true) -> "GPS"
            provider.equals(LocationManager.NETWORK_PROVIDER, ignoreCase = true) -> "Net"
            else -> ""
        }

        internal fun accuracyQualityLabel(accuracyMeters: Float): String = when {
            accuracyMeters <= 10f -> "±${accuracyMeters.toInt()}m · High"
            accuracyMeters <= 15f -> "±${accuracyMeters.toInt()}m · Precise"
            accuracyMeters <= 25f -> "±${accuracyMeters.toInt()}m · Good"
            else -> "±${accuracyMeters.toInt()}m · Weak"
        }

        internal fun isInside(distanceMeters: Float, radiusMeters: Int, accuracyMeters: Float): Boolean =
            distanceMeters <= radiusMeters + accuracyMeters.coerceIn(0f, 10f)

        internal fun isClearlyOutside(distanceMeters: Float, radiusMeters: Int, accuracyMeters: Float): Boolean =
            distanceMeters > radiusMeters + accuracyMeters.coerceIn(0f, 10f) + 8f
    }
}
