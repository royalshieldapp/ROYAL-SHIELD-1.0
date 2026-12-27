package com.royalshield.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.royalshield.app.GoldButton
import com.royalshield.app.ui.theme.RoyalGold
import com.royalshield.app.ui.viewmodels.DeviceScanViewModel

@Composable
internal fun DeepScanPanel(record: (String, String) -> Unit) {
    val vm: DeviceScanViewModel = viewModel()
    val state by vm.state.collectAsState()
    val context = LocalContext.current
    val report = state.report
    LaunchedEffect(report) {
        if (report != null && vm.takeSummary(report)) record(report.timestamp, report.summary)
    }
    Surface(
        color = Color(0xFF12110E), shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, RoyalGold.copy(.5f)), modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Deep Scan · App permissions", fontWeight = FontWeight.Bold, color = RoyalGold, fontSize = 17.sp)
            Text("Reviews visible non-system apps on this device. Permission findings are not proof of malware.",
                fontSize = 12.sp, color = Color.LightGray)
            if (state.running) {
                if (state.total == 0) {
                    Text("Reading installed apps…", color = RoyalGold)
                    LinearProgressIndicator(Modifier.fillMaxWidth(), color = RoyalGold)
                } else {
                    Text("${state.checked} / ${state.total} apps reviewed", color = RoyalGold)
                    LinearProgressIndicator(progress = { state.checked.toFloat() / state.total },
                        modifier = Modifier.fillMaxWidth(), color = RoyalGold)
                }
            } else {
                GoldButton(if (report == null) "START DEEP SCAN" else "SCAN AGAIN", modifier = Modifier.fillMaxWidth()) { vm.scan() }
            }
            if (state.failed) Text("Unable to read installed apps. Try again.", color = Color.White)
            if (report != null) {
                Text(report.timestamp, color = Color.LightGray, fontSize = 12.sp)
                Text(report.summary, color = RoyalGold, fontWeight = FontWeight.Bold)
                if (report.apps.isEmpty()) return@Column
                val granted = report.apps.sumOf { app -> app.findings.count { it.granted } }
                Text("$granted sensitive grants across all apps", color = Color.White)
                Text("Review priority: a sensitive grant or at least two selected permissions requested. Special access must be checked in Android.",
                    color = Color.LightGray, fontSize = 12.sp)
                var onlyReview by remember(report) { mutableStateOf(report.flagged > 0) }
                var expanded by remember(report) { mutableStateOf<String?>(null) }
                var limit by remember(report, onlyReview) { mutableIntStateOf(6) }
                if (report.flagged > 0) {
                    TextButton(onClick = { onlyReview = !onlyReview }) {
                        Text(if (onlyReview) "Show all apps" else "Show review list only", color = RoyalGold)
                    }
                }
                val apps = if (onlyReview) report.apps.take(report.flagged) else report.apps
                apps.take(limit).forEach { app ->
                    HorizontalDivider(color = RoyalGold.copy(.24f))
                    val open = expanded == app.id
                    Column(Modifier.fillMaxWidth().clickable { expanded = if (open) null else app.id }.padding(vertical = 6.dp)) {
                        Text(app.name, color = Color.White, fontWeight = FontWeight.Bold)
                        Text((if (app.review) "Review" else "No priority flag") + " · " +
                            (if (open) "Hide details −" else "Details +"), color = RoyalGold, fontSize = 12.sp)
                    }
                    if (open) {
                        Text(app.id, color = Color.LightGray, fontSize = 12.sp)
                        Text("${app.requested} requested · ${app.findings.size} sensitive matches", color = Color.White)
                        app.findings.forEach { finding ->
                            Text("${finding.label} · ${finding.state}", color = RoyalGold, fontSize = 13.sp)
                            Text(finding.reason, color = Color.LightGray, fontSize = 12.sp)
                        }
                        TextButton(onClick = {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", app.id, null))
                            runCatching { context.startActivity(intent) }.onFailure {
                                android.widget.Toast.makeText(context, "App settings unavailable", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }) { Text("Android app settings", color = RoyalGold) }
                    }
                }
                if (apps.size > limit) TextButton(onClick = { limit += 6 }) { Text("Show more", color = RoyalGold) }
            }
        }
    }
}
