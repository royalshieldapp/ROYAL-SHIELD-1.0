package com.royalshield.app.features.riskprediction.ui

import com.google.android.gms.maps.model.LatLng
import com.royalshield.app.features.riskprediction.data.models.MapHorizonMode
import com.royalshield.app.features.riskprediction.data.models.NormalizedHotspot
import com.royalshield.app.features.riskprediction.data.models.RouteComparison
import com.royalshield.app.features.riskprediction.data.models.RiskMapStatus
import com.royalshield.app.features.riskprediction.data.models.isRenderableOnMap
import com.royalshield.app.features.riskprediction.data.remote.Hotspot
import com.royalshield.app.features.riskprediction.data.remote.HotspotCenter
import com.royalshield.app.features.riskprediction.data.remote.BoundingBox
import com.royalshield.app.features.riskprediction.data.remote.RiskMapMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RiskMapTruthfulnessTest {
    @Test
    fun onlyFiniteInRangeHotspotCoordinatesAreRenderable() {
        assertTrue(NormalizedHotspot(latitude = 4.6097, longitude = -74.0817).isRenderableOnMap())
        assertFalse(NormalizedHotspot(latitude = Double.NaN, longitude = -74.0817).isRenderableOnMap())
        assertFalse(NormalizedHotspot(latitude = 91.0, longitude = -74.0817).isRenderableOnMap())
    }

    @Test
    fun providerFailureClearsUnverifiedHotspots() {
        val stale = Hotspot(
            hotspotId = 1,
            center = HotspotCenter(25.76, -80.19),
            h3Cell = "old",
            radiusMeters = 100.0,
            eventCount = 4,
            eventTypes = emptyMap(),
            severities = emptyMap(),
            riskScore = 0.8,
            riskLevel = "HIGH",
        )

        val state = unavailableRiskMapState(RiskMapUiState(hotspots = listOf(stale)), "STATUS_UNREACHABLE")

        assertTrue(state.hotspots.isEmpty())
        assertTrue(state.riskZones.isEmpty())
        assertEquals("STATUS_UNREACHABLE", state.error)
        assertEquals(0L, state.lastUpdate)
    }

    @Test
    fun providerFailureClearsPreviouslyCalculatedRouteRisk() {
        val staleRoute = RouteComparison(
            routeId = "stale-route",
            name = "Stale route",
            waypoints = emptyList(),
            durationMinutes = 4,
            distanceMiles = 1.0,
            riskScore = 25.0,
            isRecommendedSafe = true,
        )

        val state = unavailableRiskMapState(
            RiskMapUiState(
                routeOptions = listOf(staleRoute),
                selectedRoute = staleRoute,
            ),
            "FORECAST_UNAVAILABLE",
        )

        assertTrue(state.routeOptions.isEmpty())
        assertEquals(null, state.selectedRoute)
        assertEquals(null, state.activeNavigationStep)
        assertEquals("FORECAST_UNAVAILABLE", state.navigationAlert)
    }

    @Test
    fun hotspotFailureClearsStaleHotspotsWithoutClearingRiskZones() {
        val stale = Hotspot(
            hotspotId = 1,
            center = HotspotCenter(25.76, -80.19),
            h3Cell = "old",
            radiusMeters = 100.0,
            eventCount = 4,
            eventTypes = emptyMap(),
            severities = emptyMap(),
            riskScore = 0.8,
            riskLevel = "HIGH",
        )

        val state = hotspotDataUnavailableState(
            RiskMapUiState(hotspots = listOf(stale), normalizedHotspots = listOf(NormalizedHotspot())),
            "HOTSPOT_DATA_NOT_VERIFIED",
        )

        assertTrue(state.hotspots.isEmpty())
        assertTrue(state.normalizedHotspots.isEmpty())
        assertEquals("HOTSPOT_DATA_NOT_VERIFIED", state.error)
        assertEquals(RiskMapStatus.BACKEND_ERROR, state.mapStatus)
    }

    @Test
    fun unverifiedForecastMapDoesNotProduceRouteRisk() {
        val viewModel = RiskMapViewModel()

        viewModel.calculateSafeRoutes(
            origin = LatLng(25.7617, -80.1918),
            destination = LatLng(25.7800, -80.2100),
        )

        val state = viewModel.uiState.value
        assertTrue("Unverified map data must not create a numeric route score", state.routeOptions.isEmpty())
        assertEquals("FORECAST_UNAVAILABLE", state.navigationAlert)
    }

    @Test
    fun unavailableThirtyMinuteHorizonDoesNotClaimAnActiveModel() {
        val viewModel = RiskMapViewModel()

        viewModel.setHorizonMode(MapHorizonMode.MIN_30)

        val notice = viewModel.uiState.value.forecastNotice.orEmpty()
        assertTrue("The UI must disclose unavailable forecast data", notice.contains("unavailable", ignoreCase = true))
        assertFalse("The UI must not claim an active model without backend evidence", notice.contains("active", ignoreCase = true))
    }

    @Test
    fun degradedForecastEvidenceDisclosesFreshnessHorizonAndModel() {
        val metadata = RiskMapMetadata(
            bbox = BoundingBox(25.70, -80.30, 25.80, -80.10),
            resolution = 9,
            zoneCount = 1,
            generatedAt = "2026-10-20T06:20:56Z",
            status = "DEGRADED",
            dataFreshness = "2025-12-15",
            sources = listOf("Miami-Dade Sheriff Office Internal Affairs"),
            modelVersion = "forecast-20260918T035254Z",
        )

        val notice = forecastEvidenceNotice(metadata, horizonDays = 7)

        assertTrue(notice.contains("DEGRADED"))
        assertTrue(notice.contains("2025-12-15"))
        assertTrue(notice.contains("7-day"))
        assertTrue(notice.contains("forecast-20260918T035254Z"))
    }
}
