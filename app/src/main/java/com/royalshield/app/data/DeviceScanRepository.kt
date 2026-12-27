package com.royalshield.app.data

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal data class PermissionFinding(val label: String, val state: String, val reason: String, val granted: Boolean)
internal data class AppReview(
    val name: String, val id: String, val requested: Int, val findings: List<PermissionFinding>
) {
    val review get() = findings.size >= 2 || findings.any { it.granted }
}

internal data class DeviceReport(val apps: List<AppReview>, val timestamp: String) {
    val flagged = apps.count { it.review }
    val summary = if (apps.isEmpty()) "No eligible apps visible. Nothing checked."
        else "${apps.size} apps checked · $flagged for permission review"
}

internal object DeviceScanRepository {
    private data class Rule(val label: String, val reason: String, val special: Boolean = false)
    private val rules = mapOf(
        "BIND_DEVICE_ADMIN" to Rule("Device admin", "Check device administrator access in Settings.", true),
        "BIND_ACCESSIBILITY_SERVICE" to Rule("Accessibility", "Review enabled services in Accessibility settings.", true),
        "SYSTEM_ALERT_WINDOW" to Rule("Display over apps", "Check which apps can cover other screens.", true),
        "REQUEST_INSTALL_PACKAGES" to Rule("Install apps", "Review permission to install from unknown sources.", true),
        "READ_SMS" to Rule("Read SMS", "Messages can contain private codes."),
        "RECEIVE_SMS" to Rule("Receive SMS", "Incoming messages may contain sensitive information."),
        "READ_CONTACTS" to Rule("Contacts", "Check whether this app needs your address book."),
        "RECORD_AUDIO" to Rule("Microphone", "Check whether audio recording is expected."),
        "CAMERA" to Rule("Camera", "Check whether this app needs photo or video access."),
        "ACCESS_BACKGROUND_LOCATION" to Rule("Background location", "Location may be available when the app is not in use.")
    )

    internal fun analyze(requested: List<String>, grants: List<Boolean?>): List<PermissionFinding> =
        requested.mapIndexedNotNull { index, permission ->
            if (!permission.startsWith("android.permission.")) return@mapIndexedNotNull null
            val rule = rules[permission.removePrefix("android.permission.")] ?: return@mapIndexedNotNull null
            val granted = grants.getOrNull(index)
            val state = when {
                rule.special -> "Check in Settings"
                granted == null -> "Grant unknown"
                granted -> "Granted"
                else -> "Not granted"
            }
            PermissionFinding(rule.label, state, rule.reason, !rule.special && granted == true)
        }.distinctBy { it.label }.sortedByDescending { it.granted }

    suspend fun scan(pm: PackageManager, update: (Int, Int) -> Unit): DeviceReport = withContext(Dispatchers.IO) {
        val packages = pm.getInstalledPackages(PackageManager.GET_PERMISSIONS).filter {
            val info = it.applicationInfo
            info != null && info.flags and ApplicationInfo.FLAG_SYSTEM == 0
        }
        val apps = packages.mapIndexed { index, item ->
            ensureActive()
            val permissions = item.requestedPermissions.orEmpty().toList()
            val grants = (item.requestedPermissionsFlags ?: intArrayOf()).map {
                it and android.content.pm.PackageInfo.REQUESTED_PERMISSION_GRANTED != 0
            }
            val name = runCatching { item.applicationInfo?.loadLabel(pm)?.toString() }.getOrNull()
            val app = AppReview(name ?: item.packageName, item.packageName, permissions.size, analyze(permissions, grants))
            update(index + 1, packages.size)
            app
        }.sortedWith(compareByDescending<AppReview> { it.review }.thenByDescending { it.findings.size }.thenBy { it.name })
        DeviceReport(apps, java.text.DateFormat.getDateTimeInstance().format(java.util.Date()))
    }
}
