package com.royalshield.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.royalshield.app.features.riskprediction.data.models.RiskLevel
import com.royalshield.app.features.riskprediction.data.models.RiskTrend
import com.royalshield.app.ui.theme.RoyalGold

@Composable
fun TradingRiskGauge(
    riskScore: Double,
    riskLevel: RiskLevel,
    trend: RiskTrend,
    trendPercentage: Double? = null,
    confidence: Double? = null,
    modifier: Modifier = Modifier
) {
    val animatedScore by animateFloatAsState(
        targetValue = riskScore.coerceIn(0.0, 100.0).toFloat(),
        animationSpec = tween(durationMillis = 800),
        label = "trading_gauge_score"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0D1117))
            .border(1.dp, Color(0xFF21262D), RoundedCornerShape(16.dp))
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .background(riskLevel.color.copy(alpha = 0.18f), RoundedCornerShape(6.dp))
                        .border(1.dp, riskLevel.color.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = riskLevel.label,
                        color = riskLevel.color,
                        fontWeight = FontWeight.Black,
                        fontSize = 12.sp,
                        letterSpacing = 1.sp
                    )
                }

                Row(
                    modifier = Modifier
                        .background(Color(0xFF161B22), RoundedCornerShape(6.dp))
                        .border(1.dp, Color(0xFF30363D), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = trend.symbol,
                        color = when (trend) {
                            RiskTrend.RISING -> Color(0xFFFF3D00)
                            RiskTrend.FALLING -> Color(0xFF00E676)
                            RiskTrend.STABLE -> RoyalGold
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                    Text(
                        text = if (trendPercentage != null) String.format("%.1f%%", trendPercentage) else trend.label,
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = String.format("%.1f", riskScore),
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = " / 100",
                    color = Color.White.copy(alpha = 0.45f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val trackWidth = size.width
                val trackHeight = 8.dp.toPx()
                val trackY = 10.dp.toPx()

                val gradient = Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xFF00E676),
                        Color(0xFF00E5FF),
                        Color(0xFFFFD700),
                        Color(0xFFFF9100),
                        Color(0xFFFF3D00)
                    )
                )

                drawRoundRect(
                    brush = gradient,
                    topLeft = Offset(0f, trackY),
                    size = Size(trackWidth, trackHeight),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )

                val tickPoints = listOf(0f, 0.25f, 0.50f, 0.75f, 1.0f)
                tickPoints.forEach { fraction ->
                    val tickX = fraction * trackWidth
                    drawLine(
                        color = Color.Black.copy(alpha = 0.5f),
                        start = Offset(tickX, trackY),
                        end = Offset(tickX, trackY + trackHeight),
                        strokeWidth = 2.dp.toPx()
                    )
                }

                val cursorFraction = (animatedScore / 100f).coerceIn(0.02f, 0.98f)
                val cursorX = cursorFraction * trackWidth
                val triangleTopY = trackY + trackHeight + 2.dp.toPx()
                val triangleHeight = 10.dp.toPx()
                val triangleHalfWidth = 6.dp.toPx()

                val pointerPath = Path().apply {
                    moveTo(cursorX, triangleTopY)
                    lineTo(cursorX - triangleHalfWidth, triangleTopY + triangleHeight)
                    lineTo(cursorX + triangleHalfWidth, triangleTopY + triangleHeight)
                    close()
                }

                drawPath(
                    path = pointerPath,
                    color = Color.White
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("0 (Low)", color = Color.White.copy(alpha = 0.4f), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            Text("50", color = Color.White.copy(alpha = 0.4f), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            Text("100 (Critical)", color = Color.White.copy(alpha = 0.4f), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
        }

        if (confidence != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Model Confidence: " + String.format("%.0f%%", confidence * 100),
                color = RoyalGold.copy(alpha = 0.85f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
