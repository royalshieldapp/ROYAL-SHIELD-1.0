package com.royalshield.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.royalshield.app.R
import com.royalshield.app.managers.BillingManager
import com.royalshield.app.ui.components.RoyalGoldButton
import com.royalshield.app.ui.components.RoyalGoldButtonStyle
import com.royalshield.app.ui.theme.RoyalGold
import com.royalshield.app.ui.viewmodels.FileScanViewModel
import com.royalshield.app.ui.viewmodels.ScanState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileScanScreen(
    onBack: () -> Unit,
    billingManager: BillingManager,
    onNavigateToPremium: () -> Unit
) {
    val hasPremium by billingManager.hasPremiumAccess.collectAsState()
    FileScanContent(onBack, onNavigateToPremium, requiresUpgrade = !hasPremium)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FileScanContent(onBack: () -> Unit, onNavigateToPremium: () -> Unit, requiresUpgrade: Boolean = false) {
    val viewModel: FileScanViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val scanState by viewModel.scanState.collectAsState()
    val context = LocalContext.current
    var showUpgradeDialog by remember { mutableStateOf(false) }

    val pickFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let { viewModel.scanFile(context, it) }
    }

    // If threat detected, display full screen visual threat alert matching design
    if (scanState is ScanState.ThreatDetected) {
        ThreatDetectedView((scanState as ScanState.ThreatDetected).message) { viewModel.reset() }
        return
    }
    if (scanState is ScanState.Result && (scanState as ScanState.Result).isThreat) {
        ThreatDetectedView((scanState as ScanState.Result).message) { viewModel.reset() }
        return
    }

    com.royalshield.app.ui.components.RoyalGradientBackground {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("File Scanner") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Image(
                                painter = painterResource(id = R.drawable.btn_back_gold),
                                contentDescription = "Back",
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        titleContentColor = RoyalGold,
                        navigationIconContentColor = RoyalGold
                    )
                )
            },
            containerColor = Color.Transparent
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_automation_bg),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = 0.35f),
                                0.65f to Color.Black.copy(alpha = 0.72f),
                                1.0f to Color.Black.copy(alpha = 0.9f)
                            )
                        )
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    when (val state = scanState) {
                        is ScanState.Idle -> {
                            Image(
                                painter = painterResource(id = R.drawable.scan_files),
                                contentDescription = null,
                                modifier = Modifier.size(120.dp)
                            )
                            Text("Only the SHA-256 fingerprint is sent for a reputation check. The file stays on your device.",
                                color = Color.LightGray, fontSize = 12.sp, modifier = Modifier.fillMaxWidth(.85f))
                            RoyalGoldButton(
                                text = "Select File to Scan",
                                onClick = {
                                    if (!requiresUpgrade) pickFileLauncher.launch("*/*")
                                    else showUpgradeDialog = true
                                },
                                modifier = Modifier.fillMaxWidth(0.85f),
                                height = 54.dp,
                                style = RoyalGoldButtonStyle.PILL
                            )
                        }
                        is ScanState.Scanning -> {
                            val elapsed by viewModel.progress.collectAsState()
                            Icon(Icons.Default.Shield, null, tint = RoyalGold, modifier = Modifier.size(68.dp))
                            val bar = Modifier.fillMaxWidth(.82f).height(10.dp)
                            if (elapsed < 1f) {
                                Text("File review · " + (5 - (elapsed * 5).toInt()) + " s", color = RoyalGold)
                                LinearProgressIndicator(progress = { elapsed }, modifier = bar, color = RoyalGold,
                                    trackColor = Color(0xFF40341D))
                            } else {
                                Text("Waiting for the result…", color = RoyalGold)
                                LinearProgressIndicator(modifier = bar, color = RoyalGold, trackColor = Color(0xFF40341D))
                            }
                        }
                        is ScanState.ThreatDetected -> {
                            ThreatDetectedView(state.message) { viewModel.reset() }
                        }
                        is ScanState.Clean -> {
                            CleanFileView(state.message) { viewModel.reset() }
                        }
                        is ScanState.NotFound -> {
                            NotFoundFileView(state.message) { viewModel.reset() }
                        }
                        is ScanState.Unavailable -> {
                            UnavailableFileView(state.title, state.message) { viewModel.reset() }
                        }
                        is ScanState.Result -> {
                            if (state.isThreat) {
                                ThreatDetectedView(state.message) { viewModel.reset() }
                            } else {
                                CleanFileView(state.message) { viewModel.reset() }
                            }
                        }
                        is ScanState.Error -> {
                            Text(state.error, color = Color.Red, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            Spacer(modifier = Modifier.height(12.dp))
                            RoyalGoldButton(
                                text = "Try Again",
                                onClick = { viewModel.reset() },
                                height = 42.dp,
                                style = RoyalGoldButtonStyle.PILL
                            )
                        }
                    }
                }
            }
        }
    }

    if (showUpgradeDialog) {
        AlertDialog(
            onDismissRequest = { showUpgradeDialog = false },
            containerColor = Color(0xFF1A1A2E),
            title = { Text("PREMIUM REQUIRED", color = RoyalGold, fontWeight = FontWeight.Bold) },
            text = { Text("Deep File Scanning requires a Starter plan or higher.", color = Color.White) },
            confirmButton = {
                RoyalGoldButton(
                    text = "UPGRADE NOW",
                    onClick = {
                        showUpgradeDialog = false
                        onNavigateToPremium()
                    },
                    modifier = Modifier.width(160.dp),
                    height = 46.dp,
                    style = RoyalGoldButtonStyle.PILL
                )
            },
            dismissButton = {
                TextButton(onClick = { showUpgradeDialog = false }) {
                    Text("Not Now", color = Color.Gray)
                }
            }
        )
    }
}

