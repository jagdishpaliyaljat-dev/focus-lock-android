package com.focuslock.presentation.ui.rules

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.focuslock.presentation.ui.components.FocusPrimaryButton
import com.focuslock.presentation.ui.theme.Emerald500
import com.focuslock.presentation.ui.theme.Navy900
import com.focuslock.presentation.ui.theme.Navy950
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

/**
 * API-key-free map picker using OpenStreetMap (osmdroid).
 *
 * - Tap anywhere to move the blocking pin.
 * - Slider changes the geofence radius; the circle updates live.
 * - "My location" uses Play Services fused location for a quick fix.
 */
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

    // Sensible default (India) when no point has been picked yet, instead of the Atlantic.
    var lat by remember { mutableDoubleStateOf(if (initialLat == 0.0) 20.5937 else initialLat) }
    var lng by remember { mutableDoubleStateOf(if (initialLng == 0.0) 78.9629 else initialLng) }
    var radius by remember { mutableFloatStateOf(initialRadius.coerceIn(30, 2000).toFloat()) }
    var locating by remember { mutableStateOf(false) }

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
        OsmMapController(context, lat, lng, radius.toInt()) { newLat, newLng ->
            lat = newLat
            lng = newLng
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
        fused.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null)
            .addOnSuccessListener { loc ->
                locating = false
                if (loc != null) {
                    lat = loc.latitude
                    lng = loc.longitude
                    controller.moveTo(loc.latitude, loc.longitude)
                }
            }
            .addOnFailureListener { locating = false }
    }

    // Ask once on entry, then center on the user if this is a brand-new rule.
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

    Column(modifier = Modifier.fillMaxSize().background(Navy950)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Text(
                "Pick Location",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                modifier = Modifier.weight(1f)
            )
            if (locating) {
                Text("Locating…", color = Emerald500, style = MaterialTheme.typography.bodySmall)
            }
            IconButton(onClick = { moveToCurrentLocation() }) {
                Icon(Icons.Default.MyLocation, contentDescription = "Use current location", tint = Emerald500)
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                factory = { controller.mapView },
                update = { controller.update(lat, lng, radius.toInt()) },
                modifier = Modifier.fillMaxSize()
            )

            TextButton(
                onClick = { moveToCurrentLocation() },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
                    .background(Navy900, RoundedCornerShape(12.dp))
            ) {
                Text(
                    if (hasLocationPermission) "My location" else "Enable location",
                    color = Emerald500
                )
            }

            Text(
                "Tap the map to place the pin",
                color = Color.White,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(12.dp)
                    .background(Navy900.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }

        Column(modifier = Modifier.fillMaxWidth().background(Navy900).padding(20.dp)) {
            Text("Radius: ${radius.toInt()}m", color = Color.White, style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
                listOf(30, 40, 50, 100, 200, 500).forEach { preset ->
                    TextButton(onClick = { radius = preset.toFloat() }) {
                        Text(
                            "${preset}m",
                            color = if (radius.toInt() == preset) Emerald500 else Color(0xFF94A3B8),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
            Slider(
                value = radius,
                onValueChange = { radius = it },
                valueRange = 30f..2000f,
                // 10m increments between 30m and 2000m.
                steps = 196,
                colors = SliderDefaults.colors(thumbColor = Emerald500, activeTrackColor = Emerald500)
            )
            Text(
                "Lat: ${"%.5f".format(lat)}  Lng: ${"%.5f".format(lng)}",
                color = Color(0xFF94A3B8),
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(10.dp))
            FocusPrimaryButton(
                text = "Use This Location",
                onClick = { onDone(lat, lng, radius.toInt()) }
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "© OpenStreetMap contributors",
                color = Color(0xFF64748B),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.clickable {
                    uriHandler.openUri("https://www.openstreetmap.org/copyright")
                }
            )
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
            setBuiltInZoomControls(false)
            controller.setZoom(15.0)
            controller.setCenter(center)
        }

        radiusPolygon = Polygon(mapView).apply {
            fillPaint.color = 0x3310B981
            outlinePaint.color = 0xFF10B981.toInt()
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
