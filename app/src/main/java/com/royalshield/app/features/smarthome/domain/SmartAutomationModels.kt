package com.royalshield.app.features.smarthome.domain

enum class DeviceCapability {
    ON_OFF,
    BRIGHTNESS,
    COLOR_RGB,
    COLOR_TEMPERATURE,
    TEMPERATURE_CONTROL,
    LOCK_CONTROL,
    CAMERA_STREAM,
    TWO_WAY_AUDIO,
    MOTION_SENSOR,
    CONTACT_SENSOR,
    BATTERY_LEVEL,
    ALARM,
    TIMER
}

enum class ExecutionScope(val label: String) {
    LOCAL("Local device"),
    PROVIDER("Connected provider"),
    BACKEND("Royal Shield backend"),
    UNAVAILABLE_OFFLINE("Requires connection")
}

enum class ProviderConnectionState(val label: String) {
    CONNECTED("Connected"),
    AUTHORIZATION_REQUIRED("Authorization required"),
    TOKEN_EXPIRED("Token expired"),
    NOT_CONFIGURED("Not configured"),
    UNAVAILABLE("Unavailable")
}

data class ConnectedProvider(
    val id: String,
    val name: String,
    val state: ProviderConnectionState,
    val supportedCapabilities: Set<DeviceCapability>,
    val lastSyncedAtEpochMs: Long? = null,
    val grantedPermissions: List<String> = emptyList(),
    val diagnosticMessage: String? = null
)

data class SmartHomeProperty(
    val id: String,
    val name: String,
    val rooms: List<SmartRoom> = emptyList()
)

data class SmartRoom(
    val id: String,
    val homeId: String,
    val name: String
)

enum class SurveillanceMode(
    val title: String,
    val description: String,
    val requiresEnhancedAuthToDisable: Boolean
) {
    HOME("Home", "Reduced perimeter monitoring while you are inside.", false),
    AWAY("Away", "Full camera, motion, and entry sensor alerts enabled.", true),
    NIGHT("Night", "Entry doors and exterior motion alerts with quiet daytime suppression.", true),
    VACATION("Vacation", "Extended absence profile with presence simulation support.", true),
    BUSINESS("Business", "After-hours commercial monitoring and entry alerts.", true),
    CUSTOM("Custom", "User-selected devices, schedules, and alert priorities.", false)
}

data class SurveillanceProfile(
    val mode: SurveillanceMode,
    val isEnabled: Boolean = false,
    val motionSensitivity: Float = 0.6f,
    val personDetectionEnabled: Boolean = false,
    val soundDetectionEnabled: Boolean = false,
    val alertCooldownSeconds: Int = 60,
    val retentionDays: Int = 14,
    val priorityAlertsOnly: Boolean = false,
    val includedDeviceIds: Set<String> = emptySet(),
    val scheduleSummary: String = "Always active"
)

data class SurveillanceEvent(
    val id: String,
    val timestampEpochMs: Long,
    val source: String,
    val title: String,
    val severity: String,
    val executionScope: ExecutionScope
)

enum class AutomationConditionOperator {
    AND,
    OR
}

enum class AutomationExecutionStatus {
    PENDING_CONFIRMATION,
    EXECUTED,
    SKIPPED_DUPLICATE,
    SKIPPED_LOOP_GUARD,
    FAILED
}

data class AutomationExecutionRecord(
    val ruleId: String,
    val ruleName: String,
    val timestampEpochMs: Long,
    val status: AutomationExecutionStatus,
    val detail: String,
    val executionScope: ExecutionScope
)

data class SmartScene(
    val id: String,
    val name: String,
    val description: String,
    val deviceCount: Int,
    val requiresEnhancedAuth: Boolean = false
)

enum class SmartAutomationTab(val label: String) {
    FAVORITES("Favorites"),
    DEVICES("Devices"),
    ROUTINES("Routines"),
    SURVEILLANCE("Surveillance"),
    HISTORY("History")
}
