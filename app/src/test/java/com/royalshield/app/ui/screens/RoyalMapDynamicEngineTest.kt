package com.royalshield.app.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoyalMapDynamicEngineTest {

    @Test
    fun zoomBandsMatchLocalRegionalContinentalAndGlobalHierarchy() {
        assertEquals(RoyalMapZoomBand.LOCAL, resolveZoomBand(16f))
        assertEquals(RoyalMapZoomBand.REGIONAL, resolveZoomBand(11f))
        assertEquals(RoyalMapZoomBand.CONTINENTAL, resolveZoomBand(7f))
        assertEquals(RoyalMapZoomBand.GLOBAL, resolveZoomBand(2f))
    }

    @Test
    fun maxTiltFlattensProgressivelyWhenZoomingOut() {
        assertEquals(65f, maxAllowedTiltForZoom(16f), 0.01f)
        assertTrue(maxAllowedTiltForZoom(12f) < maxAllowedTiltForZoom(16f))
        assertTrue(maxAllowedTiltForZoom(8f) < maxAllowedTiltForZoom(12f))
        assertEquals(0f, maxAllowedTiltForZoom(4f), 0.01f)
        assertEquals(20f, clampTiltForZoom(55f, 10f), 0.01f)
    }

    @Test
    fun lodHidesDetailedMarkersAndHardStrokesWhenZoomedOut() {
        assertTrue(shouldShowDetailedMarkers(14f))
        assertFalse(shouldShowDetailedMarkers(9f))
        assertTrue(shouldShowZonePolygons(12f))
        assertFalse(shouldShowZonePolygons(7f))
        assertEquals(0f, riskPolygonStrokeAlphaForZoom(8f, selected = false), 0.01f)
        assertTrue(riskPolygonStrokeAlphaForZoom(15f, selected = false) > 0f)
    }

    @Test
    fun clusteringGroupsNearbyPointsAtRegionalZoomAndSeparatesAtLocalZoom() {
        val points = listOf(
            Pair(25.7617, -80.1918),
            Pair(25.7625, -80.1922),
            Pair(25.9500, -80.1400),
        )
        val local = clusterByZoom(points, zoom = 15f, lat = { it.first }, lng = { it.second })
        assertEquals(3, local.size)

        val regional = clusterByZoom(points, zoom = 9f, lat = { it.first }, lng = { it.second })
        assertEquals(2, regional.size)
        assertTrue(regional.any { it.count == 2 })
    }

    @Test
    fun wmoWeatherMappingAndStalenessFailClosed() {
        assertEquals(WeatherCondition.RAIN, mapWmoWeatherCode(61, precipitationMm = 1.2))
        assertEquals(WeatherCondition.SNOW, mapWmoWeatherCode(73))
        assertEquals(WeatherCondition.FOG, mapWmoWeatherCode(45))
        assertEquals(WeatherCondition.STORM, mapWmoWeatherCode(95, precipitationMm = 3.0))
        assertEquals(WeatherCondition.CLOUDY, mapWmoWeatherCode(0, cloudCoverPct = 80.0))
        assertEquals(WeatherCondition.CLEAR, mapWmoWeatherCode(0, cloudCoverPct = 10.0))

        val now = 1_000_000_000L
        val stale = WeatherState.Live(
            condition = WeatherCondition.RAIN,
            intensity = 0.6f,
            cloudCover = 0.8f,
            windSpeedKmh = 12f,
            windDirectionDeg = 180f,
            isDay = true,
            temperatureC = 25.0,
            observedAtMs = now - WEATHER_MAX_AGE_MS - 1L,
        )
        assertFalse(stale.isFresh(now))
        assertNull(formatWeatherBadge(WeatherState.Unavailable))
    }
}
