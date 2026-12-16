package com.royalshield.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.royalshield.app.data.NetworkSpeedResult
import com.royalshield.app.data.NetworkSpeedTestRepository
import com.royalshield.app.ui.theme.RoyalGold
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset

@Composable
fun SpeedTestDialog(onDismiss: () -> Unit) {
    var attempt by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<NetworkSpeedResult?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(attempt) {
        sweep.snapTo(0f)
        sweep.animateTo(1f, tween(5000, easing = LinearEasing))
    }

    LaunchedEffect(attempt) {
        failure = null
        val start = android.os.SystemClock.elapsedRealtime()
        suspend fun finishSweep() = delay((5000L - (android.os.SystemClock.elapsedRealtime() - start)).coerceAtLeast(0))
        try {
            val measured = NetworkSpeedTestRepository.run()
            finishSweep()
            result = measured
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (e: Exception) {
            finishSweep()
            failure = when (e) {
                is java.net.SocketTimeoutException -> "Speed server timed out. Retry when it responds."
                is java.net.UnknownHostException -> "Cannot resolve the speed server hostname."
                is javax.net.ssl.SSLException -> "Secure connection to the speed server failed."
                is IllegalStateException -> e.message ?: "Invalid speed server response."
                else -> "Could not reach the speed server. Retry."
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = Color(0xFF12100C), shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, RoyalGold.copy(.65f))
        ) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("NETWORK SPEED TEST", color = RoyalGold, fontSize = 17.sp, fontWeight = FontWeight.Black)
                val sample = result
                when {
                    failure != null -> Text(failure.orEmpty(), color = Color.White)
                    sample == null -> {
                        Canvas(Modifier.fillMaxWidth().height(52.dp)) {
                            val x = size.width * (1f - kotlin.math.abs((sweep.value * 6f % 2f) - 1f))
                            val glow = Brush.horizontalGradient(
                                listOf(Color.Transparent, RoyalGold.copy(.65f), Color.Transparent),
                                x - 48.dp.toPx(), x + 48.dp.toPx())
                            drawRect(glow)
                            drawLine(RoyalGold, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
                        }
                        Text(if (sweep.value < 1f) "Measuring latency, download and upload…" else "Waiting for the speed server…", color = Color.White)
                    }
                    else -> {
                        val peak = maxOf(sample.downloadMbps, sample.uploadMbps, 0.01f)
                        SpeedReading("Download", sample.downloadMbps, peak)
                        SpeedReading("Upload", sample.uploadMbps, peak)
                        Text("Ping  " + sample.pingMs + " ms", color = RoyalGold, fontWeight = FontWeight.Bold)
                    }
                }
                Row(Modifier.align(Alignment.End)) {
                    if (failure != null) TextButton(onClick = { attempt++ }) { Text("RETRY", color = RoyalGold) }
                    TextButton(onClick = onDismiss) { Text("CLOSE", color = RoyalGold) }
                }
            }
        }
    }
}

@Composable
private fun SpeedReading(label: String, mbps: Float, peak: Float) {
    Text(label, color = Color(0xFFE0C895))
    Text("%.1f Mbps".format(mbps), color = RoyalGold, fontSize = 22.sp, fontWeight = FontWeight.Black)
    LinearProgressIndicator(progress = { mbps / peak }, modifier = Modifier.fillMaxWidth(),
        color = RoyalGold, trackColor = Color.DarkGray)
}
