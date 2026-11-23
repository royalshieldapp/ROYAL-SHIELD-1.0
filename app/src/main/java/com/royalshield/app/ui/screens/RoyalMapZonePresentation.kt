package com.royalshield.app.ui.screens

import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.SphericalUtil
import com.royalshield.app.features.riskprediction.data.models.NormalizedRiskZone
import com.royalshield.app.features.riskprediction.data.models.RiskLevel
import com.royalshield.app.features.trackingshield.data.RiskZone
import com.royalshield.app.features.trackingshield.data.SafeZone
import java.util.Locale
import kotlin.math.roundToInt

enum class RoyalMapZoneCategory(val label: String) {
    SAFE("Safe zone"),
    CAUTION("Caution zone"),
    RISK("Risk zone"),
}

data class RoyalMapZoneDetail(
    val label: String,
    val value: String,
)

data class RoyalMapZoneDetails(
    val id: String,
    val name: String,
    val category: RoyalMapZoneCategory,
    val center: LatLng,
    val description: String,
    val details: List<RoyalMapZoneDetail>,
)

fun riskCategory(level: RiskLevel): RoyalMapZoneCategory = when (level) {
    RiskLevel.LOW,
    RiskLevel.GUARDED -> RoyalMapZoneCategory.SAFE
    RiskLevel.ELEVATED -> RoyalMapZoneCategory.CAUTION
    RiskLevel.HIGH,
    RiskLevel.CRITICAL -> RoyalMapZoneCategory.RISK
}

fun geofencePolygon(
    center: LatLng,
    radiusMeters: Double,
    vertexCount: Int = 48,
): List<LatLng> {
    val validCenter = center.latitude.isFinite() && center.longitude.isFinite() &&
        center.latitude in -90.0..90.0 && center.longitude in -180.0..180.0
    if (!validCenter || !radiusMeters.isFinite() || radiusMeters <= 0.0 || vertexCount < 3) {
        return emptyList()
    }

    return List(vertexCount) { index ->
        val heading = index * (360.0 / vertexCount)
        SphericalUtil.computeOffset(center, radiusMeters, heading)
    }
}

fun NormalizedRiskZone.toRoyalMapZoneDetails(): RoyalMapZoneDetails {
    val shortCell = h3Cell.takeLast(8).uppercase(Locale.US)
    val rows = buildList {
        add(RoyalMapZoneDetail("H3 cell", h3Cell))
        add(RoyalMapZoneDetail("Risk level", riskLevel.label))
        add(RoyalMapZoneDetail("Risk score", "${riskScore.roundToInt()}/100"))
        add(RoyalMapZoneDetail("Incidents", incidents.toString()))
        confidence?.let { rawConfidence ->
            val percent = if (rawConfidence <= 1.0) rawConfidence * 100.0 else rawConfidence
            add(RoyalMapZoneDetail("Confidence", "${percent.roundToInt()}%"))
        }
        if (updatedAt.isNotBlank()) {
            add(RoyalMapZoneDetail("Updated", updatedAt))
        }
    }
    return RoyalMapZoneDetails(
        id = h3Cell,
        name = if (shortCell.isBlank()) "H3 zone" else "H3 $shortCell",
        category = riskCategory(riskLevel),
        center = LatLng(latitude, longitude),
        description = "Forecast Engine geographic cell",
        details = rows,
    )
}

fun SafeZone.toRoyalMapZoneDetails(): RoyalMapZoneDetails = RoyalMapZoneDetails(
    id = id,
    name = name.ifBlank { "Safe zone" },
    category = RoyalMapZoneCategory.SAFE,
    center = center,
    description = "Family geofence",
    details = listOf(
        RoyalMapZoneDetail("Type", type.name.lowercase().replaceFirstChar(Char::uppercase)),
        RoyalMapZoneDetail("Radius", formatRadius(radiusMeters)),
    ),
)

fun RiskZone.toRoyalMapZoneDetails(): RoyalMapZoneDetails = RoyalMapZoneDetails(
    id = id,
    name = name.ifBlank { "Risk zone" },
    category = RoyalMapZoneCategory.RISK,
    center = center,
    description = "Family risk geofence",
    details = listOf(
        RoyalMapZoneDetail("Threat level", "${threatLevel.coerceIn(1, 5)}/5"),
        RoyalMapZoneDetail("Radius", formatRadius(radiusMeters)),
    ),
)

private fun formatRadius(radiusMeters: Double): String =
    String.format(Locale.US, "%.0f m", radiusMeters)
