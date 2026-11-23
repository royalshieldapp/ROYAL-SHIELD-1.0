package com.royalshield.app.services

enum class VoiceScamAssessmentStatus {
    UNAVAILABLE,
}

data class VoiceScamAssessment(
    val status: VoiceScamAssessmentStatus,
    val riskScore: Int?,
    val reason: String,
)

object VoiceScamAssessmentPolicy {
    fun assess(): VoiceScamAssessment = VoiceScamAssessment(
        status = VoiceScamAssessmentStatus.UNAVAILABLE,
        riskScore = null,
        reason = "provider_not_configured",
    )
}
