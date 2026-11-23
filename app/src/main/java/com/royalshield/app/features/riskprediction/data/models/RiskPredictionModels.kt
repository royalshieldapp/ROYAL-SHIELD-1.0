package com.royalshield.app.features.riskprediction.data.models

import androidx.compose.ui.graphics.Color
import com.google.android.gms.maps.model.LatLng

enum class RiskLevel(val color: Color, val label: String, val minScore: Double = 0.0, val maxScore: Double = 100.0) {
    LOW(Color(0xFF00E676), "LOW", 0.0, 20.0),
    GUARDED(Color(0xFF00E5FF), "GUARDED", 21.0, 40.0),
    ELEVATED(Color(0xFFFFD700), "ELEVATED", 41.0, 60.0),
    HIGH(Color(0xFFFF9100), "HIGH", 61.0, 80.0),
    CRITICAL(Color(0xFFFF3D00), "CRITICAL", 81.0, 100.0);

    companion object {
        val MEDIUM: RiskLevel = ELEVATED

        fun fromScore(score: Double): RiskLevel = when {
            score >= 81.0 -> CRITICAL
            score >= 61.0 -> HIGH
            score >= 41.0 -> ELEVATED
            score >= 21.0 -> GUARDED
            else -> LOW
        }

        fun fromString(level: String?): RiskLevel = when (level?.uppercase()) {
            "CRITICAL", "SEVERITY_CRITICAL" -> CRITICAL
            "HIGH", "SEVERITY_HIGH" -> HIGH
            "ELEVATED", "MEDIUM", "SEVERITY_MEDIUM" -> ELEVATED
            "GUARDED" -> GUARDED
            else -> LOW
        }
    }
}

enum class RiskTrend(val symbol: String, val label: String) {
    RISING("▲", "Rising"),
    STABLE("▬", "Stable"),
    FALLING("▼", "Falling");

    companion object {
        fun fromString(trend: String?): RiskTrend = when (trend?.uppercase()) {
            "RISING", "UP", "INCREASING" -> RISING
            "FALLING", "DOWN", "DECREASING" -> FALLING
            else -> STABLE
        }
    }
}

enum class MapHorizonMode {
    NOW,
    MIN_30
}

enum class RiskMapStatus {
    LOADING,
    LOADED,
    READY,
    EMPTY,
    OFFLINE,
    BACKEND_ERROR,
    ERROR,
    FORECAST_UNAVAILABLE
}

data class NormalizedRiskZone(
    val h3Cell: String,
    val latitude: Double,
    val longitude: Double,
    val riskScore: Double,
    val riskLevel: RiskLevel,
    val confidence: Double? = null,
    val trend: RiskTrend = RiskTrend.STABLE,
    val trendPercentage: Double? = null,
    val incidents: Int = 0,
    val updatedAt: String = "",
    val polygon: List<LatLng> = emptyList()
)

data class NormalizedHotspot(
    val hotspotId: Int = 0,
    val h3Cell: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val riskScore: Double = 0.0,
    val riskLevel: RiskLevel = RiskLevel.LOW,
    val radiusMeters: Double = 500.0,
    val eventCount: Int = 0,
    val confidence: Double? = null,
    val updatedAt: String = "",
    val id: String = hotspotId.toString(),
    val severity: String = riskLevel.label,
    val description: String = "",
)

fun NormalizedHotspot.isRenderableOnMap(): Boolean =
    latitude.isFinite() && longitude.isFinite() &&
        latitude in -90.0..90.0 && longitude in -180.0..180.0

enum class TravelMode(val label: String, val speedKmh: Double, val riskWeight: Double) {
    WALK("Walk", 4.5, 1.35),
    DRIVE("Drive", 45.0, 0.75),
    SCOOTER("Scooter", 18.0, 1.15),
    BICYCLE("Bicycle", 15.0, 1.05);

    companion object {
        fun fromString(mode: String?): TravelMode = when (mode?.uppercase()) {
            "DRIVE", "CAR" -> DRIVE
            "SCOOTER" -> SCOOTER
            "BICYCLE", "BIKE" -> BICYCLE
            else -> WALK
        }
    }
}

enum class ForecastHorizon(val label: String, val minutesAhead: Int) {
    NOW("NOW", 0),
    PLUS_30_MIN("+30 MIN", 30),
    PLUS_1_H("+1 H", 60),
    PLUS_3_H("+3 H", 180)
}

data class RouteSegmentRisk(
    val start: LatLng,
    val end: LatLng,
    val lengthMeters: Double,
    val riskScore: Double,
    val h3Cell: String? = null
)

data class RouteComparison(
    val routeId: String,
    val name: String,
    val waypoints: List<LatLng>,
    val durationMinutes: Int,
    val distanceMiles: Double,
    val riskScore: Double,
    val isRecommendedSafe: Boolean = false,
    val riskReductionPercent: Double = 0.0,
    val extraMinutes: Int = 0,
    val extraMiles: Double = 0.0,
    val segments: List<RouteSegmentRisk> = emptyList()
)

data class NavigationStepInstruction(
    val instruction: String,
    val distanceMeters: Double,
    val streetName: String,
    val turnIcon: String = "straight",
    val riskScoreAtStep: Double = 0.0
)

