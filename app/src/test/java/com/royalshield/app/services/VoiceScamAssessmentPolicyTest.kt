package com.royalshield.app.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceScamAssessmentPolicyTest {
    @Test
    fun `call assessment is unavailable without a configured real provider`() {
        val result = VoiceScamAssessmentPolicy.assess()

        assertEquals(VoiceScamAssessmentStatus.UNAVAILABLE, result.status)
        assertNull(result.riskScore)
        assertEquals("provider_not_configured", result.reason)
    }
}
