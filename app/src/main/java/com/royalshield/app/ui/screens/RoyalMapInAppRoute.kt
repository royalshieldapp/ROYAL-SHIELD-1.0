package com.royalshield.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Straight
import androidx.compose.material.icons.filled.TurnLeft
import androidx.compose.material.icons.filled.TurnRight
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.maps.model.LatLng
import com.royalshield.app.data.MapReminder
import com.royalshield.app.features.riskprediction.data.models.NormalizedRiskZone
import com.royalshield.app.features.trackingshield.data.RiskZone
import com.royalshield.app.features.trackingshield.data.SafeZone
import com.royalshield.app.ui.theme.RoyalGold
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private val RouteGreen = Color(0xFF39D98A)
private val RouteRed = Color(0xFFFF4D5A)
private val RouteCaution = Color(0xFFFFB020)

internal enum class RouteElementKind {
    SIGNAL,
    SAFE_ZONE,
    RISK_ZONE,
    FORECAST_ZONE,
    REMINDER,
}

internal data class RoadManeuverStep(
    val instruction: String,
    val streetName: String,
    val distanceMeters: Double,
    val location: LatLng,
    val maneuverType: String,
    val modifier: String,
)

internal data class RouteCorridorElement(
    val id: String,
    val title: String,
    val subtitle: String,
    val position: LatLng,
    val kind: RouteElementKind,
    val distanceFromOriginMeters: Double,
    val distanceFromRouteMeters: Double,
)

internal data class InAppActiveRoute(
    val origin: LatLng,
    val destination: RoyalMapDestination,
    val points: List<LatLng>,
    val totalDistanceMeters: Double,
    val etaMinutes: Int,
    val steps: List<RoadManeuverStep>,
    val elementsAlongRoute: List<RouteCorridorElement>,
)

internal suspend fun fetchRoadRoute(
    origin: LatLng,
    destination: RoyalMapDestination,
    signals: List<RoyalMapSignal> = emptyList(),
    safeZones: List<SafeZone> = emptyList(),
    riskZones: List<RiskZone> = emptyList(),
    forecastZones: List<NormalizedRiskZone> = emptyList(),
    reminders: List<MapReminder> = emptyList(),
    corridorMeters: Double = 350.0,
): InAppActiveRoute? = withContext(Dispatchers.IO) {
    val urlStr = String.format(
        Locale.US,
        "https://router.project-osrm.org/route/v1/driving/%.6f,%.6f;%.6f,%.6f?overview=full&geometries=geojson&steps=true",
        origin.longitude,
        origin.latitude,
        destination.position.longitude,
        destination.position.latitude,
    )
    val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 10_000
        readTimeout = 10_000
        setRequestProperty("User-Agent", "RoyalShield/1.5")
    }
    try {
        if (conn.responseCode !in 200..299) return@withContext null
        val json = conn.inputStream.bufferedReader().use { it.readText() }
        parseOsrmRouteJson(
            rawJson = json,
            origin = origin,
            destination = destination,
            signals = signals,
            safeZones = safeZones,
            riskZones = riskZones,
            forecastZones = forecastZones,
            reminders = reminders,
            corridorMeters = corridorMeters,
        )
    } catch (_: Exception) {
        null
    } finally {
        conn.disconnect()
    }
}

private data class OsrmResponseDto(
    val code: String? = null,
    val routes: List<OsrmRouteDto>? = null,
)

private data class OsrmRouteDto(
    val distance: Double? = null,
    val duration: Double? = null,
    val geometry: OsrmGeometryDto? = null,
    val legs: List<OsrmLegDto>? = null,
)

private data class OsrmGeometryDto(
    val coordinates: List<List<Double>>? = null,
)

private data class OsrmLegDto(
    val steps: List<OsrmStepDto>? = null,
)

private data class OsrmStepDto(
    val name: String? = null,
    val distance: Double? = null,
    val maneuver: OsrmManeuverDto? = null,
)

private data class OsrmManeuverDto(
    val type: String? = null,
    val modifier: String? = null,
    val location: List<Double>? = null,
)

private val osrmMoshi: Moshi by lazy {
    Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
}

