package com.royalshield.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.royalshield.app.ui.theme.Royal_shieldTheme
import com.royalshield.app.managers.PreferencesManager
import kotlinx.coroutines.launch

class SecurityActivity : LocalizedActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PreferencesManager.init(this)
        setContent {
            Royal_shieldTheme {
                SecurityDashboard()
            }
        }
    }
}

object NeonGoldTheme {
    val bg = Brush.radialGradient(
        colors = listOf(Color(0xFF1B1B1F), Color(0xFF0A0A0A)),
        center = androidx.compose.ui.geometry.Offset(200f, -100f),
        radius = 1200f
    )
    val surface = Color(0xFF121216)
    val surface2 = Color(0xFF090A0C)
    val text = Color(0xFFF8FAFC)
    val muted = Color(0xFF64748B)
    val accent = Color(0xFFFFD700)
    val accent2 = Color(0xFFB8860B)
    val danger = Color(0xFFFF3131)
    val panelBorder = Color(0xFF2A2A2A)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecurityDashboard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { VirusTotalRepository() }

    // State
    val initialAction = (context as? android.app.Activity)?.intent?.getStringExtra("action") ?: "filtrar"
    var selectedAction by remember { mutableStateOf(initialAction) }
    
    // Shared State
    var contactInput by remember { mutableStateOf("") }
    var urlResult by remember { mutableStateOf<UrlResult?>(null) }
    var isCheckingUrl by remember { mutableStateOf(false) }

    val scanHistory = remember(context) {
        context.getSharedPreferences("device_scan_history", android.content.Context.MODE_PRIVATE)
    }
    val scanLogs = remember(scanHistory) {
        val saved = scanHistory.getString("entries", null)
        val entries = runCatching { org.json.JSONArray(saved ?: "[]") }
            .getOrElse { org.json.JSONArray() }
        mutableStateListOf<ScanLog>().apply {
            for (index in 0 until entries.length()) {
                val entry = entries.optJSONObject(index) ?: continue
                add(ScanLog(entry.optString("timestamp"), entry.optString("result")))
            }
        }
    }
    fun recordScan(timestamp: String, result: String) {
        scanLogs.add(0, ScanLog(timestamp, result))
        if (scanLogs.size > 50) scanLogs.removeAt(scanLogs.lastIndex)
        val entries = org.json.JSONArray()
        scanLogs.forEach { log ->
            entries.put(org.json.JSONObject().put("timestamp", log.timestamp).put("result", log.result))
        }
        scanHistory.edit().putString("entries", entries.toString()).apply()
    }

