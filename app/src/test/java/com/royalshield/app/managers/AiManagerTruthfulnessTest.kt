package com.royalshield.app.managers

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiManagerTruthfulnessTest {
    @Test
    fun unavailableProviderDoesNotReturnSyntheticSecurityAssessment() {
        val result = unavailableAiResult()
        assertFalse(result.contains("System Integrity Verified"))
        assertTrue(result.contains("unavailable", ignoreCase = true))
    }
}
