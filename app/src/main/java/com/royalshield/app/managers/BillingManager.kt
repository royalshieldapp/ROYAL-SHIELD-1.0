
package com.royalshield.app.managers

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.*
import com.royalshield.app.billing.BillingVerificationResult
import com.royalshield.app.billing.BillingVerificationDecision
import com.royalshield.app.billing.BillingVerifier
import com.royalshield.app.billing.RenderBillingVerifier
import com.google.firebase.auth.FirebaseAuth
import com.royalshield.app.subscription.EntitlementStore
import com.royalshield.app.subscription.SubscriptionTier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger

/**
 * Manager for Google Play Billing.
 *
 * Products are one-time purchases (INAPP): lifetime_starter, lifetime_gold,
 * lifetime_ultimate. There are no subscriptions in this catalog, and the
 * backend verifier only knows how to verify one-time purchases.
 */
class BillingManager(
    private val context: Context,
    private val billingVerifier: BillingVerifier = RenderBillingVerifier(),
) : PurchasesUpdatedListener {

    private var billingClient: BillingClient? = null

    // Bounded verification retries run here; the job is never cancelled on
    // release() because a retry finishing late is harmless and desirable.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _billingConnectionReady = MutableStateFlow(false)
    val billingConnectionReady: StateFlow<Boolean> = _billingConnectionReady.asStateFlow()

    private val _purchaseState = MutableStateFlow<PurchaseState>(PurchaseState.Idle)
    val purchaseState: StateFlow<PurchaseState> = _purchaseState.asStateFlow()

    private val _hasPremiumAccess = MutableStateFlow(
        EntitlementStore.DEV_SUPERPOWERS || PreferencesManager.getPurchasedPack() != null
    )
    val hasPremiumAccess: StateFlow<Boolean> = _hasPremiumAccess.asStateFlow()

    private val _currentProduct = MutableStateFlow<String?>(
        if (EntitlementStore.DEV_SUPERPOWERS) PRODUCT_ULTIMATE else PreferencesManager.getPurchasedPack()
    )
    val currentProduct: StateFlow<String?> = _currentProduct.asStateFlow()

    companion object {
        private const val TAG = "BillingManager"

        // Product IDs (must match Google Play Console)
        const val PRODUCT_SECURITY_ACCESS = "security_access_099"
        const val PRODUCT_STARTER = "lifetime_starter"
        const val PRODUCT_GOLD = "lifetime_gold"
        const val PRODUCT_ULTIMATE = "lifetime_ultimate"

        // Verification retries on temporary failures (network, backend waking
        // up or not deployed yet). Bounded: 3 retries after the first attempt.
        private val VERIFY_RETRY_DELAYS_MS = longArrayOf(2_000L, 8_000L, 20_000L)
    }

    sealed class PurchaseState {
        object Idle : PurchaseState()
        object Loading : PurchaseState()

        /** Payment is deferred (e.g. cash payment); not an error. Premium
         *  activates when Play reports the purchase as PURCHASED. */
        data class Pending(val productId: String?) : PurchaseState()
        data class Success(val productId: String) : PurchaseState()
        data class Error(val message: String) : PurchaseState()
        object Cancelled : PurchaseState()
    }

    /** Outcome of processing one purchase, for restore/reconcile accounting. */
    private enum class PurchaseOutcome { GRANTED, PENDING, REJECTED, TEMPORARY_FAILURE }

    /**
     * Initializes the billing client
     */
    fun initialize(onReady: () -> Unit = {}) {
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
                Log.w(TAG, "Billing service disconnected")
            }
        })
    }

    /**
     * Checks if the user has premium access.
     * In debug builds DEV_SUPERPOWERS unlocks everything; release builds rely
     * on a verified purchase only.
     */
    suspend fun checkPremiumAccess(): Boolean {
        if (EntitlementStore.DEV_SUPERPOWERS) return true
        return _hasPremiumAccess.value
    }

    /**
     * Queries available one-time products
     */
    suspend fun queryProducts(): List<com.royalshield.app.models.ProductInfo> {
        return try {
            val ready = _billingConnectionReady.value ||
                withTimeoutOrNull(5_000L) {
                    _billingConnectionReady.first { it }
                    true
                } == true
            if (!ready) {
                Log.e(TAG, "Google Play Billing was not ready before the catalog timeout")
                return emptyList()
            }

            val productList = listOf(PRODUCT_STARTER, PRODUCT_GOLD, PRODUCT_ULTIMATE).map { productId ->
                QueryProductDetailsParams.Product.newBuilder()
                    .setProductId(productId)
                    .setProductType(BillingClient.ProductType.INAPP)
                    .build()
            }

            val params = QueryProductDetailsParams.newBuilder()
                .setProductList(productList)
                .build()
            val result = billingClient?.queryProductDetails(params)
            val details = if (result?.billingResult?.responseCode == BillingClient.BillingResponseCode.OK) {
                result.productDetailsList ?: emptyList()
            } else {
                Log.e(
                    TAG,
                    "queryProductDetails failed: ${result?.billingResult?.responseCode} " +
                        "${result?.billingResult?.debugMessage}"
                )
                emptyList()
            }

            details.map { detail ->
                val price = detail.oneTimePurchaseOfferDetailsList
                    ?.firstOrNull()?.formattedPrice
                    ?: detail.oneTimePurchaseOfferDetails?.formattedPrice
                    ?: "N/A"
                com.royalshield.app.models.ProductInfo(
                    id = detail.productId,
                    title = detail.name,
                    description = detail.description,
                    price = price,
                    originalDetails = detail
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error querying products", e)
            emptyList()
        }
    }

    /**
     * Launches the purchase flow for a one-time product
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

        _purchaseState.value = PurchaseState.Loading

        val productDetailsParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(productDetails)
            .build()

        val billingFlowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productDetailsParams))
            .setObfuscatedAccountId(BillingVerificationDecision.obfuscatedAccountId(uid))
            .build()

        val result = billingClient?.launchBillingFlow(activity, billingFlowParams)
        if (result != null && result.responseCode != BillingClient.BillingResponseCode.OK) {
            _purchaseState.value = PurchaseState.Error(
                result.debugMessage ?: "Could not start the purchase"
            )
            Log.e(TAG, "launchBillingFlow failed: ${result.responseCode} ${result.debugMessage}")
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
     * Processes one purchase. [onSettled] fires exactly once with the outcome,
     * after server verification (and any bounded retries) has finished.
     *
     * A temporary verification failure never revokes premium that was already
     * granted. A definitive rejection only revokes when
     * [revokeOnDefinitiveReject] is true (single-purchase flow); batch flows
     * (restore / startup reconcile) decide once all purchases have settled.
     */
    private fun handlePurchase(
        purchase: Purchase,
        revokeOnDefinitiveReject: Boolean = true,
        onSettled: (PurchaseOutcome) -> Unit = {},
    ) {
        when (purchase.purchaseState) {
            Purchase.PurchaseState.PENDING -> {
                _purchaseState.value = PurchaseState.Pending(purchase.products.firstOrNull())
                Log.d(TAG, "Purchase pending: ${purchase.products}")
                onSettled(PurchaseOutcome.PENDING)
                return
            }
            Purchase.PurchaseState.PURCHASED -> Unit
            else -> {
                _purchaseState.value = PurchaseState.Error("Purchase state unknown")
                onSettled(PurchaseOutcome.REJECTED)
                return
            }
        }

        verifyWithRetry(purchase, attempt = 0) { result ->
            when (result) {
                is BillingVerificationResult.Rejected -> {
                    if (revokeOnDefinitiveReject) {
                        clearPremium()
                    }
                    _purchaseState.value = PurchaseState.Error(result.message)
                    onSettled(PurchaseOutcome.REJECTED)
                }
                is BillingVerificationResult.TemporarilyUnavailable -> {
                    // Keep whatever premium state we already have; the
                    // purchase will be re-verified on next launch/restore.
                    Log.w(TAG, "Verification temporarily unavailable: ${result.message}")
                    _purchaseState.value = PurchaseState.Error(
                        "Purchase received. We could not verify it yet; " +
                            "premium will activate once verification succeeds."
                    )
                    onSettled(PurchaseOutcome.TEMPORARY_FAILURE)
                }
                is BillingVerificationResult.Verified -> {
                    val productId = purchase.products.singleOrNull()
                    if (productId == null) {
                        _purchaseState.value = PurchaseState.Error("Invalid product")
                        onSettled(PurchaseOutcome.REJECTED)
                        return@verifyWithRetry
                    }
                    if (!purchase.isAcknowledged && !result.acknowledged) {
                        acknowledgePurchase(purchase) { acknowledged ->
                            if (acknowledged) {
                                grantVerifiedPurchase(productId, result.tier)
                                onSettled(PurchaseOutcome.GRANTED)
                            } else {
                                // Verified but not acknowledged: do not grant
                                // yet (Google auto-refunds unacknowledged
                                // purchases); a later launch/restore retries.
                                _purchaseState.value = PurchaseState.Error(
                                    "Purchase verified but acknowledgement failed"
                                )
                                onSettled(PurchaseOutcome.TEMPORARY_FAILURE)
                            }
                        }
                    } else {
                        grantVerifiedPurchase(productId, result.tier)
                        onSettled(PurchaseOutcome.GRANTED)
                    }
                }
            }
        }
    }

    private fun verifyWithRetry(
        purchase: Purchase,
        attempt: Int,
        callback: (BillingVerificationResult) -> Unit,
    ) {
        billingVerifier.verify(purchase) { result ->
            if (result is BillingVerificationResult.TemporarilyUnavailable &&
                attempt < VERIFY_RETRY_DELAYS_MS.size
            ) {
                val delayMs = VERIFY_RETRY_DELAYS_MS[attempt]
                Log.w(
                    TAG,
                    "Verification attempt ${attempt + 1} temporarily unavailable; " +
                        "retrying in ${delayMs}ms"
                )
                scope.launch {
                    delay(delayMs)
                    verifyWithRetry(purchase, attempt + 1, callback)
                }
            } else {
                callback(result)
            }
        }
    }

    private fun grantVerifiedPurchase(productId: String, tier: SubscriptionTier) {
        _currentProduct.value = productId
        _hasPremiumAccess.value = true
        PreferencesManager.savePurchasedPack(productId)
        EntitlementStore(context).updateVerifiedTier(tier)
        _purchaseState.value = PurchaseState.Success(productId)
    }

    private fun clearPremium() {
        if (EntitlementStore.DEV_SUPERPOWERS) return
        _hasPremiumAccess.value = false
        _currentProduct.value = null
        PreferencesManager.clearPurchasedPack()
        EntitlementStore(context).resetTier()
    }

    /**
     * Explicitly restores purchases. [onComplete] fires only after every
     * purchase found has finished server verification (including retries),
     * so a "restored" answer always reflects a verified entitlement.
     */
    fun restorePurchases(onComplete: (Boolean, String?) -> Unit = { _, _ -> }) {
        val client = billingClient
        if (client == null || !_billingConnectionReady.value) {
            val localPack = PreferencesManager.getPurchasedPack()
            onComplete(_hasPremiumAccess.value, _currentProduct.value ?: localPack)
            return
        }

        client.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        ) { billingResult, purchases ->
            if (billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
                Log.e(TAG, "Restore query failed: ${billingResult.debugMessage}")
                onComplete(_hasPremiumAccess.value, _currentProduct.value)
                return@queryPurchasesAsync
            }
            reconcilePurchases(purchases) {
                onComplete(_hasPremiumAccess.value, _currentProduct.value)
            }
        }
    }

    /**
     * Queries existing purchases on startup and reconciles premium state
     * without flicker: premium is only cleared once Play confirms there are
     * no purchases, or every purchase found was definitively rejected.
     */
    private fun queryPurchases() {
        billingClient?.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        ) { billingResult, purchases ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                Log.d(TAG, "Existing INAPP purchases: ${purchases.size}")
                reconcilePurchases(purchases) {}
            } else {
                Log.e(TAG, "queryPurchases failed: ${billingResult.debugMessage}")
            }
        }
    }

    private fun reconcilePurchases(purchases: List<Purchase>, onDone: () -> Unit) {
        val relevant = purchases.filter {
            it.purchaseState == Purchase.PurchaseState.PURCHASED ||
                it.purchaseState == Purchase.PurchaseState.PENDING
        }
        if (relevant.isEmpty()) {
            clearPremium()
            onDone()
            return
        }

        val remaining = AtomicInteger(relevant.size)
        val outcomes = mutableListOf<PurchaseOutcome>()
        relevant.forEach { purchase ->
            handlePurchase(purchase, revokeOnDefinitiveReject = false) { outcome ->
                val finished = synchronized(outcomes) {
                    outcomes.add(outcome)
                    remaining.decrementAndGet() == 0
                }
                if (finished) {
                    val snapshot = synchronized(outcomes) { outcomes.toList() }
                    // Only clear premium when every purchase was definitively
                    // rejected. Pending or temporarily unverifiable purchases
                    // keep the previous state.
                    if (snapshot.all { it == PurchaseOutcome.REJECTED }) {
                        clearPremium()
                    }
                    onDone()
                }
            }
        }
    }

    /**
     * Acknowledges the purchase in Google Play
     */
    private fun acknowledgePurchase(purchase: Purchase, onResult: (Boolean) -> Unit) {
        val acknowledgePurchaseParams = AcknowledgePurchaseParams.newBuilder()
            .setPurchaseToken(purchase.purchaseToken)
            .build()

        val client = billingClient
        if (client == null) {
            onResult(false)
            return
        }
        client.acknowledgePurchase(acknowledgePurchaseParams) { billingResult ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                Log.d(TAG, "Purchase acknowledged successfully")
            }
            onResult(billingResult.responseCode == BillingClient.BillingResponseCode.OK)
        }
    }

    /**
     * Releases resources
     */
    fun release() {
        _billingConnectionReady.value = false
        billingClient?.endConnection()
        billingClient = null
    }
}
