package com.focuslock.presentation.ui.rules

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.focuslock.presentation.ui.components.FocusPrimaryButton
import com.focuslock.presentation.ui.theme.Emerald500
import com.focuslock.presentation.ui.theme.Navy900
import com.focuslock.presentation.ui.theme.Navy950
import com.google.android.gms.location.LocationServices
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState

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
    var lat by remember { mutableDoubleStateOf(if (initialLat == 0.0) 37.7749 else initialLat) }
    var lng by remember { mutableDoubleStateOf(if (initialLng == 0.0) -122.4194 else initialLng) }
    var radius by remember { mutableFloatStateOf(initialRadius.coerceIn(100, 2000).toFloat()) }
    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasLocationPermission = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    }

    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(LatLng(lat, lng), 15f)
    }

    fun moveToCurrentLocation() {
        if (!hasLocationPermission) {
            permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            return
        }
        val fused = LocationServices.getFusedLocationProviderClient(context)
        fused.lastLocation.addOnSuccessListener { loc ->
            if (loc != null) {
                lat = loc.latitude
                lng = loc.longitude
                cameraPositionState.move(CameraUpdateFactory.newLatLngZoom(LatLng(lat, lng), 16f))
            }
        }
    }

    LaunchedEffect(hasLocationPermission) {
        // no-op; user can tap "My Location"
    }

    Column(modifier = Modifier.fillMaxSize().background(Navy950)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Text("Pick Location", style = MaterialTheme.typography.titleLarge, color = Color.White, modifier = Modifier.weight(1f))
            IconButton(onClick = { moveToCurrentLocation() }) {
                Icon(Icons.Default.MyLocation, contentDescription = "Use current location", tint = Emerald500)
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            GoogleMap(
                modifier = Modifier.fillMaxSize(),
                cameraPositionState = cameraPositionState,
                properties = MapProperties(isMyLocationEnabled = hasLocationPermission),
                uiSettings = MapUiSettings(zoomControlsEnabled = true, myLocationButtonEnabled = false),
                onMapClick = { tapped ->
                    lat = tapped.latitude
                    lng = tapped.longitude
                }
            ) {
                Marker(
                    state = MarkerState(position = LatLng(lat, lng)),
                    title = "Block location",
                    snippet = "Radius ${radius.toInt()}m"
                )
                Circle(
                    center = LatLng(lat, lng),
                    radius = radius.toDouble(),
                    fillColor = Emerald500.copy(alpha = 0.15f),
                    strokeColor = Emerald500,
                    strokeWidth = 2f
                )
            }

            if (!hasLocationPermission) {
                TextButton(
                    onClick = { moveToCurrentLocation() },
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).background(Navy900, RoundedCornerShape(12.dp))
                ) {
                    Text("Enable location", color = Emerald500)
                }
            }
        }

        Column(modifier = Modifier.fillMaxWidth().background(Navy900).padding(20.dp)) {
            Text("Radius: ${radius.toInt()}m", color = Color.White, style = MaterialTheme.typography.titleMedium)
            Slider(
                value = radius,
                onValueChange = { radius = it },
                valueRange = 100f..2000f,
                steps = 18,
                colors = SliderDefaults.colors(thumbColor = Emerald500, activeTrackColor = Emerald500)
            )
            Text(
                "Lat: ${"%.5f".format(lat)}  Lng: ${"%.5f".format(lng)}",
                color = Color(0xFF94A3B8),
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(10.dp))
            FocusPrimaryButton(text = "Use This Location", onClick = { onDone(lat, lng, radius.toInt()) })
            Spacer(Modifier.height(8.dp))
            Text(
                "Map requires a Google Maps API key (MAPS_API_KEY). Manual coordinates still work in the rule editor.",
                color = Color(0xFF64748B),
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
