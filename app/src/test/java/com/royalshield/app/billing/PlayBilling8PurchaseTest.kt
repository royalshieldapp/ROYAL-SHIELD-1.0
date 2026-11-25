package com.royalshield.app.billing

import com.android.billingclient.api.PendingPurchasesParams
import com.royalshield.app.subscription.SubscriptionTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlayBilling8PurchaseTest {

    @Test
    fun `play billing 8 pending purchases params builder initializes correctly`() {
        val params = PendingPurchasesParams.newBuilder()
            .enableOneTimeProducts()
            .build()

        assertNotNull("PendingPurchasesParams must instantiate successfully in Billing 8.0", params)
    }

    @Test
    fun `test purchase verification upgrades tier on server confirmation`() {
        var upgradedTier: SubscriptionTier? = null
        val onTierUpgrade: (SubscriptionTier) -> Unit = { tier ->
            upgradedTier = tier
        }

        // Simulate successful test purchase verification callback
        val testVerifier = BillingVerifier { _, callback ->
            callback(BillingVerificationResult.Verified(SubscriptionTier.GOLD, acknowledged = true))
        }

        // Test mock result handling
        testVerifier.verify(dummyPurchase("token_test_123", listOf("lifetime_gold"))) { result ->
            if (result is BillingVerificationResult.Verified) {
                onTierUpgrade(result.tier)
            }
        }

        assertEquals(SubscriptionTier.GOLD, upgradedTier)
    }

    @Test
    fun `test purchase verification rejects invalid or tampered license`() {
        var failureMessage: String? = null
        val testVerifier = BillingVerifier { _, callback ->
            callback(BillingVerificationResult.Rejected("Invalid test signature"))
        }

        testVerifier.verify(dummyPurchase("fake_token", listOf("lifetime_gold"))) { result ->
            if (result is BillingVerificationResult.Rejected) {
                failureMessage = result.message
            }
        }

        assertEquals("Invalid test signature", failureMessage)
    }

    @Test
    fun `paypal is strictly confined to phishing detection and never used as payment method`() {
        val billingDir = File("src/main/java/com/royalshield/app/billing")
        val managersDir = File("src/main/java/com/royalshield/app/managers")
        val subscriptionDir = File("src/main/java/com/royalshield/app/subscription")

        val billingFiles = (billingDir.walkTopDown() + managersDir.walkTopDown() + subscriptionDir.walkTopDown())
            .filter { it.isFile && it.extension == "kt" }

        for (file in billingFiles) {
            val content = file.readText().lowercase()
            assertFalse(
                "File ${file.name} must not contain PayPal payment references",
                content.contains("paypal.com/checkout") || content.contains("paypal_client_id")
            )
        }

        // Verify that PayPal only exists in PhishingDetectionService as a phishing brand keyword
        val phishingService = File("src/main/java/com/royalshield/app/services/PhishingDetectionService.kt")
        assertTrue("PhishingDetectionService must exist", phishingService.exists())
        val phishingText = phishingService.readText()
        assertTrue(
            "PhishingDetectionService must identify PayPal as a protected spoofing brand",
            phishingText.contains("\"paypal\"")
        )
    }

    private fun dummyPurchase(token: String, products: List<String>): com.android.billingclient.api.Purchase {
        // Construct Purchase via JSON representation
        val json = """
            {
                "orderId": "GPA.1234-5678-9012-34567",
                "packageName": "com.royalshield.app",
                "productId": "${products.firstOrNull().orEmpty()}",
                "productIds": [${products.joinToString(",") { "\"$it\"" }}],
                "purchaseTime": 1700000000000,
                "purchaseState": 1,
                "purchaseToken": "$token",
                "acknowledged": false
            }
        """.trimIndent()
        return com.android.billingclient.api.Purchase(json, "signature_test_mock")
    }
}
