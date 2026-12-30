package com.royalshield.app.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.ProductDetails
import com.royalshield.app.managers.BillingManager
import com.royalshield.app.subscription.SubscriptionTier
import com.royalshield.app.models.ProductInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.launch

/** Compatibility adapter: catalog, purchase and restoration share BillingManager. */
class BillingRepository(
    context: Context,
    billingVerifier: BillingVerifier = RenderBillingVerifier(),
    private val onTierUpgrade: (SubscriptionTier) -> Unit
) {
    private val manager = BillingManager(context, billingVerifier)
    val billingConnectionState = manager.billingConnectionReady
    private val _productDetails = MutableStateFlow<List<ProductDetails>>(emptyList())
    val productDetails = _productDetails.asStateFlow()
    private val _purchaseStatus = MutableStateFlow<String?>(null)
    val purchaseStatus = _purchaseStatus.asStateFlow()
    private val scope = CoroutineScope(Dispatchers.Main)
    val currentTier = manager.currentProduct.map { MonthlyPlans.tierFor(it) ?: SubscriptionTier.FREE }
        .stateIn(scope, SharingStarted.Eagerly, MonthlyPlans.tierFor(manager.currentProduct.value) ?: SubscriptionTier.FREE)

    companion object {
        const val PRODUCT_STARTER = MonthlyPlans.STARTER
        const val PRODUCT_GOLD = MonthlyPlans.GOLD
        const val PRODUCT_ULTIMATE = MonthlyPlans.ULTIMATE
    }

    fun startConnection() {
        scope.launch {
            manager.purchaseState.collect { state ->
                when (state) {
                    is BillingManager.PurchaseState.Success -> {
                        MonthlyPlans.tierFor(state.productId)?.let(onTierUpgrade)
                        _purchaseStatus.value = "Success"
                    }
                    is BillingManager.PurchaseState.Error -> _purchaseStatus.value = state.message
                    BillingManager.PurchaseState.Loading -> _purchaseStatus.value = "Verifying"
                    BillingManager.PurchaseState.Cancelled -> _purchaseStatus.value = "Cancelled"
                    else -> Unit
                }
            }
        }
        manager.initialize {
            scope.launch { _productDetails.value = manager.queryProducts().mapNotNull { it.originalDetails } }
        }
    }

    fun launchBillingFlow(activity: Activity, productDetails: ProductDetails) {
        val price = MonthlyPlans.monthlyPrice(productDetails) ?: run {
            _purchaseStatus.value = "Monthly plan unavailable"; return
        }
        manager.launchPurchaseFlow(activity, ProductInfo(productDetails.productId, productDetails.name,
            productDetails.description, price, productDetails))
    }

    fun restorePurchases() {
        manager.restorePurchases { ok, _ -> if (!ok) _purchaseStatus.value = "No verified active purchase returned" }
    }

    fun clearStatus() { _purchaseStatus.value = null }
}
