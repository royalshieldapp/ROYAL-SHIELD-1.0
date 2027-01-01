package com.royalshield.app.features.smarthome.domain

import com.royalshield.app.data.db.ActionType
import com.royalshield.app.data.db.TriggerType

enum class TemplateCategory(val label: String) {
    SECURITY("Security"),
    COMFORT("Comfort"),
    ENERGY("Energy Saving"),
    BUSINESS("Business")
}

data class SmartAutomationTemplate(
    val id: String,
    val title: String,
    val description: String,
    val category: TemplateCategory,
    val triggerType: TriggerType,
    val actionType: ActionType,
    val requirements: List<String>,
    val executionScope: ExecutionScope,
    val requiresEnhancedAuth: Boolean = false,
    val conditionOperator: AutomationConditionOperator = AutomationConditionOperator.AND
)

object AutomationTemplateCatalog {
    val all: List<SmartAutomationTemplate> = listOf(
        // Security (1-10)
        SmartAutomationTemplate("tpl_01", "When I leave home", "Enable Away surveillance and lock alert checks.", TemplateCategory.SECURITY, TriggerType.LOCATION_EXIT, ActionType.TOGGLE_CAMERAS, listOf("Location permission", "Geofence"), ExecutionScope.LOCAL),
        SmartAutomationTemplate("tpl_02", "When I arrive home", "Switch surveillance to Home mode with confirmation.", TemplateCategory.SECURITY, TriggerType.LOCATION_ENTER, ActionType.ALERT_PROMPT, listOf("Location permission", "Geofence"), ExecutionScope.LOCAL, requiresEnhancedAuth = true),
        SmartAutomationTemplate("tpl_03", "Good night", "Activate Night surveillance and silence non-critical alerts.", TemplateCategory.SECURITY, TriggerType.TIME_SCHEDULE, ActionType.TOGGLE_CAMERAS, listOf("Schedule"), ExecutionScope.LOCAL),
        SmartAutomationTemplate("tpl_04", "Good morning", "Show daily status and deactivate night quiet window.", TemplateCategory.SECURITY, TriggerType.TIME_SCHEDULE, ActionType.ALERT_PROMPT, listOf("Schedule"), ExecutionScope.LOCAL),
        SmartAutomationTemplate("tpl_05", "Late-night motion", "Send priority alert on motion after midnight.", TemplateCategory.SECURITY, TriggerType.TIME_SCHEDULE, ActionType.ACTIVATE_ALARM, listOf("Motion sensor or camera"), ExecutionScope.PROVIDER),
        SmartAutomationTemplate("tpl_06", "Person at entrance", "Notify immediately when a person is detected at entry.", TemplateCategory.SECURITY, TriggerType.TIME_SCHEDULE, ActionType.ALERT_PROMPT, listOf("Compatible camera with person detection"), ExecutionScope.PROVIDER),
        SmartAutomationTemplate("tpl_07", "Door open too long", "Alert if a contact sensor remains open past threshold.", TemplateCategory.SECURITY, TriggerType.TIME_SCHEDULE, ActionType.ALERT_PROMPT, listOf("Door contact sensor"), ExecutionScope.PROVIDER),
        SmartAutomationTemplate("tpl_08", "Camera offline", "Notify when an authorized camera loses connection.", TemplateCategory.SECURITY, TriggerType.WIFI_DISCONNECT, ActionType.ALERT_PROMPT, listOf("Connected camera"), ExecutionScope.PROVIDER),
        SmartAutomationTemplate("tpl_09", "Presence simulation", "Schedule connected lights while away.", TemplateCategory.SECURITY, TriggerType.LOCATION_EXIT, ActionType.ALERT_PROMPT, listOf("Connected light"), ExecutionScope.PROVIDER),
        SmartAutomationTemplate("tpl_10", "Vacation mode", "Enable extended absence monitoring profile.", TemplateCategory.SECURITY, TriggerType.LOCATION_EXIT, ActionType.TOGGLE_CAMERAS, listOf("Location permission", "Trusted contact"), ExecutionScope.LOCAL),

        // Comfort & Energy (11-20)
        SmartAutomationTemplate("tpl_11", "Lights on at sunset", "Turn on configured exterior lights at dusk.", TemplateCategory.COMFORT, TriggerType.TIME_SCHEDULE, ActionType.ALERT_PROMPT, listOf("Connected light", "Schedule"), ExecutionScope.PROVIDER),
        SmartAutomationTemplate("tpl_12", "Lights off at sunrise", "Turn off exterior lights at dawn.", TemplateCategory.ENERGY, TriggerType.TIME_SCHEDULE, ActionType.ALERT_PROMPT, listOf("Connected light", "Schedule"), ExecutionScope.PROVIDER),
        SmartAutomationTemplate("tpl_13", "Idle device shutoff", "Turn off plugs with no recent activity.", TemplateCategory.ENERGY, TriggerType.TIME_SCHEDULE, ActionType.ALERT_PROMPT, listOf("Smart plug"), ExecutionScope.PROVIDER),
        SmartAutomationTemplate("tpl_14", "Cool home on arrival", "Adjust thermostat/AC when approaching home.", TemplateCategory.COMFORT, TriggerType.LOCATION_ENTER, ActionType.ALERT_PROMPT, listOf("Thermostat or AC", "Geofence"), ExecutionScope.PROVIDER),
        SmartAutomationTemplate("tpl_15", "AC off when leaving", "Lower HVAC consumption on departure.", TemplateCategory.ENERGY, TriggerType.LOCATION_EXIT, ActionType.ALERT_PROMPT, listOf("Thermostat or AC", "Geofence"), ExecutionScope.PROVIDER),
        SmartAutomationTemplate("tpl_16", "High temperature alert", "Notify if indoor temperature exceeds limit.", TemplateCategory.COMFORT, TriggerType.TIME_SCHEDULE, ActionType.ALERT_PROMPT, listOf("Temperature sensor"), ExecutionScope.PROVIDER),
        SmartAutomationTemplate("tpl_17", "Restricted zone motion", "High-priority alert for restricted area activity.", TemplateCategory.SECURITY, TriggerType.TIME_SCHEDULE, ActionType.ACTIVATE_ALARM, listOf("Motion sensor"), ExecutionScope.PROVIDER),
        SmartAutomationTemplate("tpl_18", "Activate night surveillance", "Enable night mode at configured bedtime.", TemplateCategory.SECURITY, TriggerType.TIME_SCHEDULE, ActionType.TOGGLE_CAMERAS, listOf("Schedule"), ExecutionScope.LOCAL),
        SmartAutomationTemplate("tpl_19", "Disarm with confirmation", "Require biometric/explicit confirmation before disarming.", TemplateCategory.SECURITY, TriggerType.LOCATION_ENTER, ActionType.ALERT_PROMPT, listOf("Biometric auth"), ExecutionScope.LOCAL, requiresEnhancedAuth = true),
        SmartAutomationTemplate("tpl_20", "Low sensor battery", "Warn before a security sensor loses power.", TemplateCategory.SECURITY, TriggerType.BATTERY_LOW, ActionType.ALERT_PROMPT, listOf("Battery-reporting sensor"), ExecutionScope.PROVIDER),

        // Business & Safety (21-30)
        SmartAutomationTemplate("tpl_21", "Business opening", "Prepare office profile and disable after-hours alarm.", TemplateCategory.BUSINESS, TriggerType.TIME_SCHEDULE, ActionType.ALERT_PROMPT, listOf("Business schedule"), ExecutionScope.LOCAL, requiresEnhancedAuth = true),
        SmartAutomationTemplate("tpl_22", "Business closing", "Enable Business surveillance and verify doors.", TemplateCategory.BUSINESS, TriggerType.TIME_SCHEDULE, ActionType.TOGGLE_CAMERAS, listOf("Business schedule"), ExecutionScope.LOCAL),
        SmartAutomationTemplate("tpl_23", "After-hours motion", "Escalate motion alerts outside business hours.", TemplateCategory.BUSINESS, TriggerType.TIME_SCHEDULE, ActionType.ACTIVATE_ALARM, listOf("Motion sensor", "Business schedule"), ExecutionScope.PROVIDER),
        SmartAutomationTemplate("tpl_24", "Connection lost alert", "Notify when critical network link drops.", TemplateCategory.BUSINESS, TriggerType.WIFI_DISCONNECT, ActionType.TOGGLE_VPN, listOf("Network permission"), ExecutionScope.LOCAL),
        SmartAutomationTemplate("tpl_25", "Unknown device alert", "Alert on verified unrecognized device event.", TemplateCategory.SECURITY, TriggerType.WIFI_CONNECT, ActionType.ALERT_PROMPT, listOf("Network scanner"), ExecutionScope.LOCAL),
        SmartAutomationTemplate("tpl_26", "Emergency lighting", "Set connected lights to high brightness on SOS.", TemplateCategory.SECURITY, TriggerType.ROUTE_DEVIATION, ActionType.SEND_SOS, listOf("Connected light", "SOS permission"), ExecutionScope.PROVIDER),
        SmartAutomationTemplate("tpl_27", "Water leak alert", "Priority alert from compatible leak sensor.", TemplateCategory.SECURITY, TriggerType.TIME_SCHEDULE, ActionType.ALERT_PROMPT, listOf("Water leak sensor"), ExecutionScope.PROVIDER),
        SmartAutomationTemplate("tpl_28", "Smoke alert", "Escalate verified smoke detector notification.", TemplateCategory.SECURITY, TriggerType.TIME_SCHEDULE, ActionType.ACTIVATE_ALARM, listOf("Compatible smoke sensor"), ExecutionScope.PROVIDER),
        SmartAutomationTemplate("tpl_29", "Cinema mode", "Dim lights and mute non-critical notifications.", TemplateCategory.COMFORT, TriggerType.BLUETOOTH_CONNECT, ActionType.MUTE_AUDIO, listOf("Connected light"), ExecutionScope.PROVIDER),
        SmartAutomationTemplate("tpl_30", "Energy saver mode", "Disable standby devices and dim active lights.", TemplateCategory.ENERGY, TriggerType.BATTERY_LOW, ActionType.ALERT_PROMPT, listOf("Smart plug or light"), ExecutionScope.LOCAL)
    )

    fun byCategory(category: TemplateCategory): List<SmartAutomationTemplate> =
        all.filter { it.category == category }
}
