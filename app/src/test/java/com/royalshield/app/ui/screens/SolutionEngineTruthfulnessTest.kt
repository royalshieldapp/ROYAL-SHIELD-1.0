package com.royalshield.app.ui.screens

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SolutionEngineTruthfulnessTest {
    @Test
    fun absentTelemetryNeverProducesNominalOrFixedCopy() {
        val state = solutionEngineUnavailablePresentation()
        assertTrue(state.contains("UNAVAILABLE"))
        assertFalse(state.contains("100% nominal", ignoreCase = true))
    }

    @Test
    fun unverifiedNodesArePresentedAsUnavailable() {
        assertTrue(solutionEngineNodeStatusPresentation(NodeStatus.UNAVAILABLE).contains("UNAVAILABLE"))
    }

    @Test
    fun guidanceServiceDoesNotClaimItIsOnlineBeforeARequest() {
        val presentation = solutionEngineGuidanceServicePresentation()

        assertTrue(presentation.contains("checked on request", ignoreCase = true))
        assertFalse(presentation.equals("Online", ignoreCase = true))
    }

    @Test
    fun guidancePipelineDoesNotClaimItCheckedDeviceContext() {
        val stages = solutionEngineGuidanceStages()

        assertTrue(stages.any { it.contains("reported", ignoreCase = true) })
        assertFalse(stages.any { it.contains("device context", ignoreCase = true) })
    }
}
