package com.royalshield.app.features.riskprediction.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.maps.model.LatLng
import com.royalshield.app.features.riskprediction.data.models.*
import com.royalshield.app.features.riskprediction.data.remote.Hotspot
import com.royalshield.app.features.riskprediction.data.remote.RiskFeature
import com.royalshield.app.features.riskprediction.data.remote.RiskMapMetadata
import com.royalshield.app.features.riskprediction.data.remote.ZoneDetailsResponse
import com.royalshield.app.features.riskprediction.data.repository.RiskPredictionRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

fun unavailableRiskMapState(current: RiskMapUiState, reason: String): RiskMapUiState =
    current.copy(
        riskZones = emptyList(),
        normalizedRiskZones = emptyList(),
        hotspots = emptyList(),
        normalizedHotspots = emptyList(),
        selectedZone = null,
        selectedNormalizedZone = null,
        routeOptions = emptyList(),
        selectedRoute = null,
        activeNavigationStep = null,
        navigationAlert = reason,
        isLoading = false,
        error = reason,
        mapStatus = RiskMapStatus.BACKEND_ERROR,
        lastUpdate = 0L,
        forecastStatus = "UNAVAILABLE",
        forecastDataFreshness = null,
        forecastModelVersion = null,
        forecastSources = emptyList(),
        forecastNotice = "Forecast unavailable: verified model or data evidence is missing.",
    )

fun forecastEvidenceNotice(metadata: RiskMapMetadata, horizonDays: Int): String =
    buildString {
        append(metadata.status ?: "UNVERIFIED")
        append(" · data through ")
        append(metadata.dataFreshness ?: "unknown")
        append(" · ")
        append(horizonDays)
        append("-day horizon · model ")
        append(metadata.modelVersion ?: "unverified")
    }

fun hotspotDataUnavailableState(current: RiskMapUiState, reason: String): RiskMapUiState =
    current.copy(
        hotspots = emptyList(),
        normalizedHotspots = emptyList(),
        isLoading = false,
        error = reason,
        mapStatus = RiskMapStatus.BACKEND_ERROR,
        lastUpdate = 0L,
    )

fun unavailableRouteForecastState(current: RiskMapUiState, reason: String): RiskMapUiState =
    current.copy(
        routeOptions = emptyList(),
        selectedRoute = null,
        activeNavigationStep = null,
        isNavigating = false,
        navigationAlert = reason,
    )

class RiskMapViewModel : ViewModel() {
    private val repository = RiskPredictionRepository()
    private val _uiState = MutableStateFlow(RiskMapUiState())
    val uiState: StateFlow<RiskMapUiState> = _uiState.asStateFlow()

