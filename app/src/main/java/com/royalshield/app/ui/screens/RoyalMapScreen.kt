@file:OptIn(MapsComposeExperimentalApi::class, ExperimentalMaterial3Api::class)

package com.royalshield.app.ui.screens

import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Tune
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.location.Geocoder
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import com.royalshield.app.ui.components.RoyalIcon as Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.maps.android.compose.*
import com.royalshield.app.R
import com.royalshield.app.data.MapReminder
import com.royalshield.app.data.AvailabilityState
import com.royalshield.app.features.riskprediction.data.models.RiskMapStatus
import com.royalshield.app.features.riskprediction.data.models.isRenderableOnMap
import com.royalshield.app.features.riskprediction.ui.RiskMapViewModel
import com.royalshield.app.features.riskprediction.ui.createRiskGradient
import com.google.maps.android.heatmaps.HeatmapTileProvider
import com.google.maps.android.heatmaps.WeightedLatLng
import com.royalshield.app.features.trackingshield.TrackingShieldViewModel
import com.royalshield.app.features.trackingshield.data.GpsMode
import com.royalshield.app.features.trackingshield.data.TrackingMode
import com.royalshield.app.managers.PreferencesManager
import com.royalshield.app.ui.theme.RoyalGold
import com.royalshield.app.ui.components.RoyalMapZoneDetailsSheet
import com.royalshield.app.ui.components.verifiedItems
import com.royalshield.app.ui.viewmodels.GlobalMapViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.Locale
import kotlin.math.*

private val MapBlack = Color(0xFF050505)
private val MapPanel = Color(0xE6090909)
private val MapGreen = Color(0xFF00FF94)
private val MapCyan = Color(0xFF00E5FF)
private val MapRed = Color(0xFFFF3B30)
private val MapCaution = Color(0xFFFFD54F)

