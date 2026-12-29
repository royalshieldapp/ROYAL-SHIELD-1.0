package com.royalshield.app.billing

import com.android.billingclient.api.Purchase
import com.google.firebase.auth.FirebaseAuth
import com.royalshield.app.BuildConfig
import com.royalshield.app.subscription.SubscriptionTier
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

object BillingVerificationDecision {
    fun obfuscatedAccountId(uid: String): String = MessageDigest.getInstance("SHA-256")
        .digest(uid.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

    fun tierFor(status: String?, verified: Boolean, tier: String?): SubscriptionTier? {
        if (status != "READY" || !verified) return null
        return when (tier) {
            "STARTER" -> SubscriptionTier.STARTER
            "GOLD" -> SubscriptionTier.GOLD
            "ULTIMATE" -> SubscriptionTier.ULTIMATE
            else -> null
        }
    }

    /**
     * HTTP statuses from /api/billing/verify that definitively reject the
     * purchase (wrong package/product/account, inactive or consumed purchase,
     * token already claimed by another account). Everything else — network
     * errors, timeouts, 404 while the verifier backend is not deployed, 429,
     * 5xx, auth hiccups — is temporary and must never revoke premium that was
     * already granted.
     */
    fun isDefinitiveHttpStatus(statusCode: Int): Boolean =
        statusCode == 400 || statusCode == 409 || statusCode == 422

    fun failureForHttpStatus(statusCode: Int): BillingVerificationResult =
        if (isDefinitiveHttpStatus(statusCode)) {
            BillingVerificationResult.Rejected("Purchase was not verified")
        } else {
            BillingVerificationResult.TemporarilyUnavailable(
                "Billing verification is temporarily unavailable (HTTP $statusCode)"
            )
        }
}

sealed class BillingVerificationResult {
    data class Verified(val tier: SubscriptionTier, val acknowledged: Boolean) : BillingVerificationResult()

    /** Definitive rejection: the server checked the purchase and said no. */
    data class Rejected(val message: String) : BillingVerificationResult()

    /**
     * Temporary failure (network, timeout, verifier backend down or not yet
     * deployed). The purchase may still be valid: keep any premium already
     * granted and retry verification later.
     */
    data class TemporarilyUnavailable(val message: String) : BillingVerificationResult()
}

fun interface BillingVerifier {
    fun verify(purchase: Purchase, callback: (BillingVerificationResult) -> Unit)
}

class RenderBillingVerifier(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val client: OkHttpClient = defaultClient(),
) : BillingVerifier {

    override fun verify(purchase: Purchase, callback: (BillingVerificationResult) -> Unit) {
        val user = auth.currentUser
        val productId = purchase.products.singleOrNull()
        if (productId == null) {
            callback(BillingVerificationResult.Rejected("Invalid product"))
            return
        }
        if (user == null) {
            // Not a verdict on the purchase: it just cannot be linked to an
            // account until the user signs in. Never revoke premium for this.
            callback(
                BillingVerificationResult.TemporarilyUnavailable(
                    "Sign in to verify your purchase"
                )
            )
            return
        }

        user.getIdToken(true)
            .addOnFailureListener {
                callback(
                    BillingVerificationResult.TemporarilyUnavailable(
                        "Could not authenticate purchase verification"
                    )
                )
            }
            .addOnSuccessListener { tokenResult ->
                val idToken = tokenResult.token
                if (idToken.isNullOrBlank()) {
                    callback(
                        BillingVerificationResult.TemporarilyUnavailable(
                            "Could not authenticate purchase verification"
                        )
                    )
                    return@addOnSuccessListener
                }
                val json = JSONObject()
                    .put("purchaseToken", purchase.purchaseToken)
                    .put("productId", productId)
                    .put("packageName", BuildConfig.APPLICATION_ID)
                val request = Request.Builder()
                    .url("${BuildConfig.API_BASE_URL.trimEnd('/')}/api/billing/verify")
                    .header("Authorization", "Bearer $idToken")
                    .post(json.toString().toRequestBody("application/json".toMediaType()))
                    .build()

                client.newCall(request).enqueue(object : Callback {
                    override fun onFailure(call: Call, error: IOException) {
                        callback(
                            BillingVerificationResult.TemporarilyUnavailable(
                                "Billing verification is unavailable"
                            )
                        )
                    }

                    override fun onResponse(call: Call, response: Response) {
                        response.use {
                            val body = response.body?.string().orEmpty()
                            if (!response.isSuccessful) {
                                callback(
                                    BillingVerificationDecision.failureForHttpStatus(response.code)
                                )
                                return
                            }
                            try {
                                val jsonBody = JSONObject(body)
                                val entitlement = jsonBody.getJSONObject("entitlement")
                                val tier = BillingVerificationDecision.tierFor(
                                    jsonBody.optString("status"),
                                    entitlement.optBoolean("verified", false),
                                    entitlement.optString("tier"),
                                )
                                if (tier == null) {
                                    // Server answered but did not verify this
                                    // purchase: that is a definitive no.
                                    callback(
                                        BillingVerificationResult.Rejected(
                                            "Purchase was not verified"
                                        )
                                    )
                                } else {
                                    callback(
                                        BillingVerificationResult.Verified(
                                            tier,
                                            entitlement.optBoolean("acknowledged", false),
                                        )
                                    )
                                }
                            } catch (_: Exception) {
                                // Unparseable success response: server-side
                                // problem, not a verdict on the purchase.
                                callback(
                                    BillingVerificationResult.TemporarilyUnavailable(
                                        "Invalid billing response"
                                    )
                                )
                            }
                        }
                    }
                })
            }
    }

    companion object {
        /**
         * Generous read timeout: the Render free-tier backend can take over a
         * minute to wake up, and a short timeout here used to revoke premium
         * for perfectly valid purchases.
         */
        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .callTimeout(120, TimeUnit.SECONDS)
            .build()
    }
}
