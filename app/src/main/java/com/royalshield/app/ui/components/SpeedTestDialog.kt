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

@Composable
fun SpeedTestDialog(onDismiss: () -> Unit) {
    var attempt by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<NetworkSpeedResult?>(null) }
    var failed by remember { mutableStateOf(false) }

    LaunchedEffect(attempt) {
        failed = false
        try {
            result = NetworkSpeedTestRepository.run()
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            failed = true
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
                    failed -> Text("Could not complete the test. Check your connection or try again later.", color = Color.White)
                    sample == null -> {
                        LinearProgressIndicator(Modifier.fillMaxWidth(), color = RoyalGold, trackColor = Color.DarkGray)
                        Text("Measuring latency, download and upload…", color = Color.White)
                    }
                    else -> {
                        val peak = maxOf(sample.downloadMbps, sample.uploadMbps, 0.01f)
                        SpeedReading("Download", sample.downloadMbps, peak)
                        SpeedReading("Upload", sample.uploadMbps, peak)
                        Text("Ping  " + sample.pingMs + " ms", color = RoyalGold, fontWeight = FontWeight.Bold)
                    }
                }
                Row(Modifier.align(Alignment.End)) {
                    if (failed) TextButton(onClick = { attempt++ }) { Text("RETRY", color = RoyalGold) }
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