@SuppressLint("MissingPermission")
@Composable
fun RoyalMapScreen(
    onBack: () -> Unit = {},
    forecastAvailability: AvailabilityState = AvailabilityState.Unavailable("STATUS_UNVERIFIED"),
    threatMapAvailability: AvailabilityState = AvailabilityState.Unavailable("STATUS_UNVERIFIED"),
    trackingVm: TrackingShieldViewModel = viewModel(),
    globalVm: GlobalMapViewModel = viewModel(),
    riskVm: RiskMapViewModel = viewModel()
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val trackingState by trackingVm.uiState.collectAsState()
    val centerRequest by trackingVm.centerRequest.collectAsState()
    val reminders by globalVm.reminders.collectAsState()
    val riskState by riskVm.uiState.collectAsState()
    var timeline by remember { mutableStateOf(PreferencesManager.getLocationTimeline()) }
    var selectedTab by remember { mutableStateOf(RoyalMapTab.CONTROL) }
    var pinnedDestination by remember { mutableStateOf<LatLng?>(null) }
    var navigateTo: (LatLng) -> Unit = {}
    var navigateToQuery: (String) -> Unit = {}

    var showAddReminder by remember { mutableStateOf(false) }
    var showTimeline by remember { mutableStateOf(false) }
    var showAgentDialog by remember { mutableStateOf(false) }
    var showCameras by remember { mutableStateOf(true) }
    var showPolice by remember { mutableStateOf(true) }
    var showSpeed by remember { mutableStateOf(true) }
    var showProtest by remember { mutableStateOf(true) }
    var showTheft by remember { mutableStateOf(true) }
    var showCyber by remember { mutableStateOf(true) }
    val iconPreference = remember(context) { NavigationIconPreference(context) }
    var navigationIcon by remember(iconPreference) { mutableStateOf(iconPreference.read()) }
    var showIcons by remember { mutableStateOf(false) }
    var follow3D by remember { mutableStateOf(false) }
    var tripReplay by remember { mutableStateOf<TripReplay?>(null) }
    var liveFix by remember { mutableStateOf<android.location.Location?>(null) }
    var is3D by remember { mutableStateOf(false) }
    val displayPreference = remember(context) { RoyalMapDisplayPreference(context) }
    var preferredStyle by remember(displayPreference) { mutableStateOf(displayPreference.readStyle()) }
    val baseStyle = preferredStyle ?: if (tripReplay != null) RoyalMapStyle.HYBRID else RoyalMapStyle.DARK
    var hiddenLayers by remember(displayPreference) { mutableStateOf(displayPreference.readHiddenLayers()) }
    var hiddenZones by remember(displayPreference) { mutableStateOf(displayPreference.readHiddenZones()) }
    var showMapLayers by rememberSaveable { mutableStateOf(false) }
    var showAddressSearch by rememberSaveable { mutableStateOf(false) }
    var searchedDestination by remember { mutableStateOf<RoyalMapDestination?>(null) }
    var activeInAppRoute by remember { mutableStateOf<InAppActiveRoute?>(null) }

    fun isZoneVisible(layer: RoyalMapLayer, id: String) =
        layer.name !in hiddenLayers && zoneVisibilityKey(layer, id) !in hiddenZones
    var isGoogleMapLoaded by remember { mutableStateOf(false) }
    var currentLocation by remember { mutableStateOf<LatLng?>(null) }
    var lastRecordedLocation by remember { mutableStateOf<LatLng?>(null) }
    var lastGpsUpdate by remember { mutableStateOf("--") }
    var selectedFamilyZone by remember { mutableStateOf<RoyalMapZoneDetails?>(null) }

    val fusedLocationClient = remember { LocationServices.getFusedLocationProviderClient(context) }
    var isSystemLocationEnabled by remember { mutableStateOf(isDeviceLocationEnabled(context)) }
    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        )
    }
    val locationSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        isSystemLocationEnabled = isDeviceLocationEnabled(context)
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        hasLocationPermission = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    }

    LaunchedEffect(isSystemLocationEnabled, hasLocationPermission) {
        if (isSystemLocationEnabled && !hasLocationPermission) {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    LaunchedEffect(isSystemLocationEnabled, hasLocationPermission) {
        if (isSystemLocationEnabled && hasLocationPermission) {
            fusedLocationClient.lastLocation.addOnSuccessListener { location ->
                location ?: return@addOnSuccessListener
                currentLocation = LatLng(location.latitude, location.longitude)
                lastGpsUpdate = java.text.SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                    .format(java.util.Date(location.time))
            }
        }
    }

    LaunchedEffect(trackingState.deviceRole, hasLocationPermission) {
        if (trackingState.deviceRole == "CHILD" && hasLocationPermission) {
            trackingVm.startChildLocationService()
        }
    }

    val defaultCenter = LatLng(25.7617, -80.1918)
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(defaultCenter, 13f)
    }
    val currentZoom by remember { derivedStateOf { cameraPositionState.position.zoom } }
    var weatherState by remember { mutableStateOf<WeatherState>(WeatherState.Unavailable) }

    // Fetch real live weather for the active map center (fail-closed if unavailable/stale)
    LaunchedEffect(isGoogleMapLoaded, currentLocation) {
        if (!isGoogleMapLoaded) return@LaunchedEffect
        val target = currentLocation ?: defaultCenter
        weatherState = RoyalMapWeatherClient.fetchCurrent(target.latitude, target.longitude)
    }

    // Smoothly dampen tilt when the user finishes zooming out to prevent distortion
    LaunchedEffect(cameraPositionState.isMoving) {
        if (cameraPositionState.isMoving || follow3D || tripReplay != null) return@LaunchedEffect
        val pos = cameraPositionState.position
        val allowedTilt = maxAllowedTiltForZoom(pos.zoom)
        if (pos.tilt > allowedTilt + 1.5f) {
            cameraPositionState.animate(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder(pos).tilt(allowedTilt).build()
                ),
                320,
            )
        }
    }
    val mapStyle = remember(context, baseStyle) {
        baseStyle.style?.let { MapStyleOptions.loadRawResourceStyle(context, it) }
    }
    val mapSignals = remember(trackingState.mapLayers, threatMapAvailability) {
        verifiedItems(
            threatMapAvailability,
            trackingState.mapLayers.map { it.toRoyalMapSignal() },
        )
    }
    val mapSignalIcons = remember(context, mapSignals, isGoogleMapLoaded) {
        if (!isGoogleMapLoaded) {
            emptyMap()
        } else {
            mapSignals.associate { signal ->
            signal.id to bitmapDescriptorFromDrawable(context, signal.iconRes, 46)
            }
        }
    }

    fun toggleSignalLayer(label: String, currentlyVisible: Boolean, update: (Boolean) -> Unit) {
        val isVisible = !currentlyVisible
        update(isVisible)
        Toast.makeText(
            context,
            "$label alerts ${if (isVisible) "shown" else "hidden"}",
            Toast.LENGTH_SHORT
        ).show()
    }
    val showForecastHotspots = RoyalMapLayer.HOTSPOTS.name !in hiddenLayers
    val following = follow3D && hasLocationPermission && isSystemLocationEnabled
    val replaying = tripReplay != null
    var browsing by remember(following) { mutableStateOf(false) }
    var isRerouting by remember { mutableStateOf(false) }
    fun startInAppRoute(destination: RoyalMapDestination) {
        val origin = currentLocation ?: defaultCenter
        scope.launch {
            val route = fetchRoadRoute(
                origin = origin,
                destination = destination,
                signals = mapSignals,
                safeZones = trackingState.safeZones,
                riskZones = trackingState.riskZones,
                forecastZones = riskState.normalizedRiskZones,
                reminders = reminders,
            )
            if (route == null) {
                Toast.makeText(context, "Could not calculate road route right now.", Toast.LENGTH_SHORT).show()
                return@launch
            }
            searchedDestination = destination
            activeInAppRoute = route
            tripReplay = null
            follow3D = true
            is3D = true
            browsing = false
            cameraPositionState.animate(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder()
                        .target(origin)
                        .zoom(16.5f)
                        .tilt(52f)
                        .build()
                ),
                650,
            )
        }
    }

    // Real-time auto-rerouting if user deviates > 80m from the active road route
    LaunchedEffect(liveFix, activeInAppRoute?.destination) {
        val route = activeInAppRoute ?: return@LaunchedEffect
        val fix = liveFix ?: return@LaunchedEffect
        if (isRerouting) return@LaunchedEffect
        val userPos = LatLng(fix.latitude, fix.longitude)
        if (minDistanceToPolylineMeters(userPos, route.points) > 80.0) {
            isRerouting = true
            val updated = fetchRoadRoute(
                origin = userPos,
                destination = route.destination,
                signals = mapSignals,
                safeZones = trackingState.safeZones,
                riskZones = trackingState.riskZones,
                forecastZones = riskState.normalizedRiskZones,
                reminders = reminders,
            )
            if (updated != null) {
                activeInAppRoute = updated
            }
            isRerouting = false
        }
    }
    navigateTo = { dest ->
        startInAppRoute(RoyalMapDestination("Selected Destination", dest))
    }
    navigateToQuery = { query ->
        scope.launch {
            val found = runCatching { findRoyalMapAddresses(context, query, 1).firstOrNull() }.getOrNull()
            if (found != null) {
                startInAppRoute(found)
            } else {
                Toast.makeText(context, "Could not locate address on Royal Map.", Toast.LENGTH_SHORT).show()
            }
        }
    }
    var heading by remember { mutableFloatStateOf(0f) }
    val followFix = liveFix.takeIf { following }
    val moving = cameraPositionState.isMoving
    val reason = cameraPositionState.cameraMoveStartedReason
    LaunchedEffect(moving, reason) {
        if (following && moving && reason == CameraMoveStartedReason.GESTURE) browsing = true
        if (moving && reason == CameraMoveStartedReason.GESTURE) tripReplay?.playing = false
    }
    fun exitNavigation() {
        follow3D = false
        is3D = false
        val target = currentLocation ?: cameraPositionState.position.target
        scope.launch { cameraPositionState.animate(CameraUpdateFactory.newLatLngZoom(target, 16f), 600) }
    }
    fun exitReplay() {
        val previous = tripReplay?.previousCamera ?: return
        tripReplay = null
        scope.launch { cameraPositionState.animate(CameraUpdateFactory.newCameraPosition(previous), 600) }
    }
    androidx.activity.compose.BackHandler(enabled = following || replaying) {
        if (replaying) exitReplay() else exitNavigation()
    }
    LaunchedEffect(hasLocationPermission, isSystemLocationEnabled) {
        if (!hasLocationPermission || !isSystemLocationEnabled) {
            liveFix = null
            if (follow3D) exitNavigation()
        }
    }
    val followIcon = remember(context, isGoogleMapLoaded, navigationIcon) {
        if (isGoogleMapLoaded) bitmapDescriptorFromDrawable(context, navigationIcon.drawable, if (navigationIcon == NavigationIcon.ARROW) 46 else 56)
        else null
    }
    val heatmapProvider = remember(riskState.normalizedRiskZones, riskState.mapStatus, hiddenLayers, hiddenZones, currentZoom) {
        if (riskState.mapStatus != RiskMapStatus.LOADED || !shouldShowRiskHeatmap(currentZoom)) {
            null
        } else {
            val weighted = riskState.normalizedRiskZones
                .filter { isZoneVisible(riskCategory(it.riskLevel).forecastLayer(), it.h3Cell) }
                .mapNotNull { zone ->
                    if (!zone.latitude.isFinite() || !zone.longitude.isFinite()) null
                    else WeightedLatLng(
                        LatLng(zone.latitude, zone.longitude),
                        (zone.riskScore / 100.0).coerceIn(0.05, 1.0),
                    )
                }
            if (weighted.isEmpty()) null
            else HeatmapTileProvider.Builder()
                .weightedData(weighted)
                .radius(heatmapRadiusForZoom(currentZoom))
                .opacity(0.55)
                .gradient(createRiskGradient())
                .build()
        }
    }
    LaunchedEffect(isGoogleMapLoaded, followFix, browsing) {
        if (!isGoogleMapLoaded || followFix == null || browsing) return@LaunchedEffect
        val camera = CameraPosition.Builder(cameraPositionState.position)
            .target(LatLng(followFix.latitude, followFix.longitude))
            .zoom(navigationZoom(followFix.speed))
            .tilt(65f)
            .bearing(heading)
            .build()
        cameraPositionState.animate(CameraUpdateFactory.newCameraPosition(camera), 900)
    }

    LaunchedEffect(centerRequest) {
        centerRequest?.let {
            follow3D = false
            cameraPositionState.animate(CameraUpdateFactory.newLatLngZoom(it, 16f), 700)
            trackingVm.consumeCenterRequest()
        }
    }

    // Load Forecast Engine data when the map is ready and we have a position
    LaunchedEffect(isGoogleMapLoaded, currentLocation) {
        if (!isGoogleMapLoaded) return@LaunchedEffect
        val loc = currentLocation ?: defaultCenter
        val delta = 0.25
        riskVm.loadRiskMap(
            minLat = loc.latitude - delta,
            minLng = loc.longitude - delta,
            maxLat = loc.latitude + delta,
            maxLng = loc.longitude + delta
        )
        riskVm.loadHotspots(
            minLat = loc.latitude - delta,
            minLng = loc.longitude - delta,
            maxLat = loc.latitude + delta,
            maxLng = loc.longitude + delta
        )
    }

    LaunchedEffect(currentLocation) {
        currentLocation?.let { loc ->
            if (lastRecordedLocation == null || distanceMeters(lastRecordedLocation!!, loc) > 300) {
                lastRecordedLocation = loc
                scope.launch(Dispatchers.IO) {
                    val address = resolveAddress(context, loc) ?: "Secured GPS sector"
                    PreferencesManager.addVisitedPlace(loc.latitude, loc.longitude, address)
                    timeline = PreferencesManager.getLocationTimeline()
                }
            }
        }
    }

    if (hasLocationPermission && isSystemLocationEnabled) {
        DisposableEffect(fusedLocationClient, following) {
            var lastRefresh = 0L
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, if (following) 1000L else 3500L)
                .setMinUpdateIntervalMillis(if (following) 900L else 1800L)
                .setMinUpdateDistanceMeters(if (following) 0f else 1f)
                .build()
            val callback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    result.lastLocation?.let { loc ->
                        val latLng = LatLng(loc.latitude, loc.longitude)
                        if (loc.hasBearing() && (!loc.hasSpeed() || loc.speed >= 1f)) {
                            heading = loc.bearing
                        }
                        liveFix = loc
                        // Keep forecast requests at the normal map cadence.
                        val now = android.os.SystemClock.elapsedRealtime()
                        if (!following || lastRefresh == 0L || now - lastRefresh >= 3500L) {
                            currentLocation = latLng
                            lastRefresh = now
                        }
                        lastGpsUpdate = java.text.SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                            .format(java.util.Date())
                    }
                }
            }
            fusedLocationClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
            onDispose { fusedLocationClient.removeLocationUpdates(callback) }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MapBlack)
    ) {
        GoogleMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = cameraPositionState,
            contentPadding = if (following || replaying) {
                PaddingValues(top = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.30f).dp)
            } else PaddingValues(0.dp),
            properties = MapProperties(
                isMyLocationEnabled = hasLocationPermission && isSystemLocationEnabled && followFix == null && !replaying,
                mapStyleOptions = mapStyle,
                mapType = baseStyle.type,
                isBuildingEnabled = is3D || following || replaying
            ),
            uiSettings = MapUiSettings(
                zoomControlsEnabled = false,
                mapToolbarEnabled = false,
                compassEnabled = false,
                myLocationButtonEnabled = false
            ),
            onMapLoaded = { isGoogleMapLoaded = true },
            onMapLongClick = { latLng ->
                pinnedDestination = latLng
                showAddReminder = true
            }
        ) {
            currentLocation?.let {
                GroundOverlay(
                    position = GroundOverlayPosition.create(it, 180f, 180f),
                    image = RadialGlowCache.get(MapCyan),
                    transparency = 1f - radialOverlayAlphaForZoom(currentZoom) * 0.65f,
                )
            }

            searchedDestination?.let { destination ->
                key(destination) {
                    Marker(
                        state = MarkerState(destination.position),
                        title = destination.label,
                        snippet = stringResource(R.string.royal_map_open_directions),
                        onInfoWindowClick = { navigateTo(destination.position) },
                    )
                }
            }

            trackingState.safeZones.filter { isZoneVisible(RoyalMapLayer.SAFE, it.id) }.forEach { zone ->
                key("safe-zone-${zone.id}-${zone.center.latitude}-${zone.center.longitude}") {
                    val points = remember(zone.center, zone.radiusMeters) {
                        geofencePolygon(zone.center, zone.radiusMeters)
                    }
                    val details = remember(zone) { zone.toRoyalMapZoneDetails() }
                    val isSelected = selectedFamilyZone?.id == details.id &&
                        selectedFamilyZone?.center == details.center
                    if (points.size >= 3) {
                        Polygon(
                            points = points,
                            clickable = true,
                            geodesic = true,
                            fillColor = MapGreen.copy(alpha = if (isSelected) 0.26f else 0.14f),
                            strokeColor = MapGreen.copy(alpha = 0.92f),
                            strokeWidth = if (isSelected) 6f else 3f,
                            onClick = {
                                riskVm.clearSelection()
                                selectedFamilyZone = details
                            },
                        )
                    }
                    Marker(
                        state = MarkerState(zone.center),
                        title = zone.name.ifBlank { details.category.label },
                        snippet = details.category.label,
                        icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_GREEN),
                        onClick = {
                            riskVm.clearSelection()
                            selectedFamilyZone = details
                            false
                        },
                    )
                }
            }

            trackingState.riskZones.filter { isZoneVisible(RoyalMapLayer.FAMILY_RISK, it.id) }.forEach { zone ->
                key("risk-zone-${zone.id}-${zone.center.latitude}-${zone.center.longitude}") {
                    val points = remember(zone.center, zone.radiusMeters) {
                        geofencePolygon(zone.center, zone.radiusMeters)
                    }
                    val details = remember(zone) { zone.toRoyalMapZoneDetails() }
                    val isSelected = selectedFamilyZone?.id == details.id &&
                        selectedFamilyZone?.center == details.center
                    if (points.size >= 3) {
                        Polygon(
                            points = points,
                            clickable = true,
                            geodesic = true,
                            fillColor = MapRed.copy(alpha = if (isSelected) 0.27f else 0.15f),
                            strokeColor = MapRed.copy(alpha = 0.94f),
                            strokeWidth = if (isSelected) 6f else 3f,
                            onClick = {
                                riskVm.clearSelection()
                                selectedFamilyZone = details
                            },
                        )
                    }
                    Marker(
                        state = MarkerState(zone.center),
                        title = zone.name.ifBlank { details.category.label },
                        snippet = "${details.category.label} Â· Threat ${zone.threatLevel.coerceIn(1, 5)}/5",
                        icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_RED),
                        onClick = {
                            riskVm.clearSelection()
                            selectedFamilyZone = details
                            false
                        },
                    )
                }
            }

            if (showForecastHotspots) {
                val verifiedHotspots = verifiedItems(forecastAvailability, trackingState.hotspots)
                val clusters = remember(verifiedHotspots, currentZoom) {
                    clusterByZoom(
                        items = verifiedHotspots,
                        zoom = currentZoom,
                        lat = { it.center.lat },
                        lng = { it.center.lng },
                        weight = { it.riskScore },
                    )
                }
                clusters.forEach { cluster ->
                    val hotspot = cluster.items.maxByOrNull { it.riskScore } ?: return@forEach
                    val color = when (hotspot.riskLevel.uppercase()) {
                        "CRITICAL", "HIGH" -> MapRed
                        "MEDIUM" -> RoyalGold
                        else -> MapGreen
                    }
                    val radiusMeters = hotspot.radiusMeters.coerceIn(50.0, 50_000.0)
                    GroundOverlay(
                        position = GroundOverlayPosition.create(cluster.center, (radiusMeters * 2.4).toFloat()),
                        image = RadialGlowCache.get(color),
                        transparency = 1f - radialOverlayAlphaForZoom(currentZoom),
                    )
                    if (cluster.isSingle && shouldShowDetailedMarkers(currentZoom)) {
                        Marker(
                            state = MarkerState(cluster.center),
                            title = "Forecast ${hotspot.riskLevel}",
                            snippet = "${hotspot.eventCount} signals",
                            icon = BitmapDescriptorFactory.defaultMarker(
                                if (color == MapRed) BitmapDescriptorFactory.HUE_RED else BitmapDescriptorFactory.HUE_YELLOW
                            )
                        )
                    } else if (!cluster.isSingle) {
                        Marker(
                            state = MarkerState(cluster.center),
                            title = "${cluster.count} Forecast Zones",
                            snippet = "Peak: ${hotspot.riskLevel}",
                            icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_ORANGE)
                        )
                    }
                }
            }

            mapSignals.forEach { signal ->
                val isVisible = when (signal.type) {
                    RoyalMapSignalType.CAMERA -> showCameras
                    RoyalMapSignalType.POLICE -> showPolice
                    RoyalMapSignalType.SPEED -> showSpeed
                    RoyalMapSignalType.PROTEST -> showProtest
                    RoyalMapSignalType.THEFT -> showTheft
                    RoyalMapSignalType.CYBER -> showCyber
                }
                if (isVisible) {
                    SignalCircle(signal)
                    Marker(
                        state = MarkerState(signal.position),
                        title = signal.title,
                        snippet = signal.snippet,
                        icon = mapSignalIcons[signal.id] ?: BitmapDescriptorFactory.defaultMarker(signal.hue)
                    )
                }
            }

            // === Forecast Engine: Smooth HeatmapTileProvider (all zoom levels) ===
            heatmapProvider?.let { provider ->
                TileOverlay(
                    tileProvider = provider,
                    fadeIn = true,
                    zIndex = 2f,
                )
            }

            // === Forecast Engine: Soft round feathered glow zones (no straight polygon edges) ===
            if (riskState.mapStatus == RiskMapStatus.LOADED && shouldShowZonePolygons(currentZoom)) {
                val baseGlowAlpha = radialOverlayAlphaForZoom(currentZoom).coerceIn(0.45f, 0.85f)
                riskState.normalizedRiskZones
                    .filter { it.polygon.size >= 3 && isZoneVisible(riskCategory(it.riskLevel).forecastLayer(), it.h3Cell) }
                    .forEach { zone ->
                    val details = zone.toRoyalMapZoneDetails()
                    val riskColor = when (details.category) {
                        RoyalMapZoneCategory.SAFE -> MapGreen
                        RoyalMapZoneCategory.CAUTION -> MapCaution
                        RoyalMapZoneCategory.RISK -> MapRed
                    }
                    val isSelected = riskState.selectedNormalizedZone?.h3Cell == zone.h3Cell
                    val glowDiameterMeters = if (isSelected) 980f else 760f
                    GroundOverlay(
                        position = GroundOverlayPosition.create(details.center, glowDiameterMeters),
                        image = RadialGlowCache.get(riskColor),
                        transparency = if (isSelected) 0.08f else (1f - baseGlowAlpha),
                        zIndex = if (isSelected) 3f else 2f,
                        clickable = true,
                        onClick = {
                            selectedFamilyZone = null
                            riskVm.selectNormalizedZone(zone)
                            scope.launch {
                                cameraPositionState.animate(
                                    CameraUpdateFactory.newLatLngZoom(details.center, 16f),
                                    650,
                                )
                            }
                        },
                    )
                    if (isSelected) {
                        Marker(
                            state = MarkerState(details.center),
                            title = details.name,
                            snippet = "${details.category.label} · ${zone.riskScore.toInt()}/100",
                            icon = BitmapDescriptorFactory.defaultMarker(
                                when (details.category) {
                                    RoyalMapZoneCategory.SAFE -> BitmapDescriptorFactory.HUE_GREEN
                                    RoyalMapZoneCategory.CAUTION -> BitmapDescriptorFactory.HUE_YELLOW
                                    RoyalMapZoneCategory.RISK -> BitmapDescriptorFactory.HUE_RED
                                },
                            ),
                        )
                    }
                }
            }

            // Forecast hotspots are independent from the H3 zone-layer request.
            if (riskState.showHotspots && showForecastHotspots) {
                val renderableHotspots = riskState.normalizedHotspots.filter { it.isRenderableOnMap() }
                val hotspotClusters = remember(renderableHotspots, currentZoom) {
                    clusterByZoom(
                        items = renderableHotspots,
                        zoom = currentZoom,
                        lat = { it.latitude },
                        lng = { it.longitude },
                        weight = { it.riskScore },
                    )
                }
                hotspotClusters.forEach { cluster ->
                    val hotspot = cluster.items.maxByOrNull { it.riskScore } ?: return@forEach
                    val riskColor = when (hotspot.riskLevel) {
                        com.royalshield.app.features.riskprediction.data.models.RiskLevel.CRITICAL,
                        com.royalshield.app.features.riskprediction.data.models.RiskLevel.HIGH -> MapRed
                        com.royalshield.app.features.riskprediction.data.models.RiskLevel.ELEVATED -> RoyalGold
                        else -> MapGreen
                    }
                    val radiusMeters = hotspot.radiusMeters.coerceIn(50.0, 50_000.0)
                    GroundOverlay(
                        position = GroundOverlayPosition.create(cluster.center, (radiusMeters * 2.4).toFloat()),
                        image = RadialGlowCache.get(riskColor),
                        transparency = 1f - radialOverlayAlphaForZoom(currentZoom),
                    )
                    if (cluster.isSingle && shouldShowDetailedMarkers(currentZoom)) {
                        Marker(
                            state = MarkerState(cluster.center),
                            title = "Forecast ${hotspot.riskLevel.label}",
                            snippet = "${hotspot.eventCount} verified signals",
                            icon = BitmapDescriptorFactory.defaultMarker(
                                if (riskColor == MapRed) BitmapDescriptorFactory.HUE_RED else BitmapDescriptorFactory.HUE_YELLOW
                            )
                        )
                    } else if (!cluster.isSingle) {
                        Marker(
                            state = MarkerState(cluster.center),
                            title = "${cluster.count} Risk Hotspots",
                            snippet = "Peak: ${hotspot.riskLevel.label}",
                            icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_ORANGE)
                        )
                    }
                }
            }

            if (isGoogleMapLoaded) reminders.forEach { reminder ->
                key(reminder.id) {
                    val position = LatLng(reminder.lat, reminder.lon)
                    Marker(
                        state = remember(position) { MarkerState(position) },
                        title = reminder.name,
                        snippet = reminder.address,
                        icon = BitmapDescriptorFactory.defaultMarker(
                            if (reminder.isActive) BitmapDescriptorFactory.HUE_AZURE else BitmapDescriptorFactory.HUE_VIOLET
                        )
                    )
                }
            }

            activeInAppRoute?.let { activeRoute ->
                Polyline(points = activeRoute.points, color = Color.Black, width = 14f, zIndex = 7f)
                Polyline(points = activeRoute.points, color = Color(0xFFFFC740), width = 8f, zIndex = 8f)
                activeRoute.elementsAlongRoute.forEach { element ->
                    val accent = when (element.kind) {
                        RouteElementKind.SAFE_ZONE -> MapGreen
                        RouteElementKind.RISK_ZONE, RouteElementKind.FORECAST_ZONE -> MapRed
                        RouteElementKind.REMINDER -> RoyalGold
                        RouteElementKind.SIGNAL -> MapCaution
                    }
                    Circle(
                        center = element.position,
                        radius = 110.0,
                        fillColor = accent.copy(alpha = 0.22f),
                        strokeColor = accent.copy(alpha = 0.90f),
                        strokeWidth = 3f,
                        zIndex = 7f,
                    )
                    Marker(
                        state = MarkerState(element.position),
                        title = element.title,
                        snippet = "${element.subtitle} · ${element.distanceFromOriginMeters.toInt()}m along route",
                        icon = BitmapDescriptorFactory.defaultMarker(
                            when (element.kind) {
                                RouteElementKind.SAFE_ZONE -> BitmapDescriptorFactory.HUE_GREEN
                                RouteElementKind.RISK_ZONE, RouteElementKind.FORECAST_ZONE -> BitmapDescriptorFactory.HUE_RED
                                RouteElementKind.REMINDER -> BitmapDescriptorFactory.HUE_AZURE
                                RouteElementKind.SIGNAL -> BitmapDescriptorFactory.HUE_YELLOW
                            }
                        ),
                    )
                }
            }

            tripReplay?.let { activeTrip ->
                Polyline(points = activeTrip.points, color = Color.Black, width = 10f)
                Polyline(points = activeTrip.points, color = Color(0xFFFFC740), width = 7f)
                if (followIcon != null) {
                    val replayMarker = remember { MarkerState(activeTrip.position) }
                    SideEffect { replayMarker.position = activeTrip.position }
                    Marker(
                        state = replayMarker,
                        title = "Trip 3D replay",
                        icon = followIcon,
                        rotation = activeTrip.bearing - cameraPositionState.position.bearing,
                        anchor = androidx.compose.ui.geometry.Offset(0.5f, 0.5f),
                        zIndex = 10f
                    )
                }
            }

            if (followFix != null && followIcon != null) {
                val target = LatLng(followFix.latitude, followFix.longitude)
                val marker = remember { MarkerState(target) }
                SideEffect { marker.position = target }
                Marker(
                    state = marker,
                    title = "Current GPS position",
                    icon = followIcon,
                    rotation = heading - cameraPositionState.position.bearing,
                    anchor = androidx.compose.ui.geometry.Offset(0.5f, 0.5f),
                    zIndex = 10f
                )
            }
        }

        // Real, lifecycle- and battery-aware weather + day/night atmospheric overlay
        RoyalMapWeatherOverlay(
            weather = weatherState,
            modifier = Modifier.fillMaxSize(),
        )

        Column(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            RoyalMapHeader(
                onBack = onBack,
                onOpenAgent = { showAgentDialog = true },
                onChooseIcon = { showIcons = !showIcons; if (showIcons) showMapLayers = false },
                onCenter = center@{
                    if (following) {
                        browsing = false
                        return@center
                    }
                    tripReplay?.let {
                        it.center(cameraPositionState)
                        return@center
                    }
                    follow3D = false
                    val target = currentLocation ?: trackingState.child?.latLng ?: defaultCenter
                    scope.launch { cameraPositionState.animate(CameraUpdateFactory.newLatLngZoom(target, 16f), 600) }
                },
                forecast = when {
                    riskState.mapStatus == RiskMapStatus.LOADED && riskState.forecastNotice != null -> {
                        riskState.forecastNotice.orEmpty()
                    }
                    forecastAvailability is AvailabilityState.Ready -> forecastSummary(trackingState.hotspots)
                    else -> "Unavailable"
                },
                lastGpsUpdate = lastGpsUpdate,
                weatherBadge = formatWeatherBadge(weatherState),
            )

            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val border = androidx.compose.foundation.BorderStroke(1.dp, RoyalGold.copy(alpha = 0.60f))
                Surface(
                    onClick = { showAddressSearch = true },
                    modifier = Modifier.weight(1f),
                    color = MapPanel,
                    shape = RoundedCornerShape(16.dp),
                    border = border,
                ) {
                    Row(
                        Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Default.Search, null, tint = RoyalGold)
                        Text(
                            stringResource(R.string.royal_map_search_address),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Surface(
                    onClick = { showMapLayers = !showMapLayers; if (showMapLayers) showIcons = false },
                    color = MapPanel,
                    shape = RoundedCornerShape(16.dp),
                    border = border,
                ) {
                    Row(
                        Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Default.Layers, null, tint = RoyalGold)
                        Text(stringResource(R.string.royal_map_layers), color = Color.White)
                    }
                }
            }

            val locationStatus = resolveMapLocationStatus(
                locationEnabled = isSystemLocationEnabled,
                hasPermission = hasLocationPermission,
                hasFix = currentLocation != null,
            )
            AnimatedVisibility(
                visible = locationStatus != MapLocationStatus.AVAILABLE,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            ) {
                MapLocationStatusCard(
                    status = locationStatus,
                    onEnableLocation = {
                        locationSettingsLauncher.launch(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                    },
                    onGrantPermission = {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                            ),
                        )
                    },
                )
            }

            // MODEL UNAVAILABLE banner â€” shown when Forecast Engine backend is down (503/timeout)
            AnimatedVisibility(
                visible = riskState.mapStatus == RiskMapStatus.BACKEND_ERROR ||
                    riskState.mapStatus == RiskMapStatus.OFFLINE,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1A0000)),
                    shape = RoundedCornerShape(16.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MapRed.copy(alpha = 0.72f)),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = MapRed, modifier = Modifier.size(18.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "MODEL UNAVAILABLE",
                                color = MapRed,
                                fontWeight = FontWeight.Black,
                                fontSize = 12.sp,
                                letterSpacing = 1.sp
                            )
                            Text(
                                "Forecast Engine offline. Risk zones are not verified.",
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }
        }

        if (following) {
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                activeInAppRoute?.let { route ->
                    val userPos = currentLocation ?: route.origin
                    val upcomingStep = resolveUpcomingManeuver(userPos, route.steps)
                    val distToNextTurn = upcomingStep?.let { haversineMeters(userPos, it.location) }
                    InAppRouteHudCard(
                        route = route,
                        upcomingStep = upcomingStep,
                        distanceToNextTurnMeters = distToNextTurn,
                        onElementClick = { element ->
                            browsing = true
                            scope.launch {
                                cameraPositionState.animate(CameraUpdateFactory.newLatLngZoom(element.position, 16f), 500)
                            }
                        },
                        onRecenter = {
                            browsing = false
                            scope.launch {
                                cameraPositionState.animate(
                                    CameraUpdateFactory.newLatLngZoom(currentLocation ?: route.origin, 15.5f),
                                    500
                                )
                            }
                        },
                        onStopRoute = {
                            activeInAppRoute = null
                            searchedDestination = null
                            exitNavigation()
                        },
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val speed = followFix?.takeIf { it.hasSpeed() }?.speed
                    val status = when {
                        browsing -> "Recenter"
                        followFix == null -> "Waiting for GPS"
                        speed == null -> "Navigate"
                        else -> "${kotlin.math.round(speed * 2.23694f).toInt()} mph"
                    }
                    ControlAction(status, Icons.Default.Navigation, true, Modifier.weight(1f)) { browsing = false }
                    ControlAction("Icon", Icons.Default.Palette, false, Modifier.weight(1f)) { showIcons = true }
                    ControlAction("2D View", Icons.Default.Layers, false, Modifier.weight(1f)) {
                        activeInAppRoute = null
                        exitNavigation()
                    }
                }
            }
        } else if (tripReplay != null) {
            TripControls(
                trip = tripReplay!!,
                camera = cameraPositionState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(12.dp),
                onIcon = { showIcons = true },
                onClose = { exitReplay() }
            )
        } else Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RoyalMapTabs(selectedTab = selectedTab, onTabSelected = {
                showTimeline = false
                selectedTab = it
            })
            if (threatMapAvailability is AvailabilityState.Ready) {
                MapSignalLayerPanel(
                    showCameras = showCameras,
                    showPolice = showPolice,
                    showSpeed = showSpeed,
                    onToggleCameras = { toggleSignalLayer("Camera", showCameras) { showCameras = it } },
                    onTogglePolice = { toggleSignalLayer("Police", showPolice) { showPolice = it } },
                    onToggleSpeed = { toggleSignalLayer("Speed", showSpeed) { showSpeed = it } },
                    showProtest = showProtest,
                    showTheft = showTheft,
                    showCyber = showCyber,
                    onToggleProtest = { toggleSignalLayer("Protest", showProtest) { showProtest = it } },
                    onToggleTheft = { toggleSignalLayer("Theft", showTheft) { showTheft = it } },
                    onToggleCyber = { toggleSignalLayer("Cyber", showCyber) { showCyber = it } }
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.Black.copy(alpha = 0.72f),
                    border = androidx.compose.foundation.BorderStroke(0.5.dp, RoyalGold.copy(alpha = 0.35f)),
                ) {
                    Text(
                        "Threat signal layers unavailable",
                        color = RoyalGold,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            AnimatedVisibility(visible = selectedTab == RoyalMapTab.CONTROL, enter = fadeIn(), exit = fadeOut()) {
                RoyalMapControlPanel(
                    trackingState = trackingState,
                    onLive = {
                        follow3D = false
                        trackingVm.switchMode(TrackingMode.LIVE)
                    },
                    isFollowing = following,
                    onChooseIcon = { showIcons = true },
                    onFollow = {
                        if (hasLocationPermission && isSystemLocationEnabled) {
                            tripReplay = null
                            follow3D = true
                            trackingVm.switchMode(TrackingMode.LIVE)
                            if (liveFix == null) {
                                Toast.makeText(context, "Waiting for GPS position", Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            Toast.makeText(context, "Enable location to follow your position", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onHistory = {
                        follow3D = false
                        trackingVm.switchMode(TrackingMode.HISTORY)
                        showTimeline = true
                    },
                    isReplaying = replaying,
                    onTripReplay = {
                        val latest = PreferencesManager.getLocationTimeline()
                        timeline = latest
                        val points = replayPoints(latest)
                        if (points.size < 2) {
                            Toast.makeText(context, "Record at least 2 locations to preview Trip 3D", Toast.LENGTH_SHORT).show()
                        } else {
                            follow3D = false
                            showTimeline = false
                            tripReplay = TripReplay(points, cameraPositionState.position)
                        }
                    },
                    onZones = { trackingVm.toggleZoneSheet(!trackingState.isZoneSheetOpen) },
                    onPanel = { trackingVm.toggleControlPanel(!trackingState.isControlPanelOpen) },
                    onGpsMode = { trackingVm.setGpsMode(it) },
                    onRefresh = { trackingVm.refreshChildLocation() },
                    is3D = is3D,
                    onToggle3D = {
                        follow3D = false
                        is3D = !is3D
                        val currentPos = cameraPositionState.position
                        val targetTilt = if (is3D) clampTiltForZoom(55f, currentPos.zoom) else 0f
                        val target = CameraPosition.Builder(currentPos)
                            .tilt(targetTilt)
                            .build()
                        scope.launch {
                            cameraPositionState.animate(
                                CameraUpdateFactory.newCameraPosition(target),
                                750
                            )
                        }
                    },
                    onMapLayers = { showMapLayers = !showMapLayers; if (showMapLayers) showIcons = false },
                )
            }
            if (selectedTab == RoyalMapTab.REMINDERS) {
                ReminderPanel(
                    reminders = reminders,
                    onAdd = { pinnedDestination = null; showAddReminder = true },
                    onDirections = { reminder ->
                        navigateTo(LatLng(reminder.lat, reminder.lon))
                    }
                )
            }
            AnimatedVisibility(visible = selectedTab == RoyalMapTab.SAFE, enter = fadeIn(), exit = fadeOut()) {
                SafeRecommendationsPanel(
                    currentLocation = currentLocation,
                    reminders = reminders,
                    hotspotCount = verifiedItems(forecastAvailability, trackingState.hotspots)
                        .count { it.riskLevel.uppercase() in listOf("HIGH", "CRITICAL") }
                )
            }
            AnimatedVisibility(visible = selectedTab == RoyalMapTab.HISTORY || showTimeline, enter = fadeIn(), exit = fadeOut()) {
                GpsHistoryPanel(
                    timeline = timeline,
                    onClear = {
                        PreferencesManager.clearLocationTimeline()
                        timeline = emptyList()
                        showTimeline = false
                    }
                )
            }
        }

        if (trackingState.isZoneSheetOpen) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(16.dp)
            ) {
                SafeZonesSheet(
                    safeZones = trackingState.safeZones,
                    riskZones = trackingState.riskZones,
                    onDeleteSafe = { trackingVm.deleteSafeZone(it) },
                    onDeleteRisk = { trackingVm.deleteRiskZone(it) },
                    onClose = { trackingVm.toggleZoneSheet(false) }
                )
            }
        }

        if (trackingState.isControlPanelOpen) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(16.dp)
            ) {
                ChildControlPanelSheet(
                    child = trackingState.child,
                    currentGpsMode = trackingState.child?.gpsMode ?: GpsMode.BALANCED,
                    onGpsModeSelected = { trackingVm.setGpsMode(it) },
                    onRefreshLocation = { trackingVm.refreshChildLocation() },
                    onPlayAlertSound = {
                        trackingState.child?.let {
                            trackingVm.playAlertSound(it.id)
                            Toast.makeText(context, "Alert sound command sent", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onClose = { trackingVm.toggleControlPanel(false) }
                )
            }
        }

        // Non-modal translucent glassmorphic floating panels (pan/zoom works outside, live preview stays open)
        val hiddenZoneLabels = remember(hiddenZones, trackingState.safeZones, trackingState.riskZones) {
            val familyZoneNames = buildMap {
                trackingState.safeZones.forEach { put(zoneVisibilityKey(RoyalMapLayer.SAFE, it.id), it.name) }
                trackingState.riskZones.forEach { put(zoneVisibilityKey(RoyalMapLayer.FAMILY_RISK, it.id), it.name) }
            }
            hiddenZones.associateWith { key ->
                val shortId = key.substringAfter(':').takeLast(8).uppercase(Locale.ROOT)
                familyZoneNames[key]?.takeIf(String::isNotBlank)
                    ?: if (key.startsWith("FORECAST:")) "H3 $shortId" else shortId
            }
        }
        RoyalMapLayersGlassPanel(
            visible = showMapLayers,
            style = baseStyle,
            hiddenLayers = hiddenLayers,
            hiddenZones = hiddenZoneLabels,
            onStyle = {
                preferredStyle = it
                displayPreference.writeStyle(it)
            },
            onToggleLayer = { layer ->
                hiddenLayers = if (layer.name in hiddenLayers) hiddenLayers - layer.name else hiddenLayers + layer.name
                displayPreference.writeHiddenLayers(hiddenLayers)
            },
            onRestoreZone = { id ->
                hiddenZones = hiddenZones - id
                displayPreference.writeHiddenZones(hiddenZones)
            },
            onDismiss = { showMapLayers = false },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 128.dp, end = 12.dp),
        )

        NavigationIconPickerGlassPanel(
            visible = showIcons,
            selected = navigationIcon,
            dismiss = { showIcons = false },
            select = { selected ->
                iconPreference.save(selected)
                navigationIcon = selected
            },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 128.dp, end = 12.dp),
        )
    }

    if (showAddressSearch) {
        RoyalMapAddressDialog(
            hasDestination = searchedDestination != null,
            onSelect = { destination ->
                showAddressSearch = false
                startInAppRoute(destination)
            },
            onOpenInMaps = { query ->
                showAddressSearch = false
                navigateToQuery(query)
            },
            onClear = {
                searchedDestination = null
                activeInAppRoute = null
                showAddressSearch = false
            },
            onDismiss = { showAddressSearch = false },
        )
    }

    val selectedZoneDetails = selectedFamilyZone ?: riskState.selectedNormalizedZone?.toRoyalMapZoneDetails()
    selectedZoneDetails?.let { details ->
        RoyalMapZoneDetailsSheet(
            details = details,
            onDismiss = {
                selectedFamilyZone = null
                riskVm.clearSelection()
            },
            onHideZone = {
                val layer = when {
                    selectedFamilyZone == null -> details.category.forecastLayer()
                    details.category == RoyalMapZoneCategory.SAFE -> RoyalMapLayer.SAFE
                    else -> RoyalMapLayer.FAMILY_RISK
                }
                hiddenZones = hiddenZones + zoneVisibilityKey(layer, details.id)
                displayPreference.writeHiddenZones(hiddenZones)
                selectedFamilyZone = null
                riskVm.clearSelection()
            },
            onCenterZone = {
                scope.launch {
                    cameraPositionState.animate(
                        CameraUpdateFactory.newLatLngZoom(details.center, 16f),
                        650,
                    )
                }
            },
        )
    }

    if (showAddReminder) {
        AddReminderDialog(
            pin = pinnedDestination,
            onDismiss = { showAddReminder = false },
            onSave = { name, address, latLng ->
                globalVm.addReminder(name, address, latLng.latitude, latLng.longitude)
                showAddReminder = false
                selectedTab = RoyalMapTab.REMINDERS
                navigateTo(latLng)
            }
        )
    }

    if (showAgentDialog) {
        com.royalshield.app.ui.components.VirtualAgentDialog(
            onDismiss = { showAgentDialog = false }
        )
    }
}

private enum class RoyalMapTab { CONTROL, REMINDERS, SAFE, HISTORY }

internal enum class RoyalMapSignalType { CAMERA, POLICE, SPEED, PROTEST, THEFT, CYBER }

internal data class RoyalMapSignal(
    val id: String,
    val type: RoyalMapSignalType,
    val title: String,
    val snippet: String,
    val position: LatLng,
    val radiusMeters: Double,
    val hue: Float,
    val color: Color,
    val iconRes: Int
)

private fun com.royalshield.app.features.riskprediction.data.remote.MapLayerPoint.toRoyalMapSignal(): RoyalMapSignal {
    val signalType = when (type.lowercase()) {
        "camera", "cameras", "surveillance" -> RoyalMapSignalType.CAMERA
        "police" -> RoyalMapSignalType.POLICE
        "speed", "speed_trap", "speed-zone" -> RoyalMapSignalType.SPEED
        "protest" -> RoyalMapSignalType.PROTEST
        "theft", "thief" -> RoyalMapSignalType.THEFT
        "cyber", "hacker" -> RoyalMapSignalType.CYBER
        else -> RoyalMapSignalType.CYBER
    }
    val color = when (signalType) {
        RoyalMapSignalType.CAMERA -> MapCyan
        RoyalMapSignalType.POLICE -> Color(0xFF4DA3FF)
        RoyalMapSignalType.SPEED -> RoyalGold
        RoyalMapSignalType.PROTEST -> Color(0xFFFFA726)
        RoyalMapSignalType.THEFT -> Color(0xFFB27CFF)
        RoyalMapSignalType.CYBER -> MapGreen
    }
    val icon = when (signalType) {
        RoyalMapSignalType.CAMERA -> R.drawable.pin_surveillance_map
        RoyalMapSignalType.POLICE -> R.drawable.pin_police_map
        RoyalMapSignalType.SPEED -> R.drawable.pin_speed_map
        RoyalMapSignalType.PROTEST -> R.drawable.pin_protest_map
        RoyalMapSignalType.THEFT -> R.drawable.pin_thief_map
        RoyalMapSignalType.CYBER -> R.drawable.pin_hacker_map
    }
    val hue = when (signalType) {
        RoyalMapSignalType.CAMERA -> BitmapDescriptorFactory.HUE_AZURE
        RoyalMapSignalType.POLICE -> BitmapDescriptorFactory.HUE_BLUE
        RoyalMapSignalType.SPEED, RoyalMapSignalType.PROTEST -> BitmapDescriptorFactory.HUE_ORANGE
        RoyalMapSignalType.THEFT -> BitmapDescriptorFactory.HUE_VIOLET
        RoyalMapSignalType.CYBER -> BitmapDescriptorFactory.HUE_GREEN
    }
    return RoyalMapSignal(
        id = id,
        type = signalType,
        title = title,
        snippet = "$snippet | $source",
        position = LatLng(lat, lng),
        radiusMeters = when (severity.uppercase()) {
            "HIGH", "CRITICAL" -> 150.0
            "MEDIUM" -> 120.0
            else -> 90.0
        },
        hue = hue,
        color = color,
        iconRes = icon
    )
}

@Composable
private fun SignalCircle(signal: RoyalMapSignal) {
    GroundOverlay(
        position = GroundOverlayPosition.create(signal.position, (signal.radiusMeters * 2.2).toFloat()),
        image = RadialGlowCache.get(signal.color),
        transparency = 0.35f,
    )
}

private fun isDeviceLocationEnabled(context: android.content.Context): Boolean {
    val manager = context.getSystemService(android.content.Context.LOCATION_SERVICE) as LocationManager
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        manager.isLocationEnabled
    } else {
        runCatching {
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }.getOrDefault(false)
    }
}

@Composable
private fun MapLocationStatusCard(
    status: MapLocationStatus,
    onEnableLocation: () -> Unit,
    onGrantPermission: () -> Unit,
) {
    val message = when (status) {
        MapLocationStatus.LOCATION_OFF -> "Location is off. Enable it to show your real device point."
        MapLocationStatus.PERMISSION_REQUIRED -> "Location permission is required to show your device point."
        MapLocationStatus.WAITING_FOR_FIX -> "Waiting for a real GPS fixâ€¦"
        MapLocationStatus.AVAILABLE -> return
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = MapPanel),
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, RoyalGold.copy(alpha = 0.62f)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Default.LocationOff, contentDescription = null, tint = RoyalGold)
            Text(message, color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
            when (status) {
                MapLocationStatus.LOCATION_OFF -> TextButton(onClick = onEnableLocation) {
                    Text("ENABLE", color = RoyalGold, fontWeight = FontWeight.Bold)
                }
                MapLocationStatus.PERMISSION_REQUIRED -> TextButton(onClick = onGrantPermission) {
                    Text("GRANT", color = RoyalGold, fontWeight = FontWeight.Bold)
                }
                else -> Unit
            }
        }
    }
}

