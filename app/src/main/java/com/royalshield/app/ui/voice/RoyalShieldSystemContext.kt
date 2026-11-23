package com.royalshield.app.ui.voice

import android.content.Context
import com.royalshield.app.managers.PreferencesManager
import com.royalshield.app.vpn.VpnManager
import com.royalshield.app.vpn.VpnState
import java.text.Normalizer

data class RealSystemSecurityStatus(
    val isSystemArmed: Boolean,
    val vpnStateDescription: String,
    val isVpnConnected: Boolean,
    val voiceCallsScreened: Int,
    val voiceThreatsBlocked: Int,
    val emergencyContactsCount: Int,
    val userName: String?
)

object RoyalShieldSystemContext {

    /**
     * Inspects actual device and system state using real application services and preferences.
     * Never fabricates security status.
     */
    fun getRealStatus(context: Context): RealSystemSecurityStatus {
        val armed = PreferencesManager.isSystemArmed()
        val vpnState = try {
            VpnManager.getInstance(context).connectionState.value
        } catch (_: Exception) {
            VpnState.Disconnected
        }

        val (vpnDesc, isConnected) = when (vpnState) {
            is VpnState.Connected -> Pair("Conectado y seguro", true)
            is VpnState.Connecting -> Pair("Conectando...", false)
            is VpnState.Disconnecting -> Pair("Desconectando...", false)
            is VpnState.MissingConfig -> Pair("Desconectado (Requiere configuración de perfil)", false)
            is VpnState.PremiumRequired -> Pair("Desconectado (Requiere suscripción activa)", false)
            is VpnState.PermissionRequired -> Pair("Desconectado (Requiere permiso de VPN del sistema)", false)
            is VpnState.Error -> Pair("Desconectado con error: ${vpnState.message}", false)
            is VpnState.Disconnected -> Pair("Desconectado", false)
        }

        val callsScreened = PreferencesManager.getVoiceCallsScreened()
        val threatsBlocked = PreferencesManager.getVoiceThreatsBlocked()
        val emergencyContacts = PreferencesManager.getEmergencyContacts().size
        val userName = PreferencesManager.getUserName()

        return RealSystemSecurityStatus(
            isSystemArmed = armed,
            vpnStateDescription = vpnDesc,
            isVpnConnected = isConnected,
            voiceCallsScreened = callsScreened,
            voiceThreatsBlocked = threatsBlocked,
            emergencyContactsCount = emergencyContacts,
            userName = userName
        )
    }

    /**
     * Formats verified real-time security context for injection into conversational prompts.
     */
    fun formatSystemPromptContext(status: RealSystemSecurityStatus): String {
        val armedText = if (status.isSystemArmed) "ARMADO (Activo y Protegiendo)" else "DESARMADO (Inactivo / En Espera)"
        return """
[ESTADO REAL Y VERIFICADO DE ROYAL SHIELD]:
- Escudo Principal: $armedText
- VPN Royal Shield: ${status.vpnStateDescription}
- Llamadas de voz filtradas: ${status.voiceCallsScreened} (Amenazas bloqueadas: ${status.voiceThreatsBlocked})
- Contactos de emergencia activos: ${status.emergencyContactsCount}
- Usuario: ${status.userName ?: "Usuario"}
REGLA CRÍTICA: Basa tu respuesta sobre el estado o protección ÚNICAMENTE en estos datos reales verificados. NUNCA inventes o simules resultados ni afirmes haber ejecutado acciones de seguridad sin autorización.
        """.trimIndent()
    }

    /**
     * Checks if the user is asking about device protection or system security status.
     * Supports formal Spanish, Cuban colloquial expressions, and English.
     */
    fun isAskingAboutSecurityStatus(query: String): Boolean {
        val normalized = Normalizer.normalize(query, Normalizer.Form.NFD)
            .replace("\\p{InCombiningDiacriticalMarks}+".toRegex(), "")
            .lowercase()
            .trim()

        val securityKeywords = listOf(
            // Spanish formal / general
            "como esta mi proteccion",
            "como esta la proteccion",
            "estado de mi proteccion",
            "estado del sistema",
            "estoy protegido",
            "esta protegido",
            "esta armado",
            "estado de seguridad",
            "como anda la seguridad",
            "como anda mi seguridad",
            "como esta mi seguridad",
            "estado de mi seguridad",
            "dime mi estado",
            "revisa mi proteccion",
            "revisar proteccion",
            "verificar proteccion",
            "mi seguridad",
            "mi proteccion",
            "mi escudo",
            
            // Cuban Spanish colloquial expressions
            "que bola con mi proteccion",
            "que bola con el escudo",
            "que vuelta con mi proteccion",
            "que vuelta con el escudo",
            "como anda la cosa",
            "como va la cosa",
            "oye como esta mi proteccion",
            "dime a ver el escudo",
            "dime a ver la proteccion",
            "como esta el escudo",
            "el bicho",
            "estoy a salvo",
            "como esta todo asere",
            "dime a ver asere",
            "dime a ver",
            "que bola",
            "que vuelta",

            // English
            "how is my protection",
            "is my system armed",
            "system status",
            "protection status",
            "security status",
            "shield status",
            "current security status",
            "how is my security",
            "am i protected",
            "am i safe",
            "check my protection",
            "how is the shield"
        )

        return securityKeywords.any { normalized.contains(it) }
    }

    /**
     * Direct truthful verbal response if offline or as immediate feedback.
     */
    fun generateDirectStatusResponse(status: RealSystemSecurityStatus, isSpanish: Boolean): String {
        return if (isSpanish) {
            val armedStr = if (status.isSystemArmed) "activo y protegiendo tu dispositivo" else "desarmado"
            val vpnStr = if (status.isVpnConnected) "El VPN está conectado y cifrando tu tráfico." else "El VPN está desconectado."
            "Tu escudo Royal Shield está actualmente $armedStr. $vpnStr"
        } else {
            val armedStr = if (status.isSystemArmed) "active and protecting your device" else "disarmed"
            val vpnStr = if (status.isVpnConnected) "The VPN is connected and encrypting your traffic." else "The VPN is disconnected."
            "Your Royal Shield is currently $armedStr. $vpnStr"
        }
    }
}