internal fun parseOsrmRouteJson(
    rawJson: String,
    origin: LatLng,
    destination: RoyalMapDestination,
    signals: List<RoyalMapSignal> = emptyList(),
    safeZones: List<SafeZone> = emptyList(),
    riskZones: List<RiskZone> = emptyList(),
    forecastZones: List<NormalizedRiskZone> = emptyList(),
    reminders: List<MapReminder> = emptyList(),
    corridorMeters: Double = 350.0,
): InAppActiveRoute? {
    val root = runCatching { osrmMoshi.adapter(OsrmResponseDto::class.java).fromJson(rawJson) }.getOrNull()
        ?: return null
    if (root.code != "Ok") return null
    val routeObj = root.routes?.firstOrNull() ?: return null

    val totalDistanceMeters = routeObj.distance ?: 0.0
    val durationSeconds = routeObj.duration ?: 0.0
    val etaMinutes = (durationSeconds / 60.0).toInt().coerceAtLeast(1)

    val coords = routeObj.geometry?.coordinates ?: return null
    val points = coords.mapNotNull { pair ->
        if (pair.size >= 2) LatLng(pair[1], pair[0]) else null
    }
    if (points.size < 2) return null

    val steps = routeObj.legs?.firstOrNull()?.steps.orEmpty().map { stepObj ->
        val streetName = stepObj.name.orEmpty().ifBlank { "road" }
        val stepDistance = stepObj.distance ?: 0.0
        val mType = stepObj.maneuver?.type ?: "continue"
        val modifier = stepObj.maneuver?.modifier.orEmpty()
        val locArr = stepObj.maneuver?.location
        val loc = if (locArr != null && locArr.size >= 2) {
            LatLng(locArr[1], locArr[0])
        } else {
            points.first()
        }
        RoadManeuverStep(
            instruction = formatManeuverInstruction(mType, modifier, streetName),
            streetName = streetName,
            distanceMeters = stepDistance,
            location = loc,
            maneuverType = mType,
            modifier = modifier,
        )
    }

    return buildInAppActiveRouteFromPoints(
        origin = origin,
        destination = destination,
        points = points,
        totalDistanceMeters = totalDistanceMeters,
        etaMinutes = etaMinutes,
        steps = steps,
        signals = signals,
        safeZones = safeZones,
        riskZones = riskZones,
        forecastZones = forecastZones,
        reminders = reminders,
        corridorMeters = corridorMeters,
    )
}

internal fun formatManeuverInstruction(type: String, modifier: String, streetName: String): String {
    val cleanStreet = streetName.ifBlank { "road" }
    return when (type) {
        "depart" -> "Head onto $cleanStreet"
        "arrive" -> "Arrive at destination"
        "roundabout", "rotary" -> "Enter roundabout onto $cleanStreet"
        "merge" -> "Merge onto $cleanStreet"
        "off ramp", "on ramp" -> "Take ramp onto $cleanStreet"
        else -> when (modifier) {
            "left", "slight left", "sharp left" -> "Turn $modifier onto $cleanStreet"
            "right", "slight right", "sharp right" -> "Turn $modifier onto $cleanStreet"
            "uturn" -> "Make a U-turn onto $cleanStreet"
            else -> "Continue on $cleanStreet"
        }
    }
}

