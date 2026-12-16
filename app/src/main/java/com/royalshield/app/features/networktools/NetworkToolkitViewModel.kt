package com.royalshield.app.features.networktools

import android.annotation.SuppressLint
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.system.measureTimeMillis

data class NetworkToolResult(val title: String, val lines: List<String>, val success: Boolean, val healthPercent: Int? = null)

internal fun benchmarkDnsError(body: String): String? {
    val json = runCatching { com.google.gson.JsonParser.parseString(body).asJsonObject }
        .getOrNull() ?: return "Invalid DNS response"
    return runCatching {
        when (val code = json.get("Status").asInt) {
            0 -> if (json.getAsJsonArray("Answer")?.any {
                val record = it.asJsonObject
                record.get("type").asInt == 1 && record.get("data").asString.split('.').let { parts ->
                    parts.size == 4 && parts.all { part -> part.toIntOrNull() in 0..255 }
                }
            } == true) null else "No IPv4 record"
            3 -> "Domain not found"
            else -> "DNS status $code"
        }
    }.getOrElse { "Invalid DNS response" }
}

private object NetworkDiagnosticsRepository {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val commonPorts = linkedMapOf(
        20 to "FTP data", 21 to "FTP", 22 to "SSH", 23 to "Telnet", 25 to "SMTP",
        53 to "DNS", 80 to "HTTP", 110 to "POP3", 143 to "IMAP", 443 to "HTTPS",
        445 to "SMB", 554 to "RTSP", 587 to "SMTP TLS", 631 to "IPP", 993 to "IMAPS",
        995 to "POP3S", 1883 to "MQTT", 3389 to "RDP", 5000 to "Web service",
        8000 to "Camera/web", 8080 to "HTTP alternate", 8443 to "HTTPS alternate", 8899 to "Camera service"
    )