    fun loadRiskMap(minLat: Double, minLng: Double, maxLat: Double, maxLng: Double) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null, mapStatus = RiskMapStatus.LOADING)

            // Load raw GeoJSON features
            repository.getRiskMap(minLat, minLng, maxLat, maxLng)
                .onSuccess { response ->
                    _uiState.value = _uiState.value.copy(
                        riskZones = response.features,
                        isLoading = false,
                        mapStatus = if (response.features.isEmpty()) RiskMapStatus.EMPTY else RiskMapStatus.LOADED,
                        lastUpdate = System.currentTimeMillis(),
                        forecastStatus = response.metadata.status,
                        forecastDataFreshness = response.metadata.dataFreshness,
                        forecastModelVersion = response.metadata.modelVersion,
                        forecastSources = response.metadata.sources,
                        forecastNotice = forecastEvidenceNotice(response.metadata, horizonDays = 7),
                    )
                }
                .onFailure { error ->
                    Log.e(TAG, "Risk map data unavailable", error)
                    _uiState.value = unavailableRiskMapState(
                        _uiState.value,
                        error.message ?: "RISK_MAP_DATA_NOT_VERIFIED",
                    )
                }

            // Also load normalized risk zones
            repository.getNormalizedRiskZones(minLat, minLng, maxLat, maxLng)
                .onSuccess { zones ->
                    _uiState.value = _uiState.value.copy(
                        normalizedRiskZones = zones,
                        mapStatus = if (zones.isEmpty() && _uiState.value.riskZones.isEmpty()) RiskMapStatus.EMPTY else RiskMapStatus.LOADED
                    )
                }
        }
    }

    fun loadHotspots(
        minLat: Double? = null,
        minLng: Double? = null,
        maxLat: Double? = null,
        maxLng: Double? = null,
    ) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                error = null,
                mapStatus = RiskMapStatus.LOADING,
            )
            repository.getHotspots(minLat, minLng, maxLat, maxLng)
                .onSuccess { response ->
                    _uiState.value = _uiState.value.copy(
                        hotspots = response.hotspots,
                        error = null,
                    )
                }
                .onFailure { error ->
                    Log.e(TAG, "Hotspot data unavailable", error)
                    _uiState.value = hotspotDataUnavailableState(
                        _uiState.value,
                        error.message ?: "HOTSPOT_DATA_NOT_VERIFIED",
                    )
                }

            repository.getNormalizedHotspots(minLat, minLng, maxLat, maxLng)
                .onSuccess { hotspots ->
                    _uiState.value = _uiState.value.copy(
                        normalizedHotspots = hotspots,
                        isLoading = false,
                        mapStatus = if (hotspots.isEmpty() && _uiState.value.hotspots.isEmpty()) {
                            RiskMapStatus.EMPTY
                        } else {
                            RiskMapStatus.LOADED
                        },
                        lastUpdate = System.currentTimeMillis(),
                    )
                }
                .onFailure { error ->
                    Log.e(TAG, "Normalized hotspot data unavailable", error)
                    _uiState.value = hotspotDataUnavailableState(
                        _uiState.value,
                        error.message ?: "HOTSPOT_DATA_NOT_VERIFIED",
                    )
                }
        }
    }

    fun setHorizonMode(mode: MapHorizonMode) {
        _uiState.value = _uiState.value.copy(horizonMode = mode)
        if (mode == MapHorizonMode.MIN_30) {
            _uiState.value = _uiState.value.copy(
                forecastNotice = "30-minute forecast unavailable: backend data has not verified this horizon.",
            )
        } else {
            val state = _uiState.value
            _uiState.value = state.copy(
                forecastNotice = if (state.forecastStatus == null) {
                    null
                } else {
                    buildString {
                        append(state.forecastStatus)
                        append(" · data through ")
                        append(state.forecastDataFreshness ?: "unknown")
                        append(" · 7-day horizon · model ")
                        append(state.forecastModelVersion ?: "unverified")
                    }
                },
            )
        }
    }

    fun toggleHeatmap() {
        _uiState.value = _uiState.value.copy(showHeatmap = !_uiState.value.showHeatmap)
    }

    fun toggleHotspots() {
        _uiState.value = _uiState.value.copy(showHotspots = !_uiState.value.showHotspots)
    }

    suspend fun explainZone(h3Cell: String) = repository.explainPrediction(h3Cell)

    fun selectZone(h3Cell: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, selectedZone = null)

            // Find corresponding normalized zone if available
            val normZone = _uiState.value.normalizedRiskZones.find { it.h3Cell == h3Cell }
            _uiState.value = _uiState.value.copy(selectedNormalizedZone = normZone)

            repository.getZoneDetails(h3Cell)
                .onSuccess { details ->
                    _uiState.value = _uiState.value.copy(
                        selectedZone = details,
                        isLoading = false,
                        error = null,
                    )
                }
                .onFailure { error ->
                    Log.e(TAG, "Zone details unavailable", error)
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = "ZONE_DETAILS_NOT_VERIFIED",
                    )
                }
        }
    }

    fun selectNormalizedZone(zone: NormalizedRiskZone) {
        _uiState.value = _uiState.value.copy(selectedNormalizedZone = zone)
        selectZone(zone.h3Cell)
    }

    fun onMapClick(lat: Double, lng: Double) {
        // Try normalized risk zones first
        val clickedNorm = _uiState.value.normalizedRiskZones.find { zone ->
            if (zone.polygon.isEmpty()) return@find false
            val polyCoords = zone.polygon.map { listOf(it.longitude, it.latitude) }
            isPointInPolygon(lat, lng, polyCoords)
        }

        if (clickedNorm != null) {
            selectNormalizedZone(clickedNorm)
            return
        }

        val clickedZone = _uiState.value.riskZones.find { zone ->
            if (zone.geometry.type != "Polygon") return@find false
            val polygon = zone.geometry.coordinates.firstOrNull() ?: return@find false
            isPointInPolygon(lat, lng, polygon)
        }
        clickedZone?.let { selectZone(it.properties.h3Cell) } ?: clearSelection()
    }

    private fun isPointInPolygon(lat: Double, lng: Double, polygon: List<List<Double>>): Boolean {
        var inside = false
        var previous = polygon.size - 1
        for (current in polygon.indices) {
            val first = polygon[current]
            val second = polygon[previous]
            if (first.size < 2 || second.size < 2) continue
            val crosses = (first[1] > lat) != (second[1] > lat) &&
                lng < (second[0] - first[0]) * (lat - first[1]) /
                (second[1] - first[1]) + first[0]
            if (crosses) inside = !inside
            previous = current
        }
        return inside
    }

    fun clearSelection() {
        _uiState.value = _uiState.value.copy(selectedZone = null, selectedNormalizedZone = null)
    }

    fun setTravelMode(mode: TravelMode) {
        _uiState.value = _uiState.value.copy(travelMode = mode)
        val userLoc = _uiState.value.userLatLng
        val dest = _uiState.value.destinationLatLng
        if (userLoc != null && dest != null) {
            calculateSafeRoutes(userLoc, dest)
        }
    }

    fun setForecastHorizon(horizon: ForecastHorizon) {
        _uiState.value = _uiState.value.copy(forecastHorizon = horizon)
        // If user is currently looking at routes, recalculate with horizon forecast
        val userLoc = _uiState.value.userLatLng
        val dest = _uiState.value.destinationLatLng
        if (userLoc != null && dest != null) {
            calculateSafeRoutes(userLoc, dest)
        }
    }

    fun setUserLocation(latLng: LatLng) {
        _uiState.value = _uiState.value.copy(userLatLng = latLng)
    }

    fun setDestination(latLng: LatLng, queryName: String = "Selected Point") {
        _uiState.value = _uiState.value.copy(destinationLatLng = latLng, destinationQuery = queryName)
        val userLoc = _uiState.value.userLatLng
        if (userLoc == null) {
            _uiState.value = unavailableRouteForecastState(
                _uiState.value,
                "USER_LOCATION_UNAVAILABLE",
            )
            return
        }
        calculateSafeRoutes(userLoc, latLng)
    }

    fun calculateSafeRoutes(origin: LatLng, destination: LatLng) {
        val state = _uiState.value
        val futureHorizonRequested = state.horizonMode != MapHorizonMode.NOW ||
            state.forecastHorizon != ForecastHorizon.NOW
        if (state.mapStatus != RiskMapStatus.LOADED ||
            state.normalizedRiskZones.isEmpty() ||
            futureHorizonRequested
        ) {
            _uiState.value = unavailableRouteForecastState(
                state,
                if (futureHorizonRequested) "FORECAST_HORIZON_UNAVAILABLE" else "FORECAST_UNAVAILABLE",
            )
            return
        }

        val mode = state.travelMode
        val zones = state.normalizedRiskZones

        // Generate primary direct path and alternative detour path
        val directRoutePoints = generateRoutePoints(origin, destination, detourFactor = 0.0)
        val detourRoutePoints = generateRoutePoints(origin, destination, detourFactor = 0.005)

        val directScore = evaluateRouteRisk(directRoutePoints, zones, mode)
        val detourScore = evaluateRouteRisk(detourRoutePoints, zones, mode)
        if (directScore == null || detourScore == null) {
            _uiState.value = unavailableRouteForecastState(
                state,
                "ROUTE_RISK_COVERAGE_UNAVAILABLE",
            )
            return
        }

        val directDistanceMiles = calculateRouteDistanceMiles(directRoutePoints)
        val detourDistanceMiles = calculateRouteDistanceMiles(detourRoutePoints)

        val speed = mode.speedKmh * 0.621371 // mph
        val directDurationMinutes = ((directDistanceMiles / speed) * 60).toInt().coerceAtLeast(1)
        val detourDurationMinutes = ((detourDistanceMiles / speed) * 60).toInt().coerceAtLeast(1)

        val routeA: RouteComparison
        val routeB: RouteComparison

        if (detourScore < directScore) {
            val reduction = ((directScore - detourScore) / directScore * 100.0).coerceIn(0.0, 100.0)
            val extraMin = (detourDurationMinutes - directDurationMinutes).coerceAtLeast(0)
            val extraMi = (detourDistanceMiles - directDistanceMiles).coerceAtLeast(0.0)

            routeA = RouteComparison(
                routeId = "route_fastest",
                name = "Direct Route",
                waypoints = directRoutePoints,
                durationMinutes = directDurationMinutes,
                distanceMiles = (directDistanceMiles * 10).toInt() / 10.0,
                riskScore = (directScore * 10).toInt() / 10.0,
                isRecommendedSafe = false
            )
            routeB = RouteComparison(
                routeId = "route_safer",
                name = "Safer Route",
                waypoints = detourRoutePoints,
                durationMinutes = detourDurationMinutes,
                distanceMiles = (detourDistanceMiles * 10).toInt() / 10.0,
                riskScore = (detourScore * 10).toInt() / 10.0,
                isRecommendedSafe = true,
                riskReductionPercent = (reduction * 10).toInt() / 10.0,
                extraMinutes = extraMin,
                extraMiles = (extraMi * 10).toInt() / 10.0
            )
        } else {
            routeA = RouteComparison(
                routeId = "route_fastest",
                name = "Direct Route",
                waypoints = directRoutePoints,
                durationMinutes = directDurationMinutes,
                distanceMiles = (directDistanceMiles * 10).toInt() / 10.0,
                riskScore = (directScore * 10).toInt() / 10.0,
                isRecommendedSafe = true
            )
            routeB = RouteComparison(
                routeId = "route_alt",
                name = "Alternative Route",
                waypoints = detourRoutePoints,
                durationMinutes = detourDurationMinutes,
                distanceMiles = (detourDistanceMiles * 10).toInt() / 10.0,
                riskScore = (detourScore * 10).toInt() / 10.0,
                isRecommendedSafe = false
            )
        }

        val options = listOf(routeA, routeB)
        val selected = options.find { it.isRecommendedSafe } ?: routeA
        _uiState.value = _uiState.value.copy(
            routeOptions = options,
            selectedRoute = selected,
            activeNavigationStep = NavigationStepInstruction(
                instruction = "Head towards destination via ${selected.name}",
                distanceMeters = selected.distanceMiles * 1609.34,
                streetName = "Main Way",
                riskScoreAtStep = selected.riskScore
            )
        )
    }

    fun selectRoute(route: RouteComparison) {
        _uiState.value = _uiState.value.copy(
            selectedRoute = route,
            activeNavigationStep = NavigationStepInstruction(
                instruction = "Proceed on ${route.name}",
                distanceMeters = route.distanceMiles * 1609.34,
                streetName = "Route Path",
                riskScoreAtStep = route.riskScore
            )
        )
    }

    fun startNavigation() {
        _uiState.value = _uiState.value.copy(isNavigating = true)
    }

    fun stopNavigation() {
        _uiState.value = _uiState.value.copy(isNavigating = false)
    }

    private fun generateRoutePoints(origin: LatLng, destination: LatLng, detourFactor: Double): List<LatLng> {
        val points = mutableListOf<LatLng>()
        val steps = 8
        for (i in 0..steps) {
            val fraction = i.toDouble() / steps
            val lat = origin.latitude + (destination.latitude - origin.latitude) * fraction
            val lng = origin.longitude + (destination.longitude - origin.longitude) * fraction
            // Apply slight geographic arc for alternative path
            val arc = Math.sin(fraction * Math.PI) * detourFactor
            points.add(LatLng(lat + arc, lng - arc))
        }
        return points
    }

    private fun evaluateRouteRisk(
        points: List<LatLng>,
        zones: List<NormalizedRiskZone>,
        mode: TravelMode,
    ): Double? {
        if (points.isEmpty() || zones.isEmpty()) return null
        var totalRisk = 0.0
        points.forEach { point ->
            val matchingZone = zones.find { zone ->
                if (zone.polygon.isNotEmpty()) {
                    isPointInPolygon(point.latitude, point.longitude, zone.polygon.map { listOf(it.longitude, it.latitude) })
                } else {
                    val dLat = point.latitude - zone.latitude
                    val dLng = point.longitude - zone.longitude
                    (dLat * dLat + dLng * dLng) < 0.0001
                }
            } ?: return null
            if (!matchingZone.riskScore.isFinite() || matchingZone.riskScore !in 0.0..100.0) {
                return null
            }
            totalRisk += matchingZone.riskScore
        }
        val avgRisk = (totalRisk / points.size) * mode.riskWeight
        return avgRisk.takeIf { it.isFinite() && it in 0.0..100.0 }
    }

    private fun calculateRouteDistanceMiles(points: List<LatLng>): Double {
        var totalMeters = 0.0
        for (i in 0 until points.size - 1) {
            val p1 = points[i]
            val p2 = points[i + 1]
            val results = FloatArray(1)
            android.location.Location.distanceBetween(p1.latitude, p1.longitude, p2.latitude, p2.longitude, results)
            totalMeters += results[0]
        }
        return (totalMeters / 1609.34).coerceAtLeast(0.1)
    }

    private companion object {
        const val TAG = "RiskMapViewModel"
    }
}

