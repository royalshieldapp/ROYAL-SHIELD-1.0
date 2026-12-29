package com.royalshield.app.billing

import com.royalshield.app.subscription.SubscriptionTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BillingVerificationDecisionTest {
    @Test
    fun `grants tier only for ready server verified entitlement`() {
        assertEquals(
            SubscriptionTier.GOLD,
            BillingVerificationDecision.tierFor("READY", true, "GOLD")
        )
    }

    @Test
    fun `does not grant tier for unverified response`() {
        assertNull(BillingVerificationDecision.tierFor("READY", false, "ULTIMATE"))
        assertNull(BillingVerificationDecision.tierFor("UNAVAILABLE", true, "ULTIMATE"))
        assertNull(BillingVerificationDecision.tierFor("READY", true, "UNKNOWN"))
    }

    @Test
    fun `only definitive http statuses reject a purchase`() {
        // Definitive verdicts from the verifier backend.
        assertTrue(BillingVerificationDecision.isDefinitiveHttpStatus(400))
        assertTrue(BillingVerificationDecision.isDefinitiveHttpStatus(409))
        assertTrue(BillingVerificationDecision.isDefinitiveHttpStatus(422))
        // Temporary: backend not deployed yet (404), auth hiccup, rate limit,
        // server errors. These must never revoke granted premium.
        assertEquals(false, BillingVerificationDecision.isDefinitiveHttpStatus(404))
        assertEquals(false, BillingVerificationDecision.isDefinitiveHttpStatus(401))
        assertEquals(false, BillingVerificationDecision.isDefinitiveHttpStatus(429))
        assertEquals(false, BillingVerificationDecision.isDefinitiveHttpStatus(500))
        assertEquals(false, BillingVerificationDecision.isDefinitiveHttpStatus(503))
    }

    @Test
    fun `http failure classification maps to result type`() {
        assertTrue(
            BillingVerificationDecision.failureForHttpStatus(422)
                is BillingVerificationResult.Rejected
        )
        assertTrue(
            BillingVerificationDecision.failureForHttpStatus(404)
                is BillingVerificationResult.TemporarilyUnavailable
        )
        assertTrue(
            BillingVerificationDecision.failureForHttpStatus(503)
                is BillingVerificationResult.TemporarilyUnavailable
        )
    }

    @Test
    fun `account id is a stable hash and never exposes firebase uid`() {
        val uid = "firebase-user-1"
        val hash = BillingVerificationDecision.obfuscatedAccountId(uid)

        assertEquals(64, hash.length)
        assertEquals(hash, BillingVerificationDecision.obfuscatedAccountId(uid))
        assertEquals(false, hash.contains(uid))
    }
}