internal fun buildInAppActiveRouteFromPoints(
    origin: LatLng,
    destination: RoyalMapDestination,
    points: List<LatLng>,
    totalDistanceMeters: Double,
    etaMinutes: Int,
    steps: List<RoadManeuverStep> = emptyList(),
    signals: List<RoyalMapSignal> = emptyList(),
    safeZones: List<SafeZone> = emptyList(),
    riskZones: List<RiskZone> = emptyList(),
    forecastZones: List<NormalizedRiskZone> = emptyList(),
    reminders: List<MapReminder> = emptyList(),
    corridorMeters: Double = 350.0,
): InAppActiveRoute {
    val candidates = mutableListOf<RouteCorridorElement>()

    signals.forEach { signal ->
        val distToRoute = minDistanceToPolylineMeters(signal.position, points)
        if (distToRoute <= corridorMeters) {
            candidates.add(
                RouteCorridorElement(
                    id = "sig-${signal.id}",
                    title = signal.title,
                    subtitle = signal.type.name,
                    position = signal.position,
                    kind = RouteElementKind.SIGNAL,
                    distanceFromOriginMeters = distanceAlongPolylineMeters(signal.position, points),
                    distanceFromRouteMeters = distToRoute,
                )
            )
        }
    }

    safeZones.forEach { zone ->
        val distToRoute = minDistanceToPolylineMeters(zone.center, points)
        if (distToRoute <= corridorMeters + zone.radiusMeters) {
            candidates.add(
                RouteCorridorElement(
                    id = "safe-${zone.id}",
                    title = zone.name.ifBlank { "Safe Zone" },
                    subtitle = "Safe corridor",
                    position = zone.center,
                    kind = RouteElementKind.SAFE_ZONE,
                    distanceFromOriginMeters = distanceAlongPolylineMeters(zone.center, points),
                    distanceFromRouteMeters = distToRoute,
                )
            )
        }
    }

    riskZones.forEach { zone ->
        val distToRoute = minDistanceToPolylineMeters(zone.center, points)
        if (distToRoute <= corridorMeters + zone.radiusMeters) {
            candidates.add(
                RouteCorridorElement(
                    id = "risk-${zone.id}",
                    title = zone.name.ifBlank { "Risk Zone" },
                    subtitle = "Threat ${zone.threatLevel.coerceIn(1, 5)}/5",
                    position = zone.center,
                    kind = RouteElementKind.RISK_ZONE,
                    distanceFromOriginMeters = distanceAlongPolylineMeters(zone.center, points),
                    distanceFromRouteMeters = distToRoute,
                )
            )
        }
    }

    forecastZones.forEach { zone ->
        if (zone.polygon.isNotEmpty()) {
            val centerLat = zone.polygon.map { it.latitude }.average()
            val centerLng = zone.polygon.map { it.longitude }.average()
            val center = LatLng(centerLat, centerLng)
            val distToRoute = minDistanceToPolylineMeters(center, points)
            if (distToRoute <= corridorMeters) {
                candidates.add(
                    RouteCorridorElement(
                        id = "fc-${zone.h3Cell}",
                        title = "Forecast ${zone.riskLevel}",
                        subtitle = "Score ${zone.riskScore.toInt()}/100",
                        position = center,
                        kind = RouteElementKind.FORECAST_ZONE,
                        distanceFromOriginMeters = distanceAlongPolylineMeters(center, points),
                        distanceFromRouteMeters = distToRoute,
                    )
                )
            }
        }
    }

    reminders.forEach { reminder ->
        val pos = LatLng(reminder.lat, reminder.lon)
        val distToRoute = minDistanceToPolylineMeters(pos, points)
        if (distToRoute <= corridorMeters) {
            candidates.add(
                RouteCorridorElement(
                    id = "rem-${reminder.id}",
                    title = reminder.name,
                    subtitle = "Saved place",
                    position = pos,
                    kind = RouteElementKind.REMINDER,
                    distanceFromOriginMeters = distanceAlongPolylineMeters(pos, points),
                    distanceFromRouteMeters = distToRoute,
                )
            )
        }
    }

    val ordered = candidates
        .distinctBy { it.id }
        .sortedBy { it.distanceFromOriginMeters }

    return InAppActiveRoute(
        origin = origin,
        destination = destination,
        points = points,
        totalDistanceMeters = totalDistanceMeters,
        etaMinutes = etaMinutes,
        steps = steps,
        elementsAlongRoute = ordered,
    )
}

internal fun distanceAlongPolylineMeters(point: LatLng, polyline: List<LatLng>): Double {
    if (polyline.isEmpty()) return 0.0
    var bestAccum = 0.0
    var bestDist = Double.MAX_VALUE
    var accum = 0.0
    for (i in 0 until polyline.lastIndex) {
        val a = polyline[i]
        val b = polyline[i + 1]
        val segLen = haversineMeters(a, b)
        val d = distanceToSegmentMeters(point, a, b)
        if (d < bestDist) {
            bestDist = d
            bestAccum = accum + haversineMeters(a, point).coerceAtMost(segLen)
        }
        accum += segLen
    }
    return bestAccum
}

internal fun resolveUpcomingManeuver(userPos: LatLng, steps: List<RoadManeuverStep>): RoadManeuverStep? {
    if (steps.isEmpty()) return null
    val nearestIdx = steps.indices.minByOrNull { haversineMeters(userPos, steps[it].location) } ?: 0
    val nextIdx = if (nearestIdx < steps.lastIndex && haversineMeters(userPos, steps[nearestIdx].location) < 25.0) {
        nearestIdx + 1
    } else {
        nearestIdx
    }
    return steps[nextIdx]
}

internal fun minDistanceToPolylineMeters(point: LatLng, polyline: List<LatLng>): Double {
    if (polyline.isEmpty()) return Double.MAX_VALUE
    if (polyline.size == 1) return haversineMeters(point, polyline.first())
    var minDist = Double.MAX_VALUE
    for (i in 0 until polyline.lastIndex) {
        val d = distanceToSegmentMeters(point, polyline[i], polyline[i + 1])
        if (d < minDist) minDist = d
    }
    return minDist
}