    fun healthCheck(context: Context): NetworkToolResult {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = manager.activeNetwork
            ?: return NetworkToolResult("Health Check", listOf("No active network connection"), false)
        val capabilities = manager.getNetworkCapabilities(network)
            ?: return NetworkToolResult("Health Check", listOf("Unable to read network capabilities"), false)
        val hasInternet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val validated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val metered = !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        val transport = when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Other"
        }
        return NetworkToolResult(
            "Health Check",
            listOf(
                "Transport: $transport",
                "Internet capability: ${yesNo(hasInternet)}",
                "Connection validated by Android: ${yesNo(validated)}",
                "Metered network: ${yesNo(metered)}"
            ),
            validated && hasInternet,
            listOf(hasInternet, validated).count { it } * 50
        )
    }

    fun dhcpInfo(context: Context): NetworkToolResult {
        val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = connectivity.activeNetwork
            ?: return NetworkToolResult("Network Configuration", listOf("No active network connection"), false)
        val properties = connectivity.getLinkProperties(network)
            ?: return NetworkToolResult("Network Configuration", listOf("Network configuration unavailable"), false)
        val addresses = properties.linkAddresses.map { it.address.hostAddress.orEmpty() }
        val gateways = properties.routes.filter { it.isDefaultRoute }.mapNotNull { it.gateway?.hostAddress }
        val dns = properties.dnsServers.mapNotNull { it.hostAddress }
        return NetworkToolResult(
            "Network Configuration",
            buildList {
                add("Interfaz: ${properties.interfaceName ?: "Desconocida"}")
                addAll(addresses.map { "Local IP: $it" })
                addAll(gateways.map { "Gateway: $it" })
                addAll(dns.map { "DNS: $it" })
                if (properties.domains != null) add("Domain: ${properties.domains}")
            },
            addresses.isNotEmpty()
        )
    }

    suspend fun dnsLookup(host: String): NetworkToolResult = withContext(Dispatchers.IO) {
        val cleanHost = validatedHost(host)
        val started = System.nanoTime()
        val addresses = InetAddress.getAllByName(cleanHost).mapNotNull { it.hostAddress }.distinct()
        val elapsed = (System.nanoTime() - started) / 1_000_000
        NetworkToolResult(
            "DNS Lookup",
            listOf("Host: $cleanHost", "Time: ${elapsed.coerceAtLeast(1)} ms") + addresses.map { "Address: $it" },
            addresses.isNotEmpty()
        )
    }

    suspend fun ping(host: String): NetworkToolResult = withContext(Dispatchers.IO) {
        val cleanHost = validatedHost(host)
        val address = InetAddress.getByName(cleanHost)
        val ports = listOf(443, 80)
        val samples = ports.associateWith { port ->
            (1..3).mapNotNull {
                runCatching {
                    measureTimeMillis {
                        Socket().use { socket -> socket.connect(InetSocketAddress(address, port), 2_500) }
                    }
                }.getOrNull()
            }
        }
        val successful = samples.filterValues { it.isNotEmpty() }
        if (successful.isEmpty()) {
            NetworkToolResult(
                "TCP Ping",
                listOf("Host: $cleanHost", "IP: ${address.hostAddress}", "No TCP response on ports 443 or 80"),
                false
            )
        } else {
            val best = successful.minBy { (_, values) -> values.average() }
            NetworkToolResult(
                "TCP Ping",
                listOf(
                    "Host: $cleanHost",
                    "IP: ${address.hostAddress}",
                    "Port: ${best.key}",
                    "Average: ${best.value.average().toInt()} ms",
                    "Successful attempts: ${best.value.size}/3"
                ),
                true
            )
        }
    }

    suspend fun traceroute(host: String): NetworkToolResult = withContext(Dispatchers.IO) {
        val cleanHost = validatedHost(host)
        val pingBinary = "/system/bin/ping"
        val lines = mutableListOf("Destination: $cleanHost")
        var reached = false
        for (ttl in 1..15) {
            val process = runCatching {
                ProcessBuilder(pingBinary, "-c", "1", "-W", "1", "-t", ttl.toString(), cleanHost)
                    .redirectErrorStream(true)
                    .start()
            }.getOrElse {
                return@withContext NetworkToolResult(
                    "Traceroute",
                    listOf("Traceroute is not available on this device"),
                    false
                )
            }
            val finished = process.waitFor(2, TimeUnit.SECONDS)
            if (!finished) process.destroy()
            val output = runCatching { process.inputStream.bufferedReader().readText() }.getOrDefault("")
            val hop = Regex("(?i)(?:from|From)\\s+([^\\s:]+)").find(output)?.groupValues?.get(1)
            lines += "$ttl  ${hop ?: "*"}"
            if (output.contains("bytes from", ignoreCase = true) && !output.contains("exceeded", ignoreCase = true)) {
                reached = true
                break
            }
        }
        NetworkToolResult("Traceroute", lines, reached)
    }

    suspend fun dnsBenchmark(host: String): NetworkToolResult = withContext(Dispatchers.IO) {
        val cleanHost = validatedHost(host)
        val encoded = URLEncoder.encode(cleanHost, Charsets.UTF_8.name())
        val providers = listOf(
            "Cloudflare" to "https://cloudflare-dns.com/dns-query?name=$encoded&type=A",
            "Google" to "https://dns.google/resolve?name=$encoded&type=A",
        )
        val ranked = providers.map { (name, url) ->
            async {
                val started = System.nanoTime()
                val issue = try {
                    val request = Request.Builder().url(url).header("Accept", "application/dns-json")
                        .header("Cache-Control", "no-cache").build()
                    httpClient.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) "HTTP ${response.code}"
                        else benchmarkDnsError(response.peekBody(65536).string())
                    }
                } catch (_: java.net.SocketTimeoutException) {
                    "Resolver timed out"
                } catch (_: java.net.UnknownHostException) {
                    "Cannot resolve provider hostname"
                } catch (_: javax.net.ssl.SSLException) {
                    "TLS verification failed"
                } catch (_: java.io.IOException) {
                    "Resolver unreachable"
                }
                Triple(name, (System.nanoTime() - started) / 1_000_000, issue)
            }
        }.awaitAll().sortedBy { if (it.third == null) it.second else Long.MAX_VALUE }
        NetworkToolResult(
            "DNS Benchmark",
            listOf("HTTPS lookup: $cleanHost") + ranked.map { (name, ms, issue) ->
                "$name: " + (issue ?: "$ms ms")
            },
            ranked.any { it.third == null }
        )
    }

    @SuppressLint("MissingPermission")
    suspend fun wifiScan(context: Context): NetworkToolResult {
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        if (!wifi.isWifiEnabled) return NetworkToolResult("Wi-Fi Scanner", listOf("Wi-Fi is disabled"), false)
        val freshResults = withTimeoutOrNull(7_000) { awaitWifiScan(context.applicationContext, wifi) }
        val results = (freshResults ?: wifi.scanResults).distinctBy { it.BSSID }.sortedByDescending { it.level }
        val lines = results.take(25).map { result ->
            val ssid = result.SSID.ifBlank { "Hidden network" }
            val security = securityLabel(result)
            "$ssid · ${result.level} dBm · $security"
        }
        return NetworkToolResult(
            "Wi-Fi Scanner",
            if (lines.isEmpty()) listOf("No networks detected. Enable location and try again.") else lines,
            lines.isNotEmpty()
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun awaitWifiScan(context: Context, wifi: WifiManager): List<ScanResult> =
        suspendCancellableCoroutine { continuation ->
            var receiver: BroadcastReceiver? = null
            fun unregister() {
                receiver?.let { runCatching { context.unregisterReceiver(it) } }
                receiver = null
            }
            receiver = object : BroadcastReceiver() {
                override fun onReceive(receivingContext: Context?, intent: Intent?) {
                    unregister()
                    if (continuation.isActive) continuation.resume(wifi.scanResults)
                }
            }
            val filter = IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION") context.registerReceiver(receiver, filter)
            }
            continuation.invokeOnCancellation { unregister() }
            if (!wifi.startScan()) {
                unregister()
                if (continuation.isActive) continuation.resume(wifi.scanResults)
            }
        }

    suspend fun portScan(host: String): NetworkToolResult = withContext(Dispatchers.IO) {
        val cleanHost = validatedHost(host)
        val address = InetAddress.getByName(cleanHost)
        val open = scanPorts(address.hostAddress ?: cleanHost, commonPorts.keys.toList(), 450)
        NetworkToolResult(
            "Authorized Port Scan",
            listOf("Host: $cleanHost", "IP: ${address.hostAddress}") +
                if (open.isEmpty()) listOf("No common open TCP ports detected")
                else open.map { "Puerto $it: ${commonPorts[it] ?: "Servicio desconocido"}" },
            true
        )
    }

    suspend fun routerAudit(context: Context): NetworkToolResult = withContext(Dispatchers.IO) {
        val gateway = gatewayAddress(context)
            ?: return@withContext NetworkToolResult("Router Security Audit", listOf("Wi-Fi gateway unavailable"), false)
        val ports = listOf(21, 22, 23, 53, 80, 443, 5000, 8080, 8443)
        val open = scanPorts(gateway, ports, 500)
        val findings = mutableListOf("Router: $gateway")
        when {
            23 in open -> findings += "HIGH: Telnet (23) is exposed; please disable it"
            else -> findings += "OK: Telnet (23) is not exposed"
        }
        if (21 in open) findings += "HIGH: FTP (21) is exposed; use encrypted administration"
        if (80 in open && 443 !in open && 8443 !in open) findings += "MEDIUM: HTTP panel without HTTPS detected"
        if (443 in open || 8443 in open) findings += "Administrative HTTPS detected"
        if (22 in open) findings += "INFO: SSH (22) is accessible on local network"
        if (open.isEmpty()) findings += "No common administrative TCP services detected"
        findings += "Check firmware, administrative password, WPS, and remote access manually"
        NetworkToolResult("Router Security Audit", findings, 21 !in open && 23 !in open)
    }

    suspend fun cameraDiscovery(context: Context): NetworkToolResult = withContext(Dispatchers.IO) {
        val prefix = localIpv4Prefix(context)
            ?: return@withContext NetworkToolResult("Camera Discovery", listOf("Unable to determine Wi-Fi subnet"), false)
        val ownIp = deviceIpv4(context)
        val ports = listOf(554, 8000, 8080, 8899)
        val semaphore = Semaphore(32)
        val devices = coroutineScope {
            (1..254).map { suffix ->
                async {
                    semaphore.withPermit {
                        val host = "$prefix.$suffix"
                        if (host == ownIp) null else {
                            val open = scanPorts(host, ports, 180)
                            if (open.isEmpty()) null else host to open
                        }
                    }
                }
            }.awaitAll().filterNotNull()
        }
        val lines = if (devices.isEmpty()) {
            listOf("No typical camera services detected in $prefix.0/24")
        } else {
            listOf("Potential devices; confirm each before taking action:") + devices.take(30).map { (host, open) ->
                "$host · ports ${open.joinToString()}"
            }
        }
        NetworkToolResult("Camera Discovery", lines, true)
    }

    private suspend fun scanPorts(host: String, ports: List<Int>, timeoutMs: Int): List<Int> = coroutineScope {
        val semaphore = Semaphore(12)
        ports.map { port ->
            async(Dispatchers.IO) {
                semaphore.withPermit { if (isPortOpen(host, port, timeoutMs)) port else null }
            }
        }.awaitAll().filterNotNull().sorted()
    }

    private fun isPortOpen(host: String, port: Int, timeoutMs: Int): Boolean = runCatching {
        Socket().use { it.connect(InetSocketAddress(host, port), timeoutMs) }
        true
    }.getOrDefault(false)

    private fun gatewayAddress(context: Context): String? {
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        @Suppress("DEPRECATION") val gateway = wifi.dhcpInfo?.gateway ?: return null
        return ipv4(gateway).takeUnless { it == "0.0.0.0" }
    }

    private fun deviceIpv4(context: Context): String? {
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        @Suppress("DEPRECATION") val ip = wifi.dhcpInfo?.ipAddress ?: return null
        return ipv4(ip).takeUnless { it == "0.0.0.0" }
    }

    private fun localIpv4Prefix(context: Context): String? = deviceIpv4(context)?.substringBeforeLast('.')

    private fun ipv4(value: Int): String = listOf(
        value and 0xff,
        value shr 8 and 0xff,
        value shr 16 and 0xff,
        value shr 24 and 0xff
    ).joinToString(".")

    private fun securityLabel(result: ScanResult): String {
        val caps = result.capabilities.uppercase()
        return when {
            "WPA3" in caps || "SAE" in caps -> "WPA3"
            "WPA2" in caps || "RSN" in caps -> "WPA2"
            "WPA" in caps -> "WPA"
            "WEP" in caps -> "WEP (insecure)"
            else -> "Open"
        }
    }

    private fun validatedHost(host: String): String {
        val cleanHost = host.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore('/')
            .substringBefore(':')
            .trimEnd('.')
        require(cleanHost.matches(Regex("^[A-Za-z0-9.-]{1,253}$"))) { "Enter a valid hostname or IPv4" }
        require(!cleanHost.contains("..") && cleanHost.split('.').none { it.isBlank() }) { "Invalid hostname" }
        return cleanHost
    }

    private fun yesNo(value: Boolean) = if (value) "Yes" else "No"
}

