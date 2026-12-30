package com.royalshield.app.billing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BillingCatalogPolicyTest {

    @Test
    fun disconnected_client_waits_instead_of_presenting_local_prices() {
        val result = BillingCatalogPolicy.evaluate(
            isBillingReady = false,
            returnedProductIds = emptySet(),
        )

        assertEquals(BillingCatalogState.WaitingForPlay, result)
    }

    @Test
    fun empty_play_catalog_is_reported_as_unavailable() {
        val result = BillingCatalogPolicy.evaluate(
            isBillingReady = true,
            returnedProductIds = emptySet(),
        )

        assertTrue(result is BillingCatalogState.Unavailable)
        val message = (result as BillingCatalogState.Unavailable).message
        assertTrue(message.contains("Google Play"))
        assertTrue(message.contains("internal testing"))
    }

    @Test
    fun catalog_is_ready_when_every_required_plan_is_returned_by_play() {
        val result = BillingCatalogPolicy.evaluate(
            isBillingReady = true,
            returnedProductIds = setOf(
                "1starterpack",
                "gold_pack",
                "ultimate_pack",
            ),
        )

        assertEquals(BillingCatalogState.Ready, result)
    }

    @Test
    fun partial_catalog_keeps_returned_products_available() {
        val result = BillingCatalogPolicy.evaluate(
            isBillingReady = true,
            returnedProductIds = setOf("1starterpack"),
        )

        assertEquals(BillingCatalogState.Ready, result)
    }

    @Test
    fun legacy_products_are_not_offered_in_monthly_catalog() {
        assertTrue(BillingCatalogPolicy.evaluate(true, setOf("lifetime_gold")) is BillingCatalogState.Unavailable)
        assertEquals("gold-monthly", MonthlyPlans.basePlans["gold_pack"])
        assertEquals("3-ultimate-pack", MonthlyPlans.basePlans["ultimate_pack"])
    }
}
