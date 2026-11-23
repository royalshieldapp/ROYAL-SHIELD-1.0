package com.royalshield.app.security

object SecurityEventLog {
    fun locationUpdateReceived(): String = "Location update received"
    fun locationUpdateReceived(updateCount: Int): String =
        "Location update received; count=$updateCount"
    fun callScreeningStarted(): String = "Incoming call screening started"
    fun highRiskCallDetected(): String = "High-risk call signal detected"
    fun inviteCreated(): String = "Referral invite created"
    fun inviteClaimed(): String = "Referral invite claimed"
    fun duoShieldActivated(): String = "Duo Shield activated"
    fun sosDelivery(success: Boolean): String = "SOS delivery completed; success=$success"
    fun riskMapRequested(resolution: Int): String =
        "Risk map request started; resolution=$resolution"
}