private fun distanceToSegmentMeters(p: LatLng, a: LatLng, b: LatLng): Double {
    val ax = a.longitude
    val ay = a.latitude
    val bx = b.longitude
    val by = b.latitude
    val px = p.longitude
    val py = p.latitude
    val dx = bx - ax
    val dy = by - ay
    val lenSq = dx * dx + dy * dy
    if (lenSq == 0.0) return haversineMeters(p, a)
    val t = (((px - ax) * dx + (py - ay) * dy) / lenSq).coerceIn(0.0, 1.0)
    val proj = LatLng(ay + t * dy, ax + t * dx)
    return haversineMeters(p, proj)
}

internal fun haversineMeters(a: LatLng, b: LatLng): Double {
    val earthRadiusMeters = 6_371_000.0
    val dLat = Math.toRadians(b.latitude - a.latitude)
    val dLng = Math.toRadians(b.longitude - a.longitude)
    val lat1 = Math.toRadians(a.latitude)
    val lat2 = Math.toRadians(b.latitude)
    val h = sin(dLat / 2).pow(2) + cos(lat1) * cos(lat2) * sin(dLng / 2).pow(2)
    return 2 * earthRadiusMeters * asin(min(1.0, sqrt(max(0.0, h))))
}

@Composable
internal fun InAppRouteHudCard(
    route: InAppActiveRoute,
    upcomingStep: RoadManeuverStep?,
    distanceToNextTurnMeters: Double?,
    onElementClick: (RouteCorridorElement) -> Unit,
    onRecenter: () -> Unit,
    onStopRoute: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val distLabel = if (route.totalDistanceMeters >= 1000.0) {
        String.format(Locale.US, "%.1f km", route.totalDistanceMeters / 1000.0)
    } else {
        "${route.totalDistanceMeters.toInt()} m"
    }

    val maneuverIcon = when {
        upcomingStep?.maneuverType == "arrive" -> Icons.Default.Flag
        upcomingStep?.modifier?.contains("left") == true -> Icons.Default.TurnLeft
        upcomingStep?.modifier?.contains("right") == true -> Icons.Default.TurnRight
        else -> Icons.Default.Straight
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF151820).copy(alpha = 0.96f), Color(0xFF090A0D).copy(alpha = 0.94f))
                )
            )
            .border(1.dp, RoyalGold.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (upcomingStep != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(RoyalGold.copy(alpha = 0.14f))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(maneuverIcon, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    val turnDist = distanceToNextTurnMeters ?: upcomingStep.distanceMeters
                    val turnLabel = if (turnDist >= 1000.0) {
                        String.format(Locale.US, "%.1f km", turnDist / 1000.0)
                    } else {
                        "${turnDist.toInt()} m"
                    }
                    Text(
                        text = "In $turnLabel · ${upcomingStep.instruction}",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Navigation, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "LIVE ROAD ROUTE · $distLabel · ${route.etaMinutes} min",
                    color = RoyalGold,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.6.sp,
                )
                Text(
                    text = route.destination.label,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onRecenter, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.MyLocation, contentDescription = "Recenter route", tint = RoyalGold, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onStopRoute, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.Close, contentDescription = "End route", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }

        if (route.elementsAlongRoute.isEmpty()) {
            Text(
                text = "Clear road corridor · 0 hazards detected on route",
                color = RouteGreen,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            )
        } else {
            Text(
                text = "${route.elementsAlongRoute.size} elements along road (tap to inspect):",
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                route.elementsAlongRoute.forEach { element ->
                    val accent = when (element.kind) {
                        RouteElementKind.SAFE_ZONE -> RouteGreen
                        RouteElementKind.RISK_ZONE, RouteElementKind.FORECAST_ZONE -> RouteRed
                        RouteElementKind.REMINDER -> RoyalGold
                        RouteElementKind.SIGNAL -> RouteCaution
                    }
                    val icon = when (element.kind) {
                        RouteElementKind.SAFE_ZONE -> Icons.Default.Shield
                        RouteElementKind.RISK_ZONE, RouteElementKind.FORECAST_ZONE -> Icons.Default.Warning
                        else -> Icons.Default.Navigation
                    }
                    val distAlong = if (element.distanceFromOriginMeters >= 1000.0) {
                        String.format(Locale.US, "%.1fkm", element.distanceFromOriginMeters / 1000.0)
                    } else {
                        "${element.distanceFromOriginMeters.toInt()}m"
                    }
                    Surface(
                        color = accent.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .clickable { onElementClick(element) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(13.dp))
                            Text(
                                text = "${element.title} · $distAlong",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