data class NetworkToolkitUiState(val isRunning: Boolean = false, val result: NetworkToolResult? = null)

class NetworkToolkitViewModel(application: Application) : AndroidViewModel(application) {
    private val _uiState = MutableStateFlow(NetworkToolkitUiState())
    val uiState: StateFlow<NetworkToolkitUiState> = _uiState.asStateFlow()

    private val _health = MutableStateFlow<Int?>(null)
    val health = _health.asStateFlow()
    fun refreshHealth() {
        _health.value = NetworkDiagnosticsRepository.healthCheck(getApplication()).healthPercent
    }
    fun runHealthCheck() = runLocal { NetworkDiagnosticsRepository.healthCheck(getApplication()).also { _health.value = it.healthPercent } }
    fun readDhcpInfo() = runLocal { NetworkDiagnosticsRepository.dhcpInfo(getApplication()) }
    fun runDnsLookup(host: String) = runDiagnostic("DNS Lookup") { NetworkDiagnosticsRepository.dnsLookup(host) }
    fun runPing(host: String) = runDiagnostic("TCP Ping") { NetworkDiagnosticsRepository.ping(host) }
    fun runTraceroute(host: String) = runDiagnostic("Traceroute") { NetworkDiagnosticsRepository.traceroute(host) }
    fun runDnsBenchmark(host: String) = runDiagnostic("DNS Benchmark") { NetworkDiagnosticsRepository.dnsBenchmark(host) }
    fun runWifiScan() = runDiagnostic("Wi-Fi Scanner") { NetworkDiagnosticsRepository.wifiScan(getApplication()) }
    fun runPortScan(host: String) = runDiagnostic("Authorized Port Scan") { NetworkDiagnosticsRepository.portScan(host) }
    fun runRouterAudit() = runDiagnostic("Router Security Audit") { NetworkDiagnosticsRepository.routerAudit(getApplication()) }
    fun runCameraDiscovery() = runDiagnostic("Camera Discovery") { NetworkDiagnosticsRepository.cameraDiscovery(getApplication()) }

