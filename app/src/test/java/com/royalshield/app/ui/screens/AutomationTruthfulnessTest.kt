package com.royalshield.app.ui.screens

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutomationTruthfulnessTest {
    @Test
    fun `automation screen is visible but unverified actions fail closed`() {
        val screen = File("src/main/java/com/royalshield/app/ui/screens/AutomationScreen.kt").readText()
        val navigation = File("src/main/java/com/royalshield/app/ui/navigation/Navigation.kt").readText()
        val engine = File("src/main/java/com/royalshield/app/services/AutomationEngine.kt").readText()
        val route = navigation.substringAfter("composable(BottomNavItem.Automation.route)")
            .substringBefore("composable(BottomNavItem.Settings.route)")

        assertFalse(route.contains("FeatureAvailabilityGate"))
        assertTrue(route.contains("availability = featureAvailability.automations"))
        assertTrue(screen.contains("actionsVerified"))
        assertFalse(screen.contains("progress = 0.85f"))
        assertFalse(screen.contains("Route Guard Activated"))
        assertFalse(engine.contains("YOUR_SERVER_PUBLIC_KEY_HERE"))
        assertFalse(engine.contains("demoConfig"))
    }
}
