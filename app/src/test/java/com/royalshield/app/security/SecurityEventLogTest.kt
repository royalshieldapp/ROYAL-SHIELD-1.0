package com.royalshield.app.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SecurityEventLogTest {
    @Test
    fun `security diagnostics expose event state without personal data`() {
        val diagnostics = listOf(
            SecurityEventLog.locationUpdateReceived(),
            SecurityEventLog.callScreeningStarted(),
            SecurityEventLog.highRiskCallDetected(),
            SecurityEventLog.inviteCreated(),
            SecurityEventLog.inviteClaimed(),
            SecurityEventLog.duoShieldActivated(),
            SecurityEventLog.sosDelivery(success = true),
            SecurityEventLog.riskMapRequested(resolution = 7),
        )

        val forbidden = listOf(
            "+15551234567",
            "friend@example.com",
            "INV123",
            "25.7617",
            "-80.1918",
            "https://maps.google.com",
        )

        forbidden.forEach { personalValue ->
            assertFalse(diagnostics.any { it.contains(personalValue) })
        }
        assertEquals("SOS delivery completed; success=true", diagnostics[6])
        assertEquals("Risk map request started; resolution=7", diagnostics[7])
    }
}