    fun permissionDenied() {
        _uiState.value = NetworkToolkitUiState(
            result = NetworkToolResult("Wi-Fi Scanner", listOf("Nearby devices and location permission required"), false)
        )
    }

    private fun runDiagnostic(title: String, block: suspend () -> NetworkToolResult) {
        if (_uiState.value.isRunning) return
        viewModelScope.launch {
            _uiState.value = NetworkToolkitUiState(isRunning = true)
            _uiState.value = runCatching { block() }.fold(
                onSuccess = { NetworkToolkitUiState(result = it) },
                onFailure = {
                    NetworkToolkitUiState(
                        result = NetworkToolResult(title, listOf(it.message ?: "Diagnostic failed"), false)
                    )
                }
            )
        }
    }

    fun clearResult() { _uiState.value = NetworkToolkitUiState() }

    private fun runLocal(block: () -> NetworkToolResult) {
        if (_uiState.value.isRunning) return
        viewModelScope.launch {
            _uiState.value = NetworkToolkitUiState(isRunning = true)
            _uiState.value = runCatching { block() }.fold(
                onSuccess = { NetworkToolkitUiState(result = it) },
                onFailure = { NetworkToolkitUiState(result = NetworkToolResult("Network Toolkit", listOf("Unable to read network"), false)) }
            )
        }
    }
}