data class RiskMapUiState(
    val riskZones: List<RiskFeature> = emptyList(),
    val normalizedRiskZones: List<NormalizedRiskZone> = emptyList(),
    val hotspots: List<Hotspot> = emptyList(),
    val normalizedHotspots: List<NormalizedHotspot> = emptyList(),
    val selectedZone: ZoneDetailsResponse? = null,
    val selectedNormalizedZone: NormalizedRiskZone? = null,
    val horizonMode: MapHorizonMode = MapHorizonMode.NOW,
    val forecastHorizon: ForecastHorizon = ForecastHorizon.NOW,
    val travelMode: TravelMode = TravelMode.WALK,
    val mapStatus: RiskMapStatus = RiskMapStatus.LOADING,
    val forecastNotice: String? = null,
    val forecastStatus: String? = null,
    val forecastDataFreshness: String? = null,
    val forecastModelVersion: String? = null,
    val forecastSources: List<String> = emptyList(),
    val showHeatmap: Boolean = true,
    val showPolygons: Boolean = true,
    val showHotspots: Boolean = true,
    val isLoading: Boolean = false,
    val error: String? = null,
    val lastUpdate: Long = 0L,
    val routeOptions: List<RouteComparison> = emptyList(),
    val selectedRoute: RouteComparison? = null,
    val isNavigating: Boolean = false,
    val activeNavigationStep: NavigationStepInstruction? = null,
    val navigationAlert: String? = null,
    val destinationQuery: String = "",
    val destinationLatLng: LatLng? = null,
    val userLatLng: LatLng? = null
)