    val isArmed = PreferencesManager.isSystemArmed()
    val infiniteTransition = rememberInfiniteTransition(label = "protection_pulse")
    val greenPulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "greenPulseAlpha"
    )
    val protectionStatus = if (isArmed) "ARMED" else "DISARMED"

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        // New Background Image
        androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(id = com.royalshield.app.R.drawable.shield_bg_gold),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {

                IconButton(onClick = { (context as? ComponentActivity)?.finish() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = NeonGoldTheme.text)
                }
                Text(
                    text = if(selectedAction == "denunciar") "Report Incident" else "Security Center",
                    color = NeonGoldTheme.text,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Black
                )
            }

            if (selectedAction == "denunciar") {
                // REPORT INCIDENT UI
                ReportIncidentScreen(
                    onSubmit = { title, desc -> 
                         Toast.makeText(context, "Report submitted: $title", Toast.LENGTH_LONG).show()
                         (context as? android.app.Activity)?.finish()
                    }
                )
            } else {
                // SECURITY TOOLS UI
                
                // Status Card (Gold border & live pulsing indicator)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            BorderStroke(
                                2.dp,
                                if (isArmed) NeonGoldTheme.accent else NeonGoldTheme.danger
                            ),
                            RoundedCornerShape(24.dp)
                        ),
                    colors = CardDefaults.cardColors(containerColor = NeonGoldTheme.surface),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .background(
                                    if (isArmed) Color(0xFF00FF94).copy(alpha = 0.12f + 0.15f * greenPulseAlpha) else NeonGoldTheme.danger.copy(alpha = 0.1f), 
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Shield,
                                contentDescription = null,
                                tint = if (isArmed) Color(0xFF00FF94).copy(alpha = 0.7f + 0.3f * greenPulseAlpha) else NeonGoldTheme.danger,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Protection Status", color = NeonGoldTheme.muted, fontSize = 12.sp)
                                if (isArmed) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .background(Color(0xFF00FF94).copy(alpha = greenPulseAlpha), CircleShape)
                                    )
                                }
                            }
                            Text(
                                text = protectionStatus,
                                color = if (isArmed) Color(0xFF00FF94) else NeonGoldTheme.danger,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Black
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (isArmed) "Active Defenses: Apps • Files • Network" else "Protection Inactive • System Disarmed",
                                color = if (isArmed) Color(0xFF00FF94).copy(alpha = 0.7f) else NeonGoldTheme.danger.copy(alpha = 0.7f),
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                // URL Checker
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(NeonGoldTheme.surface)
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("Analyze Content", color = NeonGoldTheme.text, fontWeight = FontWeight.Bold)
                    
                    OutlinedTextField(
                        value = contactInput,
                        onValueChange = { contactInput = it },
                        placeholder = { Text("Enter URL or Phone...", color = NeonGoldTheme.muted) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.Black.copy(alpha = 0.3f),
                            unfocusedContainerColor = Color.Black.copy(alpha = 0.3f),
                            focusedBorderColor = NeonGoldTheme.accent,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.1f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        )
                    )

                    // CHECK NOW - Custom Gold Button
                    GoldButton(
                        text = "CHECK NOW",
                        isLoading = isCheckingUrl,
                        onClick = {
                            val input = contactInput.trim()
                            if (input.isNotEmpty() && !isCheckingUrl) {
                                isCheckingUrl = true
                                urlResult = null
                                scope.launch {
                                    try {
                                        urlResult = repository.checkUrl(input)
                                    } finally {
                                        isCheckingUrl = false
                                    }
                                }
                            }
                        }
                    )

                    urlResult?.let {
                        Surface(
                            color = if(it.verdict == "safe") Color(0xFF00FF94).copy(alpha = 0.1f) else NeonGoldTheme.danger.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(if(it.verdict == "safe") Icons.Default.Shield else Icons.Default.BugReport, null, tint = if(it.verdict == "safe") Color(0xFF00FF94) else NeonGoldTheme.danger)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text("Detection: ${it.verdict.uppercase()}", fontWeight = FontWeight.Bold, color = Color.White)
                                    Text(it.reason, fontSize = 12.sp, color = Color.LightGray)
                                }
                            }
                        }
                    }
                }


                // App Scan Section
                val isPremium = remember { PreferencesManager.isPremiumUser() }
                var showPaywall by remember { mutableStateOf(false) }

                if (!isPremium) {
                    // Paywall Banner for FREE users
                    com.royalshield.app.ui.components.PaywallBanner(
                        featureName = "Deep Security Scan",
                        onUpgradeClick = {
                            context.startActivity(Intent(context, SubscriptionActivity::class.java))
                        }
                    )
                } else {
                    com.royalshield.app.ui.screens.DeepScanPanel { timestamp, summary ->
                        recordScan(timestamp, summary)
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Device scan history", color = NeonGoldTheme.accent, fontWeight = FontWeight.Bold)
                    if (scanLogs.isEmpty()) {
                        Text("No device scans recorded yet.", color = Color.LightGray)
                    } else {
                        scanLogs.forEach { log ->
                            Text(log.result, color = Color.White)
                            Text(log.timestamp, color = Color.LightGray, fontSize = 12.sp)
                            HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
                        }
                    }
                }

                // Quick Tools (with paywall check for Threat Map)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Update to GoldButton
                    GoldButton("Scan File", Icons.Default.Info, Modifier.weight(1f)) {
                        context.startActivity(Intent(context, FileScanActivity::class.java))
                    }
                    GoldButton("Threat Map", Icons.Default.Public, Modifier.weight(1f)) {
                        if (isPremium) {
                            context.startActivity(Intent(context, CyberThreatMapActivity::class.java))
                        } else {
                            showPaywall = true
                        }
                    }
                }
                
                Spacer(modifier = Modifier.height(12.dp))
                
                // Row 2: Discrete Mode & AI Voice
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                     GoldButton("Discrete Mode", Icons.Default.VisibilityOff, Modifier.weight(1f)) {
                        context.startActivity(Intent(context, DiscreteModeActivity::class.java))
                    }
                    GoldButton("Voice Shield", Icons.Default.RecordVoiceOver, Modifier.weight(1f)) {
                        context.startActivity(Intent(context, VoiceScamActivity::class.java))
                    }
                }
                
                // Row 3: SOS History
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GoldButton("SOS History", Icons.Default.History, Modifier.fillMaxWidth()) {
                        context.startActivity(Intent(context, HistoryActivity::class.java))
                    }
                }
                
                // Paywall Dialog
                if (showPaywall) {
                    com.royalshield.app.ui.components.PaywallDialog(
                        featureName = "Cyber Threat Map",
                        onDismiss = { showPaywall = false },
                        onUpgradeClick = {
                            context.startActivity(Intent(context, SubscriptionActivity::class.java))
                            showPaywall = false
                        }
                    )
                }
            } // End else/main content

            Spacer(modifier = Modifier.height(32.dp))
        }

    }
}

