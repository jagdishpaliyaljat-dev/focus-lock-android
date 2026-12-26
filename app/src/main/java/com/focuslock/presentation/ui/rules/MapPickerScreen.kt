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
import com.focuslock.presentation.ui.theme.P
import com.focuslock.presentation.ui.theme.tabular
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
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

    var lat by remember { mutableDoubleStateOf(if (initialLat == 0.0) 20.5937 else initialLat) }
    var lng by remember { mutableDoubleStateOf(if (initialLng == 0.0) 78.9629 else initialLng) }
    var radius by remember { mutableIntStateOf(initialRadius.coerceIn(10, 500)) }
    var locating by remember { mutableStateOf(false) }
    var fixAccuracy by remember { mutableStateOf<Float?>(null) }

    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasLocationPermission = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    }

    val controller = remember {
        OsmMapController(context, lat, lng, radius) { newLat, newLng ->
            lat = newLat
            lng = newLng
            fixAccuracy = null
        }
    }

    DisposableEffect(controller) {
        controller.onResume()
        onDispose {
            controller.onPause()
            controller.onDetach()
        }
    }

    fun moveToCurrentLocation() {
        if (!hasLocationPermission) {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
            return
        }
        locating = true
        val fused = LocationServices.getFusedLocationProviderClient(context)
        val token = com.google.android.gms.tasks.CancellationTokenSource().token
        fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, token)
            .addOnSuccessListener { loc ->
                locating = false
                if (loc != null && !com.focuslock.service.location.LocationStateRefresher.isMock(loc)) {
                    lat = loc.latitude
                    lng = loc.longitude
                    fixAccuracy = loc.accuracy.takeIf { it > 0f }
                    controller.moveTo(loc.latitude, loc.longitude)
                    controller.mapView.controller.setZoom(18.0)
                }
            }
            .addOnFailureListener { locating = false }
    }

    LaunchedEffect(Unit) {
        if (!hasLocationPermission) {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        } else if (initialLat == 0.0 && initialLng == 0.0) {
            moveToCurrentLocation()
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
                text = if (locating) "Locating…" else "My location",
                onClick = { moveToCurrentLocation() },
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
                        update = { controller.update(lat, lng, radius) },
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
                        Text(
                            text = "Tap the map to move the pin",
                            color = P.onHero,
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Radius",
                                style = MaterialTheme.typography.titleSmall,
                                color = P.ink
                            )
                            Text(
                                text = buildString {
                                    append("${"%.5f".format(lat)}, ${"%.5f".format(lng)}")
                                    fixAccuracy?.let { acc ->
                                        append(" · ")
                                        append(com.focuslock.service.location.LocationStateRefresher.accuracyQualityLabel(acc))
                                    }
                                },
                                color = if (fixAccuracy != null && fixAccuracy!! <= 15f) P.accentDeep else P.muted,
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
                        listOf(10, 25, 50, 100, 200, 500).forEach { option ->
                            FocusChip(
                                text = "${option}m",
                                selected = radius == option,
                                onClick = {
                                    radius = option
                                    controller.update(lat, lng, option)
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

private class OsmMapController(
    context: Context,
    initialLat: Double,
    initialLng: Double,
    initialRadius: Int,
    private val onTap: (Double, Double) -> Unit
) {
    val mapView: MapView
    private val marker: Marker
    private val radiusPolygon: Polygon
    private var center = GeoPoint(initialLat, initialLng)
    private var radiusMeters = initialRadius.toDouble()

    init {
        configureOsmdroid(context)
        mapView = MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(15.0)
            controller.setCenter(center)
        }

        radiusPolygon = Polygon(mapView).apply {
            fillPaint.color = 0x2E1B7F56
            outlinePaint.color = 0xFF1B7F56.toInt()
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

    fun update(lat: Double, lng: Double, radius: Int) {
        center = GeoPoint(lat, lng)
        radiusMeters = radius.toDouble()
        marker.position = center
        marker.snippet = "Radius ${radius}m"
        radiusPolygon.setPoints(circlePoints(center, radiusMeters))
        mapView.invalidate()
    }

    fun moveTo(lat: Double, lng: Double) {
        mapView.controller.setZoom(16.0)
        mapView.controller.animateTo(GeoPoint(lat, lng))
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
