package com.focuslock.presentation.ui.rules

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.focuslock.presentation.ui.components.CircleIconButton
import com.focuslock.presentation.ui.components.CompactButton
import com.focuslock.presentation.ui.components.Eyebrow
import com.focuslock.presentation.ui.components.FocusButton
import com.focuslock.presentation.ui.components.FocusChip
import com.focuslock.presentation.ui.components.Hairline
import com.focuslock.presentation.ui.components.Notice
import com.focuslock.presentation.ui.components.NoticeTone
import com.focuslock.presentation.ui.theme.P
import com.focuslock.presentation.ui.theme.tabular
import com.focuslock.service.location.LocationStateRefresher
import com.focuslock.util.PermissionUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import java.io.File
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

@SuppressLint("MissingPermission")
@Composable
fun MapPickerScreen(
    initialLat: Double,
    initialLng: Double,
    initialRadius: Int,
    onDone: (lat: Double, lng: Double, radius: Int) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()

    val hasInitialCoords = initialLat != 0.0 || initialLng != 0.0
    var lat by remember { mutableDoubleStateOf(if (!hasInitialCoords) 20.5937 else initialLat) }
    var lng by remember { mutableDoubleStateOf(if (!hasInitialCoords) 78.9629 else initialLng) }
    var radius by remember { mutableIntStateOf(initialRadius.coerceIn(10, 500)) }
    var locating by remember { mutableStateOf(false) }
    var fixAccuracy by remember { mutableStateOf<Float?>(null) }
    var fixProvider by remember { mutableStateOf<String?>(null) }
    var gnssSummary by remember { mutableStateOf<com.focuslock.service.location.GnssSignalSummary?>(null) }
    var stopGnssObserver by remember { mutableStateOf<(() -> Unit)?>(null) }
    var gpsStatusHint by remember { mutableStateOf<String?>(null) }
    var locateJob by remember { mutableStateOf<Job?>(null) }
    val localView = androidx.compose.ui.platform.LocalView.current

    DisposableEffect(locating) {
        val prev = localView.keepScreenOn
        if (locating) localView.keepScreenOn = true
        onDispose { localView.keepScreenOn = prev }
    }

    val locationSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { }

    fun promptHighAccuracyIfNeeded() {
        runCatching {
            val req = com.google.android.gms.location.LocationRequest.Builder(
                com.google.android.gms.location.Priority.PRIORITY_HIGH_ACCURACY,
                1_000L
            ).build()
            val settingsReq = com.google.android.gms.location.LocationSettingsRequest.Builder()
                .addLocationRequest(req)
                .setAlwaysShow(true)
                .build()
            com.google.android.gms.location.LocationServices.getSettingsClient(context)
                .checkLocationSettings(settingsReq)
                .addOnFailureListener { exc ->
                    if (exc is com.google.android.gms.common.api.ResolvableApiException) {
                        runCatching {
                            val sender = androidx.activity.result.IntentSenderRequest.Builder(exc.resolution).build()
                            locationSettingsLauncher.launch(sender)
                        }
                    }
                }
        }
    }

    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }
    var pendingLocateAfterGrant by remember { mutableStateOf(false) }

    val controller = remember {
        OsmMapController(context, lat, lng, radius, hasInitialCoords) { newLat, newLng ->
            // Manual tap overrides ongoing GPS refinement so the pin never jumps back.
            locateJob?.cancel()
            stopGnssObserver?.invoke()
            stopGnssObserver = null
            locating = false
            lat = newLat
            lng = newLng
            fixAccuracy = null
            fixProvider = null
            gpsStatusHint = null
        }
    }

    fun moveToCurrentLocation() {
        promptHighAccuracyIfNeeded()
        if (!PermissionUtils.isLocationServicesEnabled(context)) {
            gpsStatusHint = "Device Location (GPS) is turned off. Turn it on to pin your exact spot."
            return
        }
        locating = true
        gpsStatusHint = null
        locateJob?.cancel()
        stopGnssObserver?.invoke()
        stopGnssObserver = LocationStateRefresher.observeGnssStatus(context) { summary ->
            gnssSummary = summary
        }
        val targetAcc = radius.toFloat().coerceAtLeast(10f)
        var zoomedOnce = false
        locateJob = scope.launch {
            val sample = LocationStateRefresher.fetchAccurateFix(
                context = context,
                maxSamples = 12,
                timeoutMs = 24_000L,
                targetAccuracyMeters = targetAcc,
                onProgress = { progress ->
                    lat = progress.latitude
                    lng = progress.longitude
                    val acc = progress.accuracyMeters.takeIf { it > 0f }
                    fixAccuracy = acc
                    fixProvider = progress.provider
                    if (!zoomedOnce || (acc != null && acc <= targetAcc)) {
                        controller.moveTo(progress.latitude, progress.longitude, recommendedZoomForRadius(radius))
                        zoomedOnce = true
                    }
                    controller.update(progress.latitude, progress.longitude, radius, acc)
                }
            )
            locating = false
            stopGnssObserver?.invoke()
            stopGnssObserver = null
            if (sample != null) {
                lat = sample.latitude
                lng = sample.longitude
                val acc = sample.accuracyMeters.takeIf { it > 0f }
                fixAccuracy = acc
                fixProvider = sample.provider
                val targetZoom = recommendedZoomForRadius(radius)
                controller.moveTo(sample.latitude, sample.longitude, targetZoom)
                controller.update(sample.latitude, sample.longitude, radius, acc)
                val weakSky = (gnssSummary?.avgCn0DbHz ?: 99f) < 22f
                gpsStatusHint = when {
                    PermissionUtils.hasOnlyCoarseLocation(context) ->
                        "Approximate location only — enable Precise location for ${radius}m accuracy."
                    sample.accuracyMeters > radius && weakSky ->
                        "Weak indoor satellite signal (${LocationStateRefresher.formatAccuracyMeters(sample.accuracyMeters)}). Step near a window or add Wi-Fi backup."
                    sample.accuracyMeters > radius ->
                        "GPS accuracy (${LocationStateRefresher.formatAccuracyMeters(sample.accuracyMeters)}) is wider than ${radius}m. Move near a window or tap the map to fine-tune."
                    else -> null
                }
            } else {
                gpsStatusHint = "Could not get a GPS fix yet. Try moving near a window or tap the map."
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasLocationPermission = granted
        if (granted && pendingLocateAfterGrant) {
            pendingLocateAfterGrant = false
            moveToCurrentLocation()
        }
    }

    DisposableEffect(controller) {
        controller.onResume()
        onDispose {
            locateJob?.cancel()
            stopGnssObserver?.invoke()
            stopGnssObserver = null
            controller.onPause()
            controller.onDetach()
        }
    }

    LaunchedEffect(Unit) {
        if (!hasLocationPermission) {
            pendingLocateAfterGrant = !hasInitialCoords
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        } else if (!hasInitialCoords) {
            moveToCurrentLocation()
        } else if (PermissionUtils.hasOnlyCoarseLocation(context)) {
            gpsStatusHint = "Approximate location only — enable Precise location for ${radius}m accuracy."
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(P.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircleIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                onClick = onBack
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Eyebrow("Location")
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Place the pin",
                    style = MaterialTheme.typography.headlineSmall,
                    color = P.ink
                )
            }
            CompactButton(
                text = if (locating) "Refining…" else "My location",
                onClick = {
                    if (!hasLocationPermission) {
                        pendingLocateAfterGrant = true
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    } else {
                        moveToCurrentLocation()
                    }
                },
                icon = Icons.Rounded.MyLocation,
                dark = true
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 12.dp)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(26.dp),
                color = P.surface,
                border = BorderStroke(1.dp, P.line),
                tonalElevation = 0.dp
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AndroidView(
                        factory = { controller.mapView },
                        update = { controller.update(lat, lng, radius, fixAccuracy) },
                        modifier = Modifier.fillMaxSize()
                    )
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(14.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = P.hero.copy(alpha = 0.9f),
                        border = BorderStroke(1.dp, P.heroLine)
                    ) {
                        val targetMeters = radius.coerceAtLeast(10)
                        val liveAcc = fixAccuracy
                        val satLabel = gnssSummary?.let { g ->
                            buildString {
                                append(" · ${g.usedInFix}/${g.totalVisible} sats")
                                if (g.dualFrequencyCount > 0) append(" · L5×${g.dualFrequencyCount}")
                                g.avgCn0DbHz?.let { cn0 -> append(" · ${cn0.toInt()}dB") }
                            }
                        } ?: ""
                        val provLabel = LocationStateRefresher.shortProviderLabel(fixProvider)
                            .takeIf { it.isNotEmpty() }?.let { " $it" } ?: ""
                        val accLabel = liveAcc?.let { LocationStateRefresher.formatAccuracyMeters(it) }
                        val pillText = when {
                            locating && accLabel != null -> "Refining$provLabel… $accLabel$satLabel (≤${targetMeters}m)"
                            locating -> "Locking satellites$satLabel (target ≤${targetMeters}m)…"
                            accLabel != null && liveAcc <= radius.toFloat() -> "$accLabel$provLabel · Inside ${radius}m zone"
                            accLabel != null -> "$accLabel$provLabel · Tap map to fine-tune"
                            else -> "Tap the map to move the pin"
                        }
                        Text(
                            text = pillText,
                            color = if (liveAcc != null && liveAcc <= radius.toFloat()) P.heroAccent else P.onHero,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = P.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            tonalElevation = 0.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Hairline()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    gpsStatusHint?.let { hint ->
                        Notice(text = hint, tone = NoticeTone.Warm)
                        Spacer(Modifier.height(10.dp))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Radius",
                                style = MaterialTheme.typography.titleSmall,
                                color = P.ink
                            )
                            val accNow = fixAccuracy
                            Text(
                                text = buildString {
                                    append(String.format(java.util.Locale.US, "%.5f, %.5f", lat, lng))
                                    accNow?.let { acc ->
                                        append(" · ")
                                        append(LocationStateRefresher.accuracyQualityLabel(acc))
                                    }
                                },
                                color = if (accNow != null && LocationStateRefresher.meetsRadiusTarget(accNow, radius)) P.accentDeep else P.muted,
                                style = MaterialTheme.typography.bodySmall.tabular()
                            )
                        }
                        Text(
                            text = "$radius m",
                            style = MaterialTheme.typography.headlineSmall.tabular(),
                            color = P.ink,
                            fontWeight = FontWeight.Normal
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(10, 15, 25, 50, 100, 200, 500).forEach { option ->
                            FocusChip(
                                text = "${option}m",
                                selected = radius == option,
                                onClick = {
                                    radius = option
                                    controller.update(lat, lng, option, fixAccuracy)
                                    controller.setZoomForRadius(option)
                                    gpsStatusHint = fixAccuracy?.takeIf { it > option }?.let { acc ->
                                        "GPS accuracy (±${acc.toInt()}m) is wider than ${option}m. Move near a window or tap the map to fine-tune."
                                    }
                                }
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    FocusButton(
                        text = "Use this location",
                        onClick = { onDone(lat, lng, radius) }
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "© OpenStreetMap contributors",
                        color = P.mutedLight,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .clickable { uriHandler.openUri("https://www.openstreetmap.org/copyright") }
                            .padding(vertical = 4.dp)
                    )
                }
            }
        }
    }
}

internal fun recommendedZoomForRadius(radiusMeters: Int): Double = when {
    radiusMeters <= 15 -> 19.5
    radiusMeters <= 30 -> 19.0
    radiusMeters <= 60 -> 18.0
    radiusMeters <= 120 -> 17.0
    radiusMeters <= 250 -> 16.0
    else -> 15.0
}

private class OsmMapController(
    context: Context,
    initialLat: Double,
    initialLng: Double,
    initialRadius: Int,
    hasInitialCoords: Boolean,
    private val onTap: (Double, Double) -> Unit
) {
    val mapView: MapView
    private val marker: Marker
    private val radiusPolygon: Polygon
    private val accuracyPolygon: Polygon
    private var center = GeoPoint(initialLat, initialLng)
    private var radiusMeters = initialRadius.toDouble()
    private var lastLat = initialLat
    private var lastLng = initialLng
    private var lastRadius = initialRadius
    private var lastAcc: Float? = null

    init {
        configureOsmdroid(context)
        val startZoom = if (hasInitialCoords) recommendedZoomForRadius(initialRadius) else 5.0
        mapView = MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            maxZoomLevel = 20.0
            zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(startZoom)
            controller.setCenter(center)
        }

        accuracyPolygon = Polygon(mapView).apply {
            fillPaint.color = 0x1A2563EB
            outlinePaint.color = 0x662563EB
            outlinePaint.strokeWidth = 2f
            isEnabled = false
        }
        mapView.overlays.add(accuracyPolygon)

        radiusPolygon = Polygon(mapView).apply {
            fillPaint.color = 0x290E5A46
            outlinePaint.color = 0xFF0E5A46.toInt()
            outlinePaint.strokeWidth = 4f
            setPoints(circlePoints(center, radiusMeters))
        }
        mapView.overlays.add(radiusPolygon)

        marker = Marker(mapView).apply {
            position = center
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            title = "Block location"
            snippet = "Radius ${radiusMeters.toInt()}m"
            setOnMarkerClickListener { m, _ ->
                m.showInfoWindow()
                true
            }
        }
        mapView.overlays.add(marker)

        mapView.overlays.add(
            MapEventsOverlay(object : MapEventsReceiver {
                override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                    onTap(p.latitude, p.longitude)
                    return true
                }

                override fun longPressHelper(p: GeoPoint): Boolean = false
            })
        )
    }

    fun update(lat: Double, lng: Double, radius: Int, accuracyMeters: Float?) {
        if (lat == lastLat && lng == lastLng && radius == lastRadius && accuracyMeters == lastAcc) {
            return
        }
        lastLat = lat
        lastLng = lng
        lastRadius = radius
        lastAcc = accuracyMeters

        center = GeoPoint(lat, lng)
        radiusMeters = radius.toDouble()
        marker.position = center
        marker.snippet = "Radius ${radius}m"
        radiusPolygon.setPoints(circlePoints(center, radiusMeters))
        if (accuracyMeters != null && accuracyMeters > 0f) {
            accuracyPolygon.isEnabled = true
            val withinTarget = LocationStateRefresher.meetsRadiusTarget(accuracyMeters, radius)
            accuracyPolygon.fillPaint.color = if (withinTarget) 0x1A0E5A46 else 0x1AB45309
            accuracyPolygon.outlinePaint.color = if (withinTarget) 0x800E5A46.toInt() else 0x99B45309.toInt()
            accuracyPolygon.setPoints(circlePoints(center, accuracyMeters.toDouble()))
        } else {
            accuracyPolygon.isEnabled = false
            accuracyPolygon.setPoints(emptyList())
        }
        mapView.invalidate()
    }

    fun moveTo(lat: Double, lng: Double, zoom: Double) {
        val target = GeoPoint(lat, lng)
        mapView.controller.setZoom(zoom)
        mapView.controller.setCenter(target)
        mapView.invalidate()
    }

    fun setZoomForRadius(radius: Int) {
        mapView.controller.setZoom(recommendedZoomForRadius(radius))
        mapView.controller.setCenter(center)
        mapView.invalidate()
    }

    fun onResume() = mapView.onResume()

    fun onPause() = mapView.onPause()

    fun onDetach() = mapView.onDetach()
}