@Composable
fun ReportIncidentScreen(onSubmit: (String, String) -> Unit) {
    Card(
         modifier = Modifier.fillMaxWidth(),
         colors = CardDefaults.cardColors(containerColor = NeonGoldTheme.surface),
         shape = RoundedCornerShape(24.dp)
    ) {
         Column(modifier = Modifier.padding(20.dp)) {
             Text("Submit Security Report", color = NeonGoldTheme.accent, fontWeight = FontWeight.Bold)
             Spacer(modifier = Modifier.height(16.dp))
             
             var reportTitle by remember { mutableStateOf("") }
             var reportDesc by remember { mutableStateOf("") }
             
             OutlinedTextField(
                 value = reportTitle,
                 onValueChange = { reportTitle = it },
                 label = { Text("Incident Title") },
                 modifier = Modifier.fillMaxWidth(),
                 colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NeonGoldTheme.accent,
                    unfocusedBorderColor = Color.White.copy(alpha=0.3f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                 )
             )
             
             Spacer(modifier = Modifier.height(8.dp))
             
             OutlinedTextField(
                 value = reportDesc,
                 onValueChange = { reportDesc = it },
                 label = { Text("Description") },
                 modifier = Modifier.fillMaxWidth().height(120.dp),
                 colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NeonGoldTheme.accent,
                    unfocusedBorderColor = Color.White.copy(alpha=0.3f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                 )
             )
             
             Spacer(modifier = Modifier.height(16.dp))
             
             // Reuse GoldButton here too for consistency? User didn't explicitly ask, but it fits the theme. 
             // Leaving as regular button to stand out as "Submit" vs "Tool" or adapting if requested.
             // User only asked for "Start deep scan", "Scan file", "Threat map", "Discrete", "SOS history".
             Button(
                 onClick = { onSubmit(reportTitle, reportDesc) },
                 modifier = Modifier.fillMaxWidth(),
                 colors = ButtonDefaults.buttonColors(containerColor = NeonGoldTheme.danger)
             ) {
                 Text("SEND REPORT")
             }
         }
    }
}

// Replaced ToolButton with GoldButton logic and renamed or overloaded
@Composable
fun GoldButton(
    text: String,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(60.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        // Background Image
        androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(id = com.royalshield.app.R.drawable.button_gold_bg),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = androidx.compose.ui.layout.ContentScale.FillBounds
        )

        // Content
        if (isLoading) {
            CircularProgressIndicator(color = Color.Black, modifier = Modifier.size(24.dp))
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = Color.Black, modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text,
                    fontWeight = FontWeight.Bold,
                    color = Color.Black,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
        }
    }
}

fun getInstalledApps(context: Context): List<AppInfo> {
    val pm = context.packageManager
    return pm.getInstalledPackages(0).map {
        AppInfo(it.packageName, it.applicationInfo?.sourceDir ?: "", ((it.applicationInfo?.flags ?: 0) and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0)
    }
}

data class AppInfo(val packageName: String, val sourceDir: String, val isSystem: Boolean)

@Preview
@Composable
fun SecurityDashboardPreview() {
    Royal_shieldTheme {
        SecurityDashboard()
    }
}

data class ScanLog(val timestamp: String, val result: String)
