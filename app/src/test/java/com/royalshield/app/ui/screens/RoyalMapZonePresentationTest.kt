package com.royalshield.app.ui.screens

import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.SphericalUtil
import com.royalshield.app.features.riskprediction.data.models.RiskLevel
import com.royalshield.app.features.trackingshield.data.RiskZone
import com.royalshield.app.features.trackingshield.data.SafeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoyalMapZonePresentationTest {

    @Test
    fun hiddenForecastCellKeepsItsIdentityWhenTheRiskLevelChanges() {
        val cell = "8744a0d4cffffff"
        assertEquals(
            zoneVisibilityKey(RoyalMapLayer.FORECAST_LOW, cell),
            zoneVisibilityKey(RoyalMapLayer.FORECAST_HIGH, cell),
        )
        assertNotEquals(
            zoneVisibilityKey(RoyalMapLayer.SAFE, cell),
            zoneVisibilityKey(RoyalMapLayer.FAMILY_RISK, cell),
        )
        assertNotEquals(
            zoneVisibilityKey(RoyalMapLayer.FAMILY_RISK, cell),
            zoneVisibilityKey(RoyalMapLayer.FORECAST_HIGH, cell),
        )
    }

    @Test
    fun existingForecastLevelsMapToRoyalShieldCategories() {
        assertEquals(RoyalMapZoneCategory.SAFE, riskCategory(RiskLevel.LOW))
        assertEquals(RoyalMapZoneCategory.SAFE, riskCategory(RiskLevel.GUARDED))
        assertEquals(RoyalMapZoneCategory.CAUTION, riskCategory(RiskLevel.ELEVATED))
        assertEquals(RoyalMapZoneCategory.RISK, riskCategory(RiskLevel.HIGH))
        assertEquals(RoyalMapZoneCategory.RISK, riskCategory(RiskLevel.CRITICAL))
    }

    @Test
    fun geofencePolygonPreservesStoredCenterAndRadius() {
        val center = LatLng(25.7617, -80.1918)

        val polygon = geofencePolygon(center, radiusMeters = 100.0, vertexCount = 12)

        assertEquals(12, polygon.size)
        polygon.forEach { point ->
            assertEquals(
                100.0,
                SphericalUtil.computeDistanceBetween(center, point),
                0.75,
            )
        }
    }

    @Test
    fun invalidGeofenceDataDoesNotProduceDecorativeGeometry() {
        assertTrue(geofencePolygon(LatLng(Double.NaN, 0.0), 100.0).isEmpty())
        assertTrue(geofencePolygon(LatLng(25.7617, -80.1918), 0.0).isEmpty())
        assertTrue(geofencePolygon(LatLng(25.7617, -80.1918), 100.0, vertexCount = 2).isEmpty())
    }

    @Test
    fun familyZoneDetailsUseStoredNamesAndRealCategories() {
        val safe = SafeZone(
            id = "home",
            name = "Home",
            center = LatLng(25.7617, -80.1918),
            radiusMeters = 150.0,
        ).toRoyalMapZoneDetails()
        val risk = RiskZone(
            id = "school-route",
            name = "School route",
            center = LatLng(25.77, -80.20),
            radiusMeters = 250.0,
            threatLevel = 4,
        ).toRoyalMapZoneDetails()

        assertEquals("Home", safe.name)
        assertEquals(RoyalMapZoneCategory.SAFE, safe.category)
        assertEquals("School route", risk.name)
        assertEquals(RoyalMapZoneCategory.RISK, risk.category)
        assertTrue(risk.details.any { it.label == "Threat level" && it.value == "4/5" })
    }
}