private fun configureOsmdroid(context: Context) {
    val config = Configuration.getInstance()
    config.load(context, context.getSharedPreferences("osmdroid", Context.MODE_PRIVATE))
    config.userAgentValue = "${context.packageName}/1.0 (Focus Lock)"
    val base = File(context.cacheDir, "osmdroid").apply { mkdirs() }
    config.osmdroidBasePath = base
    config.osmdroidTileCache = File(base, "tiles").apply { mkdirs() }
}

private fun circlePoints(center: GeoPoint, radiusMeters: Double, segments: Int = 64): List<GeoPoint> {
    val earthRadius = 6_371_000.0
    val angularDistance = radiusMeters / earthRadius
    val latRad = Math.toRadians(center.latitude)
    val lonRad = Math.toRadians(center.longitude)

    return (0..segments).map { i ->
        val bearing = Math.toRadians(i * 360.0 / segments)
        val lat2 = asin(
            sin(latRad) * cos(angularDistance) +
                cos(latRad) * sin(angularDistance) * cos(bearing)
        )
        val lon2 = lonRad + atan2(
            sin(bearing) * sin(angularDistance) * cos(latRad),
            cos(angularDistance) - sin(latRad) * sin(lat2)
        )
        GeoPoint(Math.toDegrees(lat2), Math.toDegrees(lon2))
    }
}
