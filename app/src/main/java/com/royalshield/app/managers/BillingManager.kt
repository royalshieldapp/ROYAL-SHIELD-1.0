
package com.royalshield.app.managers

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.*
import com.royalshield.app.billing.MonthlyPlans
import com.royalshield.app.billing.BillingVerificationResult
import com.royalshield.app.billing.BillingVerificationDecision
import com.royalshield.app.billing.BillingVerifier
import com.royalshield.app.billing.RenderBillingVerifier
import com.google.firebase.auth.FirebaseAuth
import com.royalshield.app.subscription.EntitlementStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Manager for Google Play Billing
 * Loads the three monthly subscription plans and restores verified legacy purchases.
 */
class BillingManager(
    private val context: Context,
    private val billingVerifier: BillingVerifier = RenderBillingVerifier(),
) : PurchasesUpdatedListener {

    private var billingClient: BillingClient? = null
    private val scope = CoroutineScope(Dispatchers.Main)
    private var expiryJob: Job? = null
    private val authListener = FirebaseAuth.AuthStateListener {
        refreshCachedAccess()
        if (_billingConnectionReady.value && it.currentUser != null) restorePurchases()
    }


    private val _billingConnectionReady = MutableStateFlow(false)
    val billingConnectionReady: StateFlow<Boolean> = _billingConnectionReady.asStateFlow()

    private val _purchaseState = MutableStateFlow<PurchaseState>(PurchaseState.Idle)
    val purchaseState: StateFlow<PurchaseState> = _purchaseState.asStateFlow()

    private val _hasPremiumAccess = MutableStateFlow(
        EntitlementStore.DEV_SUPERPOWERS || PreferencesManager.getPurchasedPack() != null
    )
    val hasPremiumAccess: StateFlow<Boolean> = _hasPremiumAccess.asStateFlow()

    private val _currentProduct = MutableStateFlow<String?>(
        if (EntitlementStore.DEV_SUPERPOWERS) PRODUCT_ULTIMATE else MonthlyPlans.canonicalId(PreferencesManager.getPurchasedPack())
    )
    val currentProduct: StateFlow<String?> = _currentProduct.asStateFlow()

    companion object {
        private const val TAG = "BillingManager"

        // Product IDs (must match Google Play Console)
        const val PRODUCT_SECURITY_ACCESS = "security_access_099"
        const val PRODUCT_STARTER = MonthlyPlans.STARTER
        const val PRODUCT_GOLD = MonthlyPlans.GOLD
        const val PRODUCT_ULTIMATE = MonthlyPlans.ULTIMATE

    }

    sealed class PurchaseState {
        object Idle : PurchaseState()
        object Loading : PurchaseState()
        data class Success(val productId: String) : PurchaseState()
        data class Error(val message: String) : PurchaseState()
        object Cancelled : PurchaseState()
    }

    /**
     * Initializes the billing client
     */
    fun initialize(onReady: () -> Unit = {}) {
        if (billingClient != null) { if (_billingConnectionReady.value) onReady(); return }
        FirebaseAuth.getInstance().addAuthStateListener(authListener)
        billingClient = BillingClient.newBuilder(context)
            .setListener(this)
            .enablePendingPurchases(
                PendingPurchasesParams.newBuilder()
                    .enableOneTimeProducts()
                    .build()
            )
            .build()

        billingClient?.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    _billingConnectionReady.value = true
                    Log.d(TAG, "Billing client connected")
                    // Check existing purchases
                    queryPurchases()
                    onReady()
                } else {
                    _billingConnectionReady.value = false
                    Log.e(TAG, "Error connecting billing: ${billingResult.debugMessage}")
                }
            }

            override fun onBillingServiceDisconnected() {
                _billingConnectionReady.value = false
                Log.w(TAG, "Billing service disconnected; reconnecting")
                billingClient?.startConnection(this)
            }
        })
    }

    /**
     * Checks if the user has premium access (purchase or Duo Shield)
     * DEV MODE: Always returns true for full access
     */
    suspend fun checkPremiumAccess(): Boolean {
        if (EntitlementStore.DEV_SUPERPOWERS) return true
        refreshCachedAccess()
        return _hasPremiumAccess.value
    }

    /**
     * Queries available products
     */
    suspend fun queryProducts(): List<com.royalshield.app.models.ProductInfo> {
        return try {
            if (billingClient == null) {
                initialize()
            }
            val ready = _billingConnectionReady.value ||
                withTimeoutOrNull(5_000L) {
                    _billingConnectionReady.first { it }
                    true
                } == true
            if (!ready) {
                Log.e(TAG, "Google Play Billing was not ready before the catalog timeout")
                return emptyList()
            }

            val params = QueryProductDetailsParams.newBuilder()
                .setProductList(MonthlyPlans.basePlans.keys.map { id ->
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(id).setProductType(BillingClient.ProductType.SUBS).build()
                }).build()
            val response = billingClient?.queryProductDetails(params)
            if (response?.billingResult?.responseCode != BillingClient.BillingResponseCode.OK) {
                Log.w(TAG, "Play subscription catalog unavailable: ${response?.billingResult?.responseCode}")
                return emptyList()
            }
            response.productDetailsList.orEmpty().mapNotNull { detail ->
                val price = MonthlyPlans.monthlyPrice(detail) ?: return@mapNotNull null
                com.royalshield.app.models.ProductInfo(
                    id = detail.productId, title = detail.name, description = detail.description,
                    price = "$price / month", originalDetails = detail
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error querying products", e)
            emptyList()
        }
    }

    /**
     * Launches the purchase flow
     */
    fun launchPurchaseFlow(activity: Activity, productInfo: com.royalshield.app.models.ProductInfo) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null) {
            _purchaseState.value = PurchaseState.Error("Authentication required")
            return
        }
        val productDetails = productInfo.originalDetails
        if (productDetails == null) {
            _purchaseState.value = PurchaseState.Error("Product details not available")
            return
        }

        val offer = MonthlyPlans.offer(productDetails)
        if (offer == null || productInfo.id != productDetails.productId || !_billingConnectionReady.value) {
            _purchaseState.value = PurchaseState.Error("Monthly plan unavailable. Refresh Google Play.")
            return
        }
        _purchaseState.value = PurchaseState.Loading
        val productDetailsParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(productDetails)
            .setOfferToken(offer.offerToken)
            .build()

        val productDetailsParamsList = listOf(productDetailsParams)

        val billingFlowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(productDetailsParamsList)
            .setObfuscatedAccountId(BillingVerificationDecision.obfuscatedAccountId(uid))
            .build()

        // Until explicit Play subscription replacement is implemented, do not
        // create a second monthly subscription for a customer with one already.
        val client = billingClient
        if (client == null) {
            _purchaseState.value = PurchaseState.Error("Google Play unavailable")
            return
        }
        client.queryPurchasesAsync(QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS).build()) { result, existing ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK ||
                FirebaseAuth.getInstance().currentUser?.uid != uid) {
                _purchaseState.value = PurchaseState.Error("Could not check current subscriptions. Try again.")
                return@queryPurchasesAsync
            }
            if (existing.any { purchase -> purchase.products.any { it in MonthlyPlans.basePlans } &&
                    purchase.purchaseState in listOf(Purchase.PurchaseState.PURCHASED, Purchase.PurchaseState.PENDING) }) {
                _purchaseState.value = PurchaseState.Error("You already have an active or pending plan. Manage your subscription in Google Play or restore purchases.")
                return@queryPurchasesAsync
            }
            val launched = client.launchBillingFlow(activity, billingFlowParams)
            if (launched.responseCode != BillingClient.BillingResponseCode.OK) {
                _purchaseState.value = PurchaseState.Error(launched.debugMessage ?: "Google Play unavailable")
            }
        }
    }

    /**
     * Callback when a purchase is updated
     */
    override fun onPurchasesUpdated(
        billingResult: BillingResult,
        purchases: MutableList<Purchase>?
    ) {
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                if (purchases.isNullOrEmpty()) _purchaseState.value = PurchaseState.Error("No purchase returned by Google Play")
                purchases?.forEach { purchase ->
                    handlePurchase(purchase)
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _purchaseState.value = PurchaseState.Cancelled
                Log.d(TAG, "Purchase cancelled by the user")
            }
            else -> {
                _purchaseState.value = PurchaseState.Error(
                    billingResult.debugMessage ?: "Unknown error"
                )
                Log.e(TAG, "Purchase error: ${billingResult.debugMessage}")
            }
        }
    }

    /**
     * Processes a purchase
     */
    private fun handlePurchase(purchase: Purchase) {
        if (purchase.purchaseState != Purchase.PurchaseState.PURCHASED) {
            _purchaseState.value = PurchaseState.Error("Payment pending. Access will activate after Google Play confirms payment.")
            return
        }
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        verifyAndAcknowledge(purchase, uid) { verified, _ ->
            if (verified != null) {
                grantVerifiedPurchase(verified.first, verified.second, uid)
            } else {
                _purchaseState.value = PurchaseState.Error("Purchase could not be verified. Retry Restore Purchases.")
            }
        }
    }

    private fun verifyAndAcknowledge(
        purchase: Purchase, uid: String,
        onComplete: (Pair<String, BillingVerificationResult.Verified>?, Boolean) -> Unit,
    ) {
        val id = purchase.products.singleOrNull()
        if (id == null || MonthlyPlans.tierFor(id) == null || purchase.purchaseState != Purchase.PurchaseState.PURCHASED) {
            onComplete(null, true); return
        }
        billingVerifier.verify(purchase) { result ->
            val verified = result as? BillingVerificationResult.Verified
            if (verified == null || verified.tier != MonthlyPlans.tierFor(id) ||
                FirebaseAuth.getInstance().currentUser?.uid != uid ||
                (id in MonthlyPlans.basePlans && (verified.expiresAtMillis ?: 0L) <= System.currentTimeMillis())) {
                onComplete(null, (result as? BillingVerificationResult.Rejected)?.definitive == true)
            } else if (purchase.isAcknowledged || verified.acknowledged) {
                onComplete(id to verified, false)
            } else {
                val client = billingClient
                if (client == null) { onComplete(null, false); return@verify }
                client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder()
                    .setPurchaseToken(purchase.purchaseToken).build()) { response ->
                    onComplete(if (response.responseCode == BillingClient.BillingResponseCode.OK) id to verified else null, false)
                }
            }
        }
    }

    private fun grantVerifiedPurchase(id: String, verified: BillingVerificationResult.Verified, uid: String) {
        if (FirebaseAuth.getInstance().currentUser?.uid != uid) return
        PreferencesManager.savePurchasedPack(id, uid, verified.expiresAtMillis)
        _currentProduct.value = MonthlyPlans.canonicalId(id)
        refreshCachedAccess()
        _purchaseState.value = PurchaseState.Success(id)
    }

    private fun refreshCachedAccess() {
        val id = PreferencesManager.getPurchasedPack()
        _currentProduct.value = MonthlyPlans.canonicalId(id)
        _hasPremiumAccess.value = EntitlementStore.DEV_SUPERPOWERS || id != null
        expiryJob?.cancel()
        val expiry = PreferencesManager.purchasedPackExpiryMillis()
        if (id != null && expiry != null && expiry < Long.MAX_VALUE) {
            expiryJob = scope.launch {
                delay((expiry - System.currentTimeMillis()).coerceAtLeast(0L) + 1)
                refreshCachedAccess()
                restorePurchases()
            }
        }
    }

    /** Reconcile both product types; legacy access is never offered for purchase. */
    fun restorePurchases(onComplete: (Boolean, String?) -> Unit = { _, _ -> }) {
        val client = billingClient
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (client == null || !_billingConnectionReady.value || uid == null) {
            onComplete(false, null); return
        }
        client.queryPurchasesAsync(QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS).build()) { subResult, subs ->
            client.queryPurchasesAsync(QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.INAPP).build()) legacyQuery@ { legacyResult, legacy ->
                if (subResult.responseCode != BillingClient.BillingResponseCode.OK ||
                    legacyResult.responseCode != BillingClient.BillingResponseCode.OK ||
                    FirebaseAuth.getInstance().currentUser?.uid != uid) {
                    onComplete(false, null); return@legacyQuery
                }
                val candidates = (subs.filter { it.products.singleOrNull()?.let(MonthlyPlans.basePlans::containsKey) == true } +
                    legacy.filter { it.products.singleOrNull()?.let(MonthlyPlans.legacyProducts::contains) == true })
                    .filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
                    .distinctBy { it.purchaseToken }
                    .sortedByDescending { MonthlyPlans.tierFor(it.products.singleOrNull())?.rank ?: 0 }
                if (candidates.isEmpty()) {
                    PreferencesManager.clearPurchasedPack()
                    _hasPremiumAccess.value = false
                    _currentProduct.value = null
                    onComplete(false, null)
                } else {
                    // Verify the highest tier first. Never grant based on a local receipt alone.
                    var transientFailure = false
                    fun verifyNext(index: Int) {
                        if (FirebaseAuth.getInstance().currentUser?.uid != uid) {
                            onComplete(false, null); return
                        }
                        if (index >= candidates.size) {
                            // Only an authoritative absence/rejection revokes a still-unexpired cache.
                            if (!transientFailure) PreferencesManager.clearPurchasedPack()
                            refreshCachedAccess()
                            onComplete(false, null); return
                        }
                        verifyAndAcknowledge(candidates[index], uid) { verified, definitive ->
                            if (verified != null) {
                                val cached = PreferencesManager.getPurchasedPack()
                                val cachedRank = MonthlyPlans.tierFor(cached)?.rank ?: 0
                                if (!transientFailure || cachedRank <= verified.second.tier.rank) {
                                    grantVerifiedPurchase(verified.first, verified.second, uid)
                                }
                                onComplete(true, PreferencesManager.getPurchasedPack())
                            } else {
                                transientFailure = transientFailure || !definitive
                                verifyNext(index + 1)
                            }
                        }
                    }
                    verifyNext(0)
                }
            }
        }
    }

    private fun queryPurchases() = restorePurchases()

    /**
     * Releases resources
     */
    fun release() {
        _billingConnectionReady.value = false
        FirebaseAuth.getInstance().removeAuthStateListener(authListener)
        expiryJob?.cancel()
        billingClient?.endConnection()
        billingClient = null
    }
}
