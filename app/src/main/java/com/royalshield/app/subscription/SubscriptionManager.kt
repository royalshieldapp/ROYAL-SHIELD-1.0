package com.royalshield.app.subscription

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.ProductDetails
import com.royalshield.app.billing.BillingRepository
import kotlinx.coroutines.flow.StateFlow

class SubscriptionManager(context: Context) {

    // The manager owns the account-bound, time-limited verified entitlement.
    private val billingRepository = BillingRepository(context) { _ -> }

    val currentTier: StateFlow<SubscriptionTier> = billingRepository.currentTier
    val productDetails: StateFlow<List<ProductDetails>> = billingRepository.productDetails
    val purchaseStatus: StateFlow<String?> = billingRepository.purchaseStatus

    init {
        billingRepository.startConnection()
    }

    fun launchPurchaseFlow(activity: Activity, productDetails: ProductDetails) {
        billingRepository.launchBillingFlow(activity, productDetails)
    }

    fun restorePurchases() {
        // Force a re-query from Google Play
        billingRepository.restorePurchases()
    }
    
    fun clearStatus() {
        billingRepository.clearStatus()
    }
    
    // Static singleton accessor for simplicity in this demo context
    companion object {
        @Volatile
        private var INSTANCE: SubscriptionManager? = null

        fun getInstance(context: Context): SubscriptionManager {
            return INSTANCE ?: synchronized(this) {
                SubscriptionManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
