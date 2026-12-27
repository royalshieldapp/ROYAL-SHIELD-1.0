package com.royalshield.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.royalshield.app.managers.BillingManager
import com.royalshield.app.ui.components.DidAgentDialog
import com.royalshield.app.ui.navigation.RoyalShieldNavGraph
import com.royalshield.app.ui.screens.PhoneAuthScreen
import com.royalshield.app.ui.screens.RegistrationScreen
import com.royalshield.app.ui.theme.Royal_shieldTheme
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidScreenCaptureTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun captureAccountAndAgent() {
        var page by mutableStateOf("splash")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Royal_shieldTheme {
                when (page) {
                    "splash" -> SplashScreen(onTimeout = {})
                    "registration" -> RegistrationScreen(onRegistrationSuccess = {}, onNavigateToPhoneAuth = {})
                    "phone" -> PhoneAuthScreen(onBack = {}, onAuthSuccess = {})
                    "agent" -> DidAgentDialog(onDismiss = {}, onVoiceCommand = {})
                }
            }
        }
        for ((route, name) in listOf(
            "splash" to "00-splash",
            "registration" to "08-registro",
            "phone" to "10-verificacion-telefono",
            "agent" to "11-royal-shield-ai",
        )) {
            compose.runOnUiThread { page = route }
            compose.mainClock.advanceTimeBy(640)
            capture(name)
        }
    }

    @Test
    fun captureEditorRoutes() {
        lateinit var navigate: (String) -> Unit
        compose.setContent {
            val context = LocalContext.current
            val nav = rememberNavController()
            navigate = { nav.navigate(it) { popUpTo(nav.graph.startDestinationId) { inclusive = true } } }
            val billing = androidx.compose.runtime.remember(context) { BillingManager(context) }
            Royal_shieldTheme {
                RoyalShieldNavGraph(nav, billing, showAds = false, onTriggerSOS = {})
            }
        }
        val routes = listOf(
            "marketplace", "profile", "subscription", "gallery", "loyalty", "advanced_settings",
            "file_scan", "phishing_detector", "business", "ai_hub", "ai_neural_hub",
            "ai_script_lab", "courses", "business_dashboard", "reports_center",
            "security_agent_setup", "compliance_monitor", "audit_logs", "policy_manager",
            "xdr_dashboard", "contacts", "vpn?openSettings=false", "timeline", "system_status",
            "sound_detection", "security_camera", "solution_engine", "solution_engine_grid",
            "voice_scam", "referral", "ir_hub", "intel_hub", "network_toolkit", "settings",
        )
        for (route in routes) {
            compose.runOnUiThread { navigate(route) }
            compose.waitForIdle()
            capture("route-" + route.substringBefore('?'))
        }
    }

    private fun capture(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.waitForIdleSync()
        val image = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        val folder = File(instrumentation.targetContext.cacheDir, "royal-shield-hd").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { output ->
            check(image.compress(Bitmap.CompressFormat.PNG, 100, output))
        }
        image.recycle()
    }
}
