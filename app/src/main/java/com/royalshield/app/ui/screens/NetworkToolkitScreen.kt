package com.royalshield.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import com.royalshield.app.ui.components.MatrixRainBackground
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.royalshield.app.features.networktools.NetworkToolkitViewModel
import com.royalshield.app.ui.components.SpeedTestDialog
import com.royalshield.app.ui.theme.RoyalGold
import com.royalshield.app.ui.theme.RoyalText

private data class NetworkTool(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val action: NetworkAction
)

private enum class NetworkAction { HEALTH, SPEED, DNS, DHCP, PING, TRACE, DNS_BENCHMARK, WIFI, PORTS, ROUTER, CAMERAS }

@Composable
fun NetworkToolkitScreen(onBack: () -> Unit) {
    val vm: NetworkToolkitViewModel = viewModel()
    val state by vm.uiState.collectAsState()
    val context = LocalContext.current
    var inputAction by remember { mutableStateOf<NetworkAction?>(null) }
    var confirmationAction by remember { mutableStateOf<NetworkAction?>(null) }
    var pendingHost by remember { mutableStateOf("") }
    var showSpeedTest by remember { mutableStateOf(false) }

    val wifiPermissions = remember {
        buildList {
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.NEARBY_WIFI_DEVICES)
        }.toTypedArray()
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (wifiPermissions.all { grants[it] == true || ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }) {
            vm.runWifiScan()
        } else {
            vm.permissionDenied()
        }
    }

    fun startWifiScan() {
        if (wifiPermissions.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }) {
            vm.runWifiScan()
        } else {
            permissionLauncher.launch(wifiPermissions)
        }
    }

    val connectivity = remember { listOf(
        NetworkTool("Speed test", "Download, upload & ping", Icons.Default.Speed, NetworkAction.SPEED),
        NetworkTool("DNS benchmark", "Google & Cloudflare", Icons.Default.Dns, NetworkAction.DNS_BENCHMARK),
        NetworkTool("TCP ping", "Response time", Icons.Default.NetworkPing, NetworkAction.PING),
        NetworkTool("Traceroute", "Network path", Icons.Default.Route, NetworkAction.TRACE),
        NetworkTool("DNS lookup", "IPv4 & IPv6 addresses", Icons.Default.Search, NetworkAction.DNS),
        NetworkTool("Network info", "Gateway, IP & DNS", Icons.Default.Router, NetworkAction.DHCP),
        NetworkTool("Wi-Fi scanner", "Signal & security", Icons.Default.WifiFind, NetworkAction.WIFI)
    ) }
    val security = remember { listOf(
        NetworkTool("Open ports", "Authorized devices only", Icons.Default.LockOpen, NetworkAction.PORTS),
        NetworkTool("Router audit", "Local gateway checks", Icons.Default.Router, NetworkAction.ROUTER),
        NetworkTool("Camera discovery", "Possible devices on your network", Icons.Default.Videocam, NetworkAction.CAMERAS)
    ) }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val density = LocalDensity.current
        val columns = (maxWidth.value / (164f * density.fontScale.coerceAtLeast(1f))).toInt().coerceIn(1, 4)
        key(maxWidth, maxHeight) {
            MatrixRainBackground(color = RoyalGold, fontSize = with(density) { 12.dp.toPx() }, columnWidthDp = 17)
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .46f)))
        Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.border(1.dp, RoyalGold.copy(.6f), RoundedCornerShape(24.dp))) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = RoyalGold)
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("ROYAL SHIELD", fontFamily = RoyalText, color = Color(0xFFE9C577), fontSize = 10.sp, letterSpacing = 3.sp, fontWeight = FontWeight.Bold)
                    Text("NETWORK TOOLKIT", fontFamily = RoyalText, color = RoyalGold, fontSize = 21.sp, fontWeight = FontWeight.Black)
                }
            }
            val health by vm.health.collectAsState()
            LaunchedEffect(vm) { vm.refreshHealth() }
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(18.dp)).background(Color(0xED14120C))
                    .clickable(enabled = !state.isRunning) { vm.runHealthCheck() }.padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("HEALTH CHECK", color = RoyalGold, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().height(30.dp).clip(RoundedCornerShape(15.dp))
                    .background(Color(0xFF403925)), contentAlignment = Alignment.Center) {
                    Box(Modifier.align(Alignment.CenterStart).fillMaxHeight()
                        .fillMaxWidth((health ?: 0) / 100f).background(RoyalGold))
                    Text(health?.let { "$it%" } ?: "Unavailable",
                        modifier = Modifier.background(Color(0xEF14120C), RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp), color = Color.White, fontWeight = FontWeight.Bold)
                }
                Text("Internet capability + Android validation · Tap to refresh", color = Color.LightGray, fontSize = 11.sp)
            }
            ToolSection("CONNECTIVITY", connectivity, columns, state.isRunning) { action ->
                when (action) {
                    NetworkAction.HEALTH -> vm.runHealthCheck()
                    NetworkAction.SPEED -> showSpeedTest = true
                    NetworkAction.DNS, NetworkAction.PING, NetworkAction.TRACE, NetworkAction.DNS_BENCHMARK -> inputAction = action
                    NetworkAction.DHCP -> vm.readDhcpInfo()
                    NetworkAction.WIFI -> startWifiScan()
                    else -> Unit
                }
            }
            Spacer(Modifier.height(18.dp))
            ToolSection("NETWORK SECURITY", security, columns, state.isRunning) { action ->
                when (action) {
                    NetworkAction.PORTS -> inputAction = action
                    NetworkAction.ROUTER, NetworkAction.CAMERAS -> confirmationAction = action
                    else -> Unit
                }
            }
        }

        if (state.isRunning) {
            Surface(
                color = Color.Black.copy(alpha = 0.72f),
                modifier = Modifier.fillMaxSize()
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    CircularProgressIndicator(color = RoyalGold)
                    Spacer(Modifier.height(14.dp))
                    Text("Running diagnostic…", color = RoyalGold)
                }
            }
        }
    }

    if (showSpeedTest) SpeedTestDialog { showSpeedTest = false }

    inputAction?.let { action ->
        val title = when (action) {
            NetworkAction.DNS -> "DNS Lookup"
            NetworkAction.PING -> "TCP Ping"
            NetworkAction.TRACE -> "Traceroute"
            NetworkAction.DNS_BENCHMARK -> "DNS Benchmark"
            NetworkAction.PORTS -> "Authorized Port Scan"
            else -> "Network Target"
        }
        HostInputDialog(title, if (action == NetworkAction.PORTS) "CONTINUE" else "RUN", onDismiss = { inputAction = null }) { host ->
            inputAction = null
            if (action == NetworkAction.PORTS) {
                pendingHost = host
                confirmationAction = NetworkAction.PORTS
            } else {
                when (action) {
                    NetworkAction.DNS -> vm.runDnsLookup(host)
                    NetworkAction.PING -> vm.runPing(host)
                    NetworkAction.TRACE -> vm.runTraceroute(host)
                    NetworkAction.DNS_BENCHMARK -> { pendingHost = host; vm.runDnsBenchmark(host) }
                    else -> Unit
                }
            }
        }
    }

    confirmationAction?.let { action ->
        val (title, message) = when (action) {
            NetworkAction.PORTS -> "Confirm authorization" to "I own or have explicit permission to scan $pendingHost. The scan is limited to common TCP ports."
            NetworkAction.ROUTER -> "Audit your router" to "Run a non-exploit configuration audit against this Wi-Fi network's local gateway?"
            NetworkAction.CAMERAS -> "Scan your local network" to "Confirm that you own or administer this network. Royal Shield will check local addresses for typical camera ports without accessing video."
            else -> "Confirm" to "Continue with this diagnostic?"
        }
        AlertDialog(
            onDismissRequest = { confirmationAction = null },
            containerColor = Color(0xFF12100C),
            title = { Text(title, color = RoyalGold) },
            text = { Text(message, color = Color.White) },
            dismissButton = { TextButton(onClick = { confirmationAction = null }) { Text("CANCEL", color = Color(0xFFE9C577)) } },
            confirmButton = {
                TextButton(onClick = {
                    confirmationAction = null
                    when (action) {
                        NetworkAction.PORTS -> vm.runPortScan(pendingHost)
                        NetworkAction.ROUTER -> vm.runRouterAudit()
                        NetworkAction.CAMERAS -> vm.runCameraDiscovery()
                        else -> Unit
                    }
                }) { Text("I CONFIRM", color = RoyalGold) }
            }
        )
    }

    state.result?.let { result ->
        AlertDialog(
            onDismissRequest = vm::clearResult,
            containerColor = Color(0xFF12100C),
            title = { Text(result.title, color = if (result.success) RoyalGold else Color(0xFFFF6B6B)) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) { result.lines.forEach { Text(it, color = Color.White) } }
            },
            dismissButton = {
                if (result.title == "DNS Benchmark") {
                    TextButton(onClick = { vm.runDnsBenchmark(pendingHost) }) { Text("RETRY", color = RoyalGold) }
                }
            },
            confirmButton = { TextButton(onClick = vm::clearResult) { Text("CLOSE", color = RoyalGold) } }
        )
    }
}