@Composable
fun ThreatDetectedView(message: String, onReset: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.bg_threat_detected),
            contentDescription = "Threat Detected",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Bottom,
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 36.dp, start = 24.dp, end = 24.dp)
        ) {
            if (message.isNotBlank()) {
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.5f)),
                    modifier = Modifier.padding(bottom = 16.dp)
                ) {
                    Text(
                        text = message,
                        color = Color.Cyan,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
            RoyalGoldButton(
                text = "DISMISS & SCAN AGAIN",
                onClick = onReset,
                modifier = Modifier.fillMaxWidth(0.8f),
                height = 50.dp,
                style = RoyalGoldButtonStyle.PILL
            )
        }
    }
}

@Composable
fun CleanFileView(message: String, onReset: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Default.Shield, null, tint = Color.Green, modifier = Modifier.size(120.dp))
        Text("No Threats Found", color = Color.Green, style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.height(8.dp))
        Text(message, color = Color.Gray, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(modifier = Modifier.height(16.dp))
        RoyalGoldButton(
            text = "Scan Another",
            onClick = onReset,
            modifier = Modifier.fillMaxWidth(0.8f),
            height = 50.dp,
            style = RoyalGoldButtonStyle.PILL
        )
    }
}

@Composable
fun NotFoundFileView(message: String, onReset: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 24.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Shield,
            contentDescription = null,
            tint = Color(0xFF00E5FF),
            modifier = Modifier.size(100.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            "HASH NOT IN DATABASE",
            color = Color(0xFF00E5FF),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            message,
            color = Color.LightGray,
            fontSize = 13.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        RoyalGoldButton(
            text = "Scan Another File",
            onClick = onReset,
            modifier = Modifier.fillMaxWidth(0.8f),
            height = 50.dp,
            style = RoyalGoldButtonStyle.PILL
        )
    }
}

@Composable
fun UnavailableFileView(title: String, message: String, onReset: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 24.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Shield,
            contentDescription = null,
            tint = Color(0xFFFF9800),
            modifier = Modifier.size(100.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            title,
            color = Color(0xFFFF9800),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            message,
            color = Color.LightGray,
            fontSize = 13.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        RoyalGoldButton(
            text = "Dismiss",
            onClick = onReset,
            modifier = Modifier.fillMaxWidth(0.8f),
            height = 50.dp,
            style = RoyalGoldButtonStyle.PILL
        )
    }
}
