package com.royalshield.app.billing

import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.ProductDetails
import com.royalshield.app.subscription.SubscriptionTier

/** Google Play's active monthly auto-renewing base plans (not legacy INAPP products). */
object MonthlyPlans {
    const val STARTER = "1starterpack"
    const val GOLD = "gold_pack"
    const val ULTIMATE = "ultimate_pack"
    val basePlans = linkedMapOf(STARTER to "starter-monthly", GOLD to "gold-monthly", ULTIMATE to "3-ultimate-pack")
    val legacyProducts = setOf("lifetime_starter", "lifetime_gold", "lifetime_ultimate", "security_access_099")

    fun tierFor(productId: String?): SubscriptionTier? = when (productId) {
        STARTER, "lifetime_starter", "security_access_099" -> SubscriptionTier.STARTER
        GOLD, "lifetime_gold" -> SubscriptionTier.GOLD
        ULTIMATE, "lifetime_ultimate" -> SubscriptionTier.ULTIMATE
        else -> null
    }

    fun canonicalId(productId: String?): String? = when (tierFor(productId)) {
        SubscriptionTier.STARTER -> STARTER
        SubscriptionTier.GOLD -> GOLD
        SubscriptionTier.ULTIMATE -> ULTIMATE
        else -> null
    }

    fun offer(details: ProductDetails): ProductDetails.SubscriptionOfferDetails? {
        if (details.productType != BillingClient.ProductType.SUBS) return null
        val basePlanId = basePlans[details.productId] ?: return null
        // Select the monthly base-plan offer, not a promotional/trial offer.
        return details.subscriptionOfferDetails?.singleOrNull { offer ->
            offer.basePlanId == basePlanId && offer.offerId == null &&
                offer.pricingPhases.pricingPhaseList.any { phase ->
                    phase.billingPeriod == "P1M" &&
                        phase.recurrenceMode == ProductDetails.RecurrenceMode.INFINITE_RECURRING
                }
        }
    }

    fun monthlyPrice(details: ProductDetails): String? = offer(details)?.pricingPhases?.pricingPhaseList
        ?.singleOrNull { it.billingPeriod == "P1M" && it.recurrenceMode == ProductDetails.RecurrenceMode.INFINITE_RECURRING }
        ?.formattedPrice
}