@Composable
private fun RoyalMapHeader(
    onBack: () -> Unit,
    onCenter: () -> Unit,
    forecast: String,
    lastGpsUpdate: String,
    onChooseIcon: () -> Unit,
    onOpenAgent: () -> Unit = {},
    weatherBadge: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF14171E).copy(alpha = 0.95f), Color(0xFF090A0D).copy(alpha = 0.92f))
                )
            )
            .border(
                1.dp,
                Brush.linearGradient(
                    listOf(RoyalGold.copy(alpha = 0.65f), Color(0xFFB8860B).copy(alpha = 0.25f))
                ),
                RoundedCornerShape(22.dp)
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = RoyalGold)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text("ROYAL MAP PRO", color = RoyalGold, fontWeight = FontWeight.Black, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val subtitle = buildString {
                append("Forecast: ")
                append(forecast)
                append(" · GPS ")
                append(lastGpsUpdate)
                if (!weatherBadge.isNullOrBlank()) {
                    append(" · ")
                    append(weatherBadge)
                }
            }
            Text(subtitle, color = Color(0xFFF0EAD6).copy(alpha = 0.72f), fontSize = 11.sp, maxLines = 2)
        }
        IconButton(onClick = onChooseIcon, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Default.Palette, contentDescription = "Navigation icon", tint = RoyalGold)
        }
        IconButton(onClick = onCenter) {
            Icon(Icons.Default.MyLocation, contentDescription = "Center", tint = RoyalGold)
        }
        IconButton(
            onClick = onOpenAgent,
            modifier = Modifier
                .padding(start = 4.dp)
                .size(36.dp)
                .background(RoyalGold.copy(alpha = 0.20f), CircleShape)
                .border(1.dp, RoyalGold.copy(alpha = 0.85f), CircleShape)
        ) {
            Icon(
                Icons.Default.SmartToy,
                contentDescription = "AI Agent",
                tint = RoyalGold,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun RoyalMapTabs(selectedTab: RoyalMapTab, onTabSelected: (RoyalMapTab) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(RoyalMapTab.values().toList()) { tab ->
            val selected = tab == selectedTab
            val (label, icon) = when (tab) {
                RoyalMapTab.CONTROL -> Pair("Control", Icons.Default.Tune)
                RoyalMapTab.REMINDERS -> Pair("Reminders", Icons.Default.Notifications)
                RoyalMapTab.SAFE -> Pair("Safe Zones", Icons.Default.Shield)
                RoyalMapTab.HISTORY -> Pair("GPS History", Icons.Default.History)
            }
            val shape = RoundedCornerShape(18.dp)
            Box(
                modifier = Modifier
                    .height(36.dp)
                    .clip(shape)
                    .then(
                        if (!selected) {
                            Modifier
                                .background(MapPanel)
                                .border(1.dp, RoyalGold.copy(alpha = 0.35f), shape)
                        } else {
                            Modifier
                        }
                    )
                    .clickable { onTabSelected(tab) },
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Image(
                        painter = painterResource(id = R.drawable.btn_gold_style),
                        contentDescription = label,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.matchParentSize()
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) Color.Black else RoyalGold,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = label,
                        color = if (selected) Color.Black else Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun MapSignalLayerPanel(
    showCameras: Boolean,
    showPolice: Boolean,
    showSpeed: Boolean,
    showProtest: Boolean,
    showTheft: Boolean,
    showCyber: Boolean,
    onToggleCameras: () -> Unit,
    onTogglePolice: () -> Unit,
    onToggleSpeed: () -> Unit,
    onToggleProtest: () -> Unit,
    onToggleTheft: () -> Unit,
    onToggleCyber: () -> Unit
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            SignalLayerChip(
                label = "Cameras",
                iconRes = R.drawable.pin_surveillance_gold,
                color = MapCyan,
                selected = showCameras,
                onClick = onToggleCameras
            )
        }
        item {
            SignalLayerChip(
                label = "Police",
                iconRes = R.drawable.pin_police_gold,
                color = Color(0xFF4DA3FF),
                selected = showPolice,
                onClick = onTogglePolice
            )
        }
        item {
            SignalLayerChip(
                label = "Speed",
                iconRes = R.drawable.pin_speed_map,
                color = RoyalGold,
                selected = showSpeed,
                onClick = onToggleSpeed
            )
        }
        item {
            SignalLayerChip(
                label = "Protest",
                iconRes = R.drawable.pin_protest_gold,
                color = Color(0xFFFFA726),
                selected = showProtest,
                onClick = onToggleProtest
            )
        }
        item {
            SignalLayerChip(
                label = "Theft",
                iconRes = R.drawable.pin_thief_gold,
                color = Color(0xFFB27CFF),
                selected = showTheft,
                onClick = onToggleTheft
            )
        }
        item {
            SignalLayerChip(
                label = "Cyber",
                iconRes = R.drawable.pin_hacker_map,
                color = MapGreen,
                selected = showCyber,
                onClick = onToggleCyber
            )
        }
    }
}

@Composable
private fun SignalLayerChip(
    label: String,
    iconRes: Int,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .height(38.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) color.copy(alpha = 0.20f) else MapPanel)
            .border(1.dp, color.copy(alpha = if (selected) 0.80f else 0.30f), RoundedCornerShape(18.dp))
            .clickable { onClick() }
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = label,
            tint = Color.Unspecified,
            modifier = Modifier.size(22.dp)
        )
        Text(label, color = if (selected) Color.White else Color.White.copy(alpha = 0.58f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun RoyalMapControlPanel(
    trackingState: com.royalshield.app.features.trackingshield.data.TrackingUiState,
    onLive: () -> Unit,
    isFollowing: Boolean,
    onChooseIcon: () -> Unit,
    onFollow: () -> Unit,
    onHistory: () -> Unit,
    isReplaying: Boolean,
    onTripReplay: () -> Unit,
    onZones: () -> Unit,
    onPanel: () -> Unit,
    onGpsMode: (GpsMode) -> Unit,
    onRefresh: () -> Unit,
    is3D: Boolean,
    onToggle3D: () -> Unit,
    onMapLayers: () -> Unit,
) {
    RoyalMapSheet {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            ControlAction("Live", Icons.Default.Radar, !isFollowing && trackingState.mode == TrackingMode.LIVE, Modifier.weight(1f), onLive)
            ControlAction("NAVIGATE", Icons.Default.Navigation, isFollowing, Modifier.weight(1f), onFollow)
            ControlAction("Icon", Icons.Default.Palette, false, Modifier.weight(1f), onChooseIcon)
            ControlAction("History", Icons.Default.Timeline, trackingState.mode == TrackingMode.HISTORY, Modifier.weight(1f), onHistory)
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            ControlAction("Zones", Icons.Default.Shield, false, Modifier.weight(1f), onZones)
            ControlAction("Trip 3D", Icons.Default.Route, isReplaying, Modifier.weight(1f), onTripReplay)
            ControlAction("Panel", Icons.Default.Tune, false, Modifier.weight(1f), onPanel)
            ControlAction("Refresh", Icons.Default.Refresh, false, Modifier.weight(1f), onRefresh)
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            ControlAction(
                label = stringResource(R.string.royal_map_layers),
                icon = Icons.Default.Layers,
                active = false,
                modifier = Modifier.weight(1f),
                onClick = onMapLayers
            )
            ControlAction(
                label = if (is3D) "2D View" else "3D View",
                icon = Icons.Default.Layers,
                active = is3D,
                modifier = Modifier.weight(1f),
                onClick = onToggle3D
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Column {
                Text("GPS polling", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(trackingState.child?.name ?: "Personal tracking mode", color = Color.White.copy(alpha = 0.58f), fontSize = 11.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(GpsMode.HIGH_ACCURACY, GpsMode.BALANCED, GpsMode.BATTERY_SAVER).forEach { mode ->
                    Text(
                        text = when (mode) {
                            GpsMode.HIGH_ACCURACY -> "High"
                            GpsMode.BALANCED -> "Bal"
                            GpsMode.BATTERY_SAVER -> "Eco"
                        },
                        color = Color.Black,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(RoyalGold)
                            .clickable { onGpsMode(mode) }
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ReminderPanel(reminders: List<MapReminder>, onAdd: () -> Unit, onDirections: (MapReminder) -> Unit) {
    RoyalMapSheet {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("Direction reminders", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
            TextButton(onClick = onAdd) { Text("ADD", color = RoyalGold, fontWeight = FontWeight.Bold) }
        }
        Text("Saved for this session only", color = Color.LightGray, fontSize = 12.sp)
        Column(Modifier.heightIn(max = 168.dp).verticalScroll(rememberScrollState())) {
        reminders.asReversed().forEach { reminder ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .clickable { onDirections(reminder) }
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.NotificationsActive, null, tint = if (reminder.isActive) MapGreen else Color.Gray)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(reminder.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text(reminder.address, color = Color.White.copy(alpha = 0.56f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.Default.Directions, null, tint = RoyalGold, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.height(7.dp))
        }
        }
    }
}

@Composable
private fun SafeRecommendationsPanel(currentLocation: LatLng?, reminders: List<MapReminder>, hotspotCount: Int) {
    val recommendation = when {
        currentLocation == null -> "Enable GPS to calculate the nearest safer area."
        hotspotCount > 2 -> "High-risk forecast nearby. Prefer saved places and avoid lingering in unknown sectors."
        reminders.any { it.isActive } -> "Your active reminders include trusted places. Use them as safe arrival anchors."
        else -> "Area looks calm. Add Home, Work, or School as trusted safe zones."
    }
    RoyalMapSheet {
        Text("AI safe-zone recommendations", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(8.dp))
        Text(recommendation, color = Color.White.copy(alpha = 0.74f), fontSize = 12.sp, lineHeight = 17.sp)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RecommendationChip("Safer route", MapGreen)
            RecommendationChip("Trusted place", RoyalGold)
            RecommendationChip("Risk forecast", MapRed)
        }
    }
}

@Composable
private fun GpsHistoryPanel(timeline: List<PreferencesManager.VisitedPlace>, onClear: () -> Unit) {
    RoyalMapSheet {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("GPS history", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
            TextButton(onClick = onClear) { Text("CLEAR", color = MapRed, fontWeight = FontWeight.Bold) }
        }
        LazyColumn(modifier = Modifier.heightIn(max = 180.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            if (timeline.isEmpty()) {
                item { Text("No GPS history recorded yet.", color = Color.White.copy(alpha = 0.62f), fontSize = 12.sp) }
            } else {
                items(timeline.take(8)) { place ->
                    Text(
                        text = "${place.dateTime}  ${place.address}",
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.055f))
                            .padding(9.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun RoyalMapSheet(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF14171E).copy(alpha = 0.95f), Color(0xFF090A0D).copy(alpha = 0.92f))
                )
            )
            .border(
                1.dp,
                Brush.linearGradient(
                    listOf(RoyalGold.copy(alpha = 0.50f), Color(0xFFB8860B).copy(alpha = 0.20f))
                ),
                RoundedCornerShape(22.dp)
            )
            .padding(14.dp),
        content = content
    )
}

@Composable
private fun ControlAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .height(58.dp)
            .clip(shape)
            .then(
                if (!active) {
                    Modifier
                        .background(Brush.linearGradient(listOf(Color(0xFF16181F), Color(0xFF0D0E12))))
                        .border(1.dp, RoyalGold.copy(alpha = 0.35f), shape)
                } else {
                    Modifier
                }
            )
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (active) {
            Image(
                painter = painterResource(id = R.drawable.btn_gold_style),
                contentDescription = label,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, null, tint = if (active) Color.Black else RoyalGold, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.height(2.dp))
            Text(label, color = if (active) Color.Black else Color(0xFFF0EAD6), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun RecommendationChip(label: String, color: Color) {
    Text(
        text = label,
        color = color,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(color.copy(alpha = 0.11f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .padding(horizontal = 9.dp, vertical = 6.dp)
    )
}

@Composable
private fun AddReminderDialog(pin: LatLng?, onDismiss: () -> Unit, onSave: (String, String, LatLng) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var resolving by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF101010),
        title = { Text("Add direction reminder", color = RoyalGold, fontWeight = FontWeight.Black) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                if (pin == null) {
                    OutlinedTextField(value = address, enabled = !resolving,
                        onValueChange = { address = it.take(300); failure = null },
                        label = { Text("Destination address") }, singleLine = true)
                } else Text("Selected map pin", color = Color.White)
                Text("Save for this session and pin directly on Royal Map.", color = Color.LightGray, fontSize = 12.sp)
                failure?.let { Text(it, color = Color(0xFFFFABA5)) }
            }
        },
        confirmButton = {
            TextButton(enabled = !resolving && (pin != null || address.isNotBlank()), onClick = {
                resolving = true
                scope.launch {
                    val target = pin ?: try {
                        findRoyalMapAddresses(context, address.trim(), 1).firstOrNull()?.position
                    } catch (_: IOException) {
                        null
                    } catch (_: IllegalArgumentException) {
                        null
                    }
                    resolving = false
                    if (target == null) failure = "Could not locate this address. Include city and country, or long-press the map."
                    else onSave(name.ifBlank { "Destination" }, address.ifBlank { "Selected pin" }, target)
                }
            }) {
                Text(if (resolving) "LOCATING…" else if (failure != null) "RETRY" else "SAVE ON MAP", color = RoyalGold, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("CANCEL", color = Color.Gray) }
        }
    )
}

private fun forecastSummary(hotspots: List<com.royalshield.app.features.riskprediction.data.remote.Hotspot>): String {
    val high = hotspots.count { it.riskLevel.uppercase() in listOf("HIGH", "CRITICAL") }
    return when {
        high >= 3 -> "High risk nearby"
        high > 0 -> "Watch zones"
        hotspots.isNotEmpty() -> "Stable"
        else -> "Learning"
    }
}

// openDirections removed: navigation is now fully native via camera animation in RoyalMapScreen.
// The reminder destinations are handled by riskVm.setDestination() + cameraPositionState.animate().

private fun distanceMeters(a: LatLng, b: LatLng): Double {
    val radius = 6371000.0
    val dLat = Math.toRadians(b.latitude - a.latitude)
    val dLon = Math.toRadians(b.longitude - a.longitude)
    val lat1 = Math.toRadians(a.latitude)
    val lat2 = Math.toRadians(b.latitude)
    val h = sin(dLat / 2).pow(2.0) + cos(lat1) * cos(lat2) * sin(dLon / 2).pow(2.0)
    return 2 * radius * asin(sqrt(h))
}

private fun resolveAddress(context: android.content.Context, latLng: LatLng): String? {
    return runCatching {
        @Suppress("DEPRECATION")
        Geocoder(context, Locale.getDefault())
            .getFromLocation(latLng.latitude, latLng.longitude, 1)
            ?.firstOrNull()
            ?.getAddressLine(0)
    }.getOrNull()
}

private fun bitmapDescriptorFromDrawable(
    context: android.content.Context,
    resId: Int,
    sizeDp: Int
): com.google.android.gms.maps.model.BitmapDescriptor? {
    val drawable = ContextCompat.getDrawable(context, resId) ?: return null
    val density = context.resources.displayMetrics.density
    val sizePx = (sizeDp * density).roundToInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, canvas.width, canvas.height)
    drawable.draw(canvas)
    return BitmapDescriptorFactory.fromBitmap(bitmap)
}


// Widen the visible road progressively up to highway speed (meters per second).
internal fun navigationZoom(speed: Float): Float =
    19.5f - (speed.takeIf { it.isFinite() } ?: 0f).coerceIn(0f, 30f) / 12f
