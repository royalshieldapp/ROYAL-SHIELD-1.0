package com.royalshield.app

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class PostSubscriptionDashboardNavigationTest {

    @Test
    fun premiumPromoContinuesToDashboardAfterSkipOrVerifiedPurchase() {
        val source = File("src/main/java/com/royalshield/app/MainActivity.kt")
            .readText()
            .replace("\r\n", "\n")

        assertTrue(
            source.contains(
                """AppState.PREMIUM_PROMO -> PremiumEliteScreen(
                billingManager = billingManager,
                onContinue = { currentState = AppState.MAIN },
                onPurchaseSuccess = {
                    currentState = AppState.MAIN
                }
            )"""
            )
        )
    }
}
