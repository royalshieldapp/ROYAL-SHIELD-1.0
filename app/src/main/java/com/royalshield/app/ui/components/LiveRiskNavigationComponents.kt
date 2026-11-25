package com.royalshield.app.ui.components

import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Sensors
import com.royalshield.app.R
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Image
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.royalshield.app.features.riskprediction.data.models.ForecastHorizon
import com.royalshield.app.features.riskprediction.data.models.RouteComparison
import com.royalshield.app.features.riskprediction.data.models.TravelMode
import com.royalshield.app.ui.theme.RoyalGold

@Composable
fun LiveRiskControlBar(
    currentMode: TravelMode,
    onModeSelected: (TravelMode) -> Unit,
    currentHorizon: ForecastHorizon,
    onHorizonSelected: (ForecastHorizon) -> Unit,
    showPolygons: Boolean,
    onTogglePolygons: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black.copy(alpha = 0.85f))
            .border(1.dp, RoyalGold.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // TRAVEL MODES ROW
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "TRANSPORT",
                color = RoyalGold,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TravelMode.values().forEach { mode ->
                    val isSelected = mode == currentMode
                    val icon: ImageVector = when (mode) {
                        TravelMode.WALK -> Icons.Default.DirectionsWalk
                        TravelMode.DRIVE -> Icons.Default.DirectionsCar
                        TravelMode.SCOOTER -> Icons.Default.ElectricScooter
                        TravelMode.BICYCLE -> Icons.Default.DirectionsBike
                    }

                    val shape = RoundedCornerShape(8.dp)
                    Box(
                        modifier = Modifier
                            .height(30.dp)
                            .clip(shape)
                            .then(
                                if (!isSelected) {
                                    Modifier
                                        .background(Color(0xFF1E293B))
                                        .border(1.dp, RoyalGold.copy(alpha = 0.3f), shape)
                                } else {
                                    Modifier
                                }
                            )
                            .clickable { onModeSelected(mode) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Image(
                                painter = painterResource(id = R.drawable.btn_gold_style),
                                contentDescription = mode.label,
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.matchParentSize()
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = mode.label,
                                tint = if (isSelected) Color.Black else Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = mode.label.uppercase(),
                                color = if (isSelected) Color.Black else Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // FORECAST TIMELINE HORIZON
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "FORECAST",
                color = RoyalGold,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ForecastHorizon.values().forEach { horizon ->
                    val isSelected = horizon == currentHorizon
                    val icon: ImageVector = when (horizon) {
                        ForecastHorizon.NOW -> Icons.Default.Sensors
                        ForecastHorizon.PLUS_30_MIN -> Icons.Default.QueryStats
                        ForecastHorizon.PLUS_1_H -> Icons.Default.Schedule
                        ForecastHorizon.PLUS_3_H -> Icons.Default.TrendingUp
                    }
                    val shape = RoundedCornerShape(6.dp)
                    Box(
                        modifier = Modifier
                            .height(28.dp)
                            .clip(shape)
                            .then(
                                if (!isSelected) {
                                    Modifier
                                        .background(Color(0xFF0F172A))
                                        .border(1.dp, RoyalGold.copy(alpha = 0.25f), shape)
                                } else {
                                    Modifier
                                }
                            )
                            .clickable { onHorizonSelected(horizon) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Image(
                                painter = painterResource(id = R.drawable.btn_gold_style),
                                contentDescription = horizon.label,
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.matchParentSize()
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (isSelected) Color.Black else RoyalGold,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = horizon.label,
                                color = if (isSelected) Color.Black else Color.LightGray,
                                fontSize = 9.sp,
                                fontWeight = if (isSelected) FontWeight.Black else FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RouteComparisonCard(
    routes: List<RouteComparison>,
    selectedRoute: RouteComparison?,
    onSelectRoute: (RouteComparison) -> Unit,
    onStartNavigation: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (routes.isEmpty()) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0F172A).copy(alpha = 0.95f))
            .border(1.dp, RoyalGold.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "SAFE ROUTE EVALUATION",
                    color = RoyalGold,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "Segment-by-segment Risk Analysis",
                    color = Color.Gray,
                    fontSize = 10.sp
                )
            }

            val safer = routes.find { it.isRecommendedSafe && it.riskReductionPercent > 0 }
            if (safer != null) {
                Surface(
                    color = Color(0xFF00E676).copy(alpha = 0.2f),
                    shape = RoundedCornerShape(8.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF00E676))
                ) {
                    Text(
                        text = "${safer.riskReductionPercent.toInt()}% lower estimated risk exposure",
                        color = Color(0xFF00E676),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // ROUTES LIST
        routes.forEach { route ->
            val isSelected = route.routeId == selectedRoute?.routeId
            val borderColor = if (isSelected) {
                if (route.isRecommendedSafe) Color(0xFF00E676) else RoyalGold
            } else Color.DarkGray

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isSelected) Color(0xFF1E293B) else Color(0xFF131C2E))
                    .border(1.5.dp, borderColor, RoundedCornerShape(12.dp))
                    .clickable { onSelectRoute(route) }
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = route.name.uppercase(),
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (route.isRecommendedSafe) {
                                Surface(
                                    color = Color(0xFF00E676),
                                    shape = RoundedCornerShape(4.dp)
                                ) {
                                    Text(
                                        text = "SAFER ROUTE",
                                        color = Color.Black,
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Black,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${route.durationMinutes} min • ${route.distanceMiles} mi" +
                                if (route.extraMinutes > 0) " (+${route.extraMinutes} min, +${route.extraMiles} mi)" else "",
                            color = Color.LightGray,
                            fontSize = 11.sp
                        )
                    }

                    // RISK SCORE DISPLAY
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "Risk ${route.riskScore.toInt()}/100",
                            color = when {
                                route.riskScore >= 75.0 -> Color(0xFFFF3B30)
                                route.riskScore >= 50.0 -> Color(0xFFFF9800)
                                route.riskScore >= 25.0 -> Color(0xFFFFEB3B)
                                else -> Color(0xFF00E676)
                            },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            text = if (route.isRecommendedSafe) "RECOMMENDED" else "ELEVATED EXPOSURE",
                            color = Color.Gray,
                            fontSize = 8.sp
                        )
                    }
                }
            }
        }

        // TAKE SAFER ROUTE / START NAVIGATION BUTTON
        val isSelectedSafe = selectedRoute?.isRecommendedSafe == true
        RoyalGoldButton(
            text = if (isSelectedSafe) "TAKE SAFER ROUTE" else "START NAVIGATION",
            onClick = onStartNavigation,
            modifier = Modifier.fillMaxWidth(),
            style = RoyalGoldButtonStyle.PILL,
            height = 50.dp,
            fontSize = 13,
            icon = Icons.Default.Navigation
        )
    }
}

@Composable
fun InAppNavigationHeader(
    stepInstruction: String,
    distanceMeters: Double,
    streetName: String,
    etaMinutes: Int,
    distanceRemainingMiles: Double,
    routeRiskScore: Double,
    onStopNavigation: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0A0F1D).copy(alpha = 0.95f))
            .border(1.dp, RoyalGold.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(RoyalGold)
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.TurnRight,
                        contentDescription = "Turn",
                        tint = Color.Black,
                        modifier = Modifier.size(26.dp)
                    )
                }

                Column {
                    Text(
                        text = stepInstruction.uppercase(),
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1
                    )
                    Text(
                        text = if (distanceMeters > 1000) String.format("%.1f km", distanceMeters / 1000) else "${distanceMeters.toInt()} ft",
                        color = RoyalGold,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            IconButton(
                onClick = onStopNavigation,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Red.copy(alpha = 0.2f))
                    .size(36.dp)
            ) {
                Icon(Icons.Default.Close, contentDescription = "Exit", tint = Color.Red)
            }
        }

        Divider(color = Color.DarkGray, thickness = 0.5.dp)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column {
                    Text("ETA", color = Color.Gray, fontSize = 9.sp)
                    Text("$etaMinutes MIN", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Column {
                    Text("DISTANCE", color = Color.Gray, fontSize = 9.sp)
                    Text(String.format("%.1f MI", distanceRemainingMiles), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            Surface(
                color = when {
                    routeRiskScore >= 75.0 -> Color(0xFFFF3B30).copy(alpha = 0.2f)
                    routeRiskScore >= 50.0 -> Color(0xFFFF9800).copy(alpha = 0.2f)
                    routeRiskScore >= 25.0 -> Color(0xFFFFEB3B).copy(alpha = 0.2f)
                    else -> Color(0xFF00E676).copy(alpha = 0.2f)
                },
                shape = RoundedCornerShape(8.dp),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    when {
                        routeRiskScore >= 75.0 -> Color(0xFFFF3B30)
                        routeRiskScore >= 50.0 -> Color(0xFFFF9800)
                        routeRiskScore >= 25.0 -> Color(0xFFFFEB3B)
                        else -> Color(0xFF00E676)
                    }
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("ROUTE RISK", color = Color.Gray, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "${routeRiskScore.toInt()}/100",
                        color = when {
                            routeRiskScore >= 75.0 -> Color(0xFFFF3B30)
                            routeRiskScore >= 50.0 -> Color(0xFFFF9800)
                            routeRiskScore >= 25.0 -> Color(0xFFFFEB3B)
                            else -> Color(0xFF00E676)
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }
        }
    }
}
