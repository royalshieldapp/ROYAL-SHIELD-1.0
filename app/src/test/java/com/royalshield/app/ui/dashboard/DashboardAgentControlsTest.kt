package com.royalshield.app.ui.dashboard

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test

class DashboardAgentControlsTest {

    @Test
    fun armedStateDisplaysArmedLabel() {
        val presentation = dashboardAgentControlPresentation(armed = true)

        assertEquals("SYSTEM ARMED", presentation.label)
    }

    @Test
    fun disarmedStateDisplaysDisarmedLabel() {
        val presentation = dashboardAgentControlPresentation(armed = false)

        assertEquals("SYSTEM DISARMED", presentation.label)
    }

    @Test
    fun dashboardUsesAgentCenterWithoutLegacyFloatingControls() {
        val source = File("src/main/java/com/royalshield/app/ui/screens/DashboardScreen.kt").readText()

        assertTrue(source.contains("DashboardAgentCenter("))
        assertTrue(source.contains("onVoiceClick = { showVoiceAssistant = true }"))
        val emergencyControls = source.substringAfter("// EMERGENCY SOS BUTTON").substringBefore("if (showTextAssistant)")
        assertFalse(emergencyControls.contains("contentDescription = \"Text Assistant\""))
        assertFalse(emergencyControls.contains("contentDescription = \"Voice Assistant\""))
        assertFalse(emergencyControls.contains("onClick = { showTextAssistant = true }"))
        assertFalse(emergencyControls.contains("onClick = { showVoiceAssistant = true }"))
        assertTrue(emergencyControls.contains("onClick = onNavigateToSOS"))
        assertFalse(source.contains("onChatClick = { showTextAssistant = true }"))
        assertFalse(source.contains("Floating Chat Button"))
        assertFalse(source.contains("Floating Mic Button"))
    }

    @Test
    fun agentCenterKeepsOnlyDisplayOnlyStatusAndOrbVoiceAction() {
        val controls = File("src/main/java/com/royalshield/app/ui/dashboard/DashboardAgentControls.kt").readText()
        assertTrue(controls.contains("text = presentation.label"))
        assertTrue(controls.contains("onClick = onVoiceClick"))
        assertFalse(controls.contains("onSetArmed"))
        assertFalse(controls.contains("onChatClick"))
        assertFalse(controls.contains("onSetupClick"))
        assertFalse(controls.contains("SECURITY SETUP"))
        assertFalse(controls.contains("confirmDisarm"))
        assertFalse(controls.contains("clickable"))
    }
}
