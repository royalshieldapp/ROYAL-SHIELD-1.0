package com.royalshield.app.features.smarthome.domain

import com.royalshield.app.data.db.ActionType
import com.royalshield.app.data.db.TriggerType

enum class OrbIntentKind {
    CREATE_RULE_PREVIEW,
    SHOW_CAMERAS,
    QUERY_EVENTS,
    UNKNOWN
}

data class ParsedAutomationIntent(
    val kind: OrbIntentKind,
    val rawText: String,
    val suggestedTitle: String,
    val triggerType: TriggerType? = null,
    val actionType: ActionType? = null,
    val requiresUserConfirmation: Boolean = true,
    val requiresEnhancedAuth: Boolean = false,
    val explanation: String
)

/**
 * Translates natural-language Spanish/English Orb requests into validated,
 * reviewable automation intents. Never executes arbitrary commands directly.
 */
object OrbAutomationParser {
    fun parse(input: String): ParsedAutomationIntent {
        val text = input.trim().lowercase()
        return when {
            text.containsAny("camara", "cámara", "camera", "cameras", "cámaras") &&
                text.containsAny("muestra", "ver", "show", "available", "disponible") ->
                ParsedAutomationIntent(
                    kind = OrbIntentKind.SHOW_CAMERAS,
                    rawText = input,
                    suggestedTitle = "Show available cameras",
                    requiresUserConfirmation = false,
                    explanation = "Opens the Surveillance view to inspect authorized cameras only."
                )

            text.containsAny("anoche", "sucedió", "sucedio", "pasó", "paso", "last night", "happened", "history", "historial") ->
                ParsedAutomationIntent(
                    kind = OrbIntentKind.QUERY_EVENTS,
                    rawText = input,
                    suggestedTitle = "Review recent home events",
                    requiresUserConfirmation = false,
                    explanation = "Opens chronological History filtered to recent verified events."
                )

            text.containsAny("salga", "salgo", "leave", "away") &&
                text.containsAny("vigilancia", "surveillance", "camera", "camara", "cámara", "alarma") ->
                ParsedAutomationIntent(
                    kind = OrbIntentKind.CREATE_RULE_PREVIEW,
                    rawText = input,
                    suggestedTitle = "Enable surveillance when leaving home",
                    triggerType = TriggerType.LOCATION_EXIT,
                    actionType = ActionType.TOGGLE_CAMERAS,
                    requiresUserConfirmation = true,
                    explanation = "Preview rule: IF leaving home THEN enable Away surveillance."
                )

            text.containsAny("luz", "luces", "light", "lights") &&
                text.containsAny("movimiento", "motion") ->
                ParsedAutomationIntent(
                    kind = OrbIntentKind.CREATE_RULE_PREVIEW,
                    rawText = input,
                    suggestedTitle = "Turn on lights on motion",
                    triggerType = TriggerType.TIME_SCHEDULE,
                    actionType = ActionType.ALERT_PROMPT,
                    requiresUserConfirmation = true,
                    explanation = "Preview rule: IF motion detected in schedule window THEN turn on selected lights."
                )

            text.containsAny("puerta", "door") &&
                text.containsAny("abre", "open", "abierta", "avísame", "avisame", "notify", "alert") ->
                ParsedAutomationIntent(
                    kind = OrbIntentKind.CREATE_RULE_PREVIEW,
                    rawText = input,
                    suggestedTitle = "Alert when door opens",
                    triggerType = TriggerType.TIME_SCHEDULE,
                    actionType = ActionType.ALERT_PROMPT,
                    requiresUserConfirmation = true,
                    explanation = "Preview rule: IF door contact opens while working THEN send priority notification."
                )

            text.containsAny("desactiva", "apaga alarma", "unlock", "abre cerradura", "disarm") ->
                ParsedAutomationIntent(
                    kind = OrbIntentKind.CREATE_RULE_PREVIEW,
                    rawText = input,
                    suggestedTitle = "Sensitive security action",
                    triggerType = TriggerType.LOCATION_ENTER,
                    actionType = ActionType.ALERT_PROMPT,
                    requiresUserConfirmation = true,
                    requiresEnhancedAuth = true,
                    explanation = "Sensitive actions (disarm/unlock) require biometric confirmation and manual review."
                )

            else ->
                ParsedAutomationIntent(
                    kind = OrbIntentKind.UNKNOWN,
                    rawText = input,
                    suggestedTitle = "Unrecognized automation request",
                    requiresUserConfirmation = true,
                    explanation = "Describe a trigger and action (e.g., 'Activa la vigilancia cuando salga de casa')."
                )
        }
    }

    private fun String.containsAny(vararg tokens: String): Boolean =
        tokens.any { this.contains(it) }
}