@Composable
private fun ToolSection(
    title: String,
    tools: List<NetworkTool>,
    columns: Int,
    isRunning: Boolean,
    onAction: (NetworkAction) -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, fontFamily = RoyalText, color = RoyalGold, fontWeight = FontWeight.Black, fontSize = 14.sp, letterSpacing = 1.sp)
            HorizontalDivider(Modifier.weight(1f), color = RoyalGold.copy(.42f))
        }
        tools.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { tool ->
                    ToolkitCard(tool, Modifier.weight(1f).fillMaxHeight(), !isRunning) { onAction(tool.action) }
                }
            }
        }
    }
}

@Composable
private fun ToolkitCard(tool: NetworkTool, modifier: Modifier, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    val highlight = Color(0xFFFFE7A2)
    val rim = Brush.linearGradient(listOf(highlight, RoyalGold, Color(0xFF805916), RoyalGold))
    Column(
        modifier.clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xEC211B0D), Color(0xF3070707))))
            .border(1.5.dp, rim, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.fillMaxWidth().height(78.dp).drawBehind {
                val radius = 32.dp.toPx()
                drawCircle(Brush.radialGradient(listOf(RoyalGold.copy(.28f), Color.Transparent), center, radius * 1.8f), radius * 1.8f)
                drawCircle(rim, radius, style = Stroke(1.2.dp.toPx()))
                drawCircle(RoyalGold.copy(.25f), radius + 5.dp.toPx(), style = Stroke(.8.dp.toPx()))
            },
            contentAlignment = Alignment.Center
        ) {
            Icon(tool.icon, null, tint = RoyalGold, modifier = Modifier.size(36.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(tool.title.uppercase(), fontFamily = RoyalText, color = RoyalGold, fontSize = 13.sp, lineHeight = 16.sp,
            fontWeight = FontWeight.Black, modifier = Modifier.fillMaxWidth())
        Text(tool.description, color = Color(0xFFE0C895), fontSize = 12.sp, lineHeight = 16.sp,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
    }
}

@Composable
private fun HostInputDialog(title: String, actionLabel: String, onDismiss: () -> Unit, onRun: (String) -> Unit) {
    var host by remember(title) { mutableStateOf("example.com") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF12100C),
        title = { Text(title, color = RoyalGold) },
        text = {
            OutlinedTextField(
                value = host,
                onValueChange = { host = it.take(253) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = RoyalGold, focusedLabelColor = RoyalGold, cursorColor = RoyalGold,
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                    unfocusedLabelColor = RoyalGold, focusedSupportingTextColor = Color.LightGray,
                    unfocusedSupportingTextColor = Color.LightGray
                ),
                label = { Text("Hostname or IPv4") },
                supportingText = { Text("Do not enter a URL path or credentials") },
                singleLine = true
            )
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL", color = Color(0xFFE9C577)) } },
        confirmButton = { TextButton(onClick = { onRun(host.trim()) }, enabled = host.isNotBlank()) { Text(actionLabel, color = RoyalGold) } }
    )
}
