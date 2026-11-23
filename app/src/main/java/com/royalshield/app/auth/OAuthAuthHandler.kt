package com.royalshield.app.auth

import android.app.Activity
import com.google.android.gms.tasks.Task
import com.google.firebase.auth.AuthResult
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.OAuthProvider
import com.royalshield.app.ui.screens.RegistrationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Handles Firebase generic OAuth flows for GitHub, Facebook, and Apple sign-in.
 * Supports pending auth result recovery across Activity lifecycle events and
 * automatically delegates user profile synchronization to [AuthProfileRepository].
 */
class OAuthAuthHandler(
    private val auth: FirebaseAuth? = null,
    private val profileRepository: AuthProfileRepository? = null,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.Main)
) {
    private fun resolveAuth(): FirebaseAuth? =
        auth ?: runCatching { FirebaseAuth.getInstance() }.getOrNull()

    private fun resolveProfileRepository(): AuthProfileRepository? =
        profileRepository ?: runCatching { AuthProfileRepository() }.getOrNull()

    /**
     * Returns the required scopes for a given OAuth provider.
     */
    fun getRequestedScopes(provider: RegistrationProvider): List<String> = when (provider) {
        RegistrationProvider.GITHUB -> listOf("read:user", "user:email")
        RegistrationProvider.FACEBOOK -> listOf("public_profile", "email")
        RegistrationProvider.APPLE -> listOf("name", "email")
        else -> emptyList()
    }

    /**
     * Builds an OAuthProvider configured with minimal identity scopes for the given provider.
     */
    fun buildOAuthProvider(provider: RegistrationProvider): OAuthProvider {
        require(provider.isOAuthSupported) {
            "Provider ${provider.name} does not use Firebase OAuthProvider"
        }
        val builder = OAuthProvider.newBuilder(provider.providerId)
        val scopes = getRequestedScopes(provider)
        if (scopes.isNotEmpty()) {
            builder.scopes = scopes
        }
        return builder.build()
    }

    /**
     * Checks if there is a pending auth result from an in-flight browser flow
     * after Activity recreation.
     *
     * @return true if a pending result task was found and registered, false otherwise.
     */
    fun checkPendingAuthResult(
        activity: Activity,
        onSuccess: (FirebaseUser) -> Unit,
        onError: (String) -> Unit
    ): Boolean {
        val currentAuth = resolveAuth() ?: run {
            android.util.Log.w("OAuthAuthHandler", "Firebase Auth not available for pending result check.")
            return false
        }
        val pendingTask: Task<AuthResult>? = currentAuth.pendingAuthResult
        if (pendingTask != null) {
            pendingTask
                .addOnSuccessListener(activity) { authResult ->
                    val user = authResult.user
                    if (user != null) {
                        handleAuthSuccess(user, onSuccess, onError)
                    } else {
                        onError("Authentication completed, but no user record was returned.")
                    }
                }
                .addOnFailureListener(activity) { exception ->
                    val (errorCode, message) = extractErrorInfo(exception)
                    onError(oauthAuthErrorMessage(null, errorCode, message))
                }
            return true
        }
        return false
    }

    /**
     * Initiates the Firebase OAuth flow for GitHub, Facebook, or Apple.
     */
    fun signInWithOAuth(
        activity: Activity,
        provider: RegistrationProvider,
        onStart: () -> Unit = {},
        onSuccess: (FirebaseUser) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!provider.isOAuthSupported) {
            onError("${provider.displayName} does not support OAuth authentication.")
            return
        }

        val currentAuth = resolveAuth()
        if (currentAuth == null) {
            onError("Authentication service is unavailable. Check your device configuration.")
            return
        }

        try {
            val oAuthProvider = buildOAuthProvider(provider)
            onStart()
            currentAuth.startActivityForSignInWithProvider(activity, oAuthProvider)
                .addOnSuccessListener(activity) { authResult ->
                    val user = authResult.user
                    if (user != null) {
                        handleAuthSuccess(user, onSuccess, onError)
                    } else {
                        onError("${provider.displayName} sign-in completed, but no user was returned.")
                    }
                }
                .addOnFailureListener(activity) { exception ->
                    val (errorCode, message) = extractErrorInfo(exception)
                    onError(oauthAuthErrorMessage(provider, errorCode, message))
                }
        } catch (e: Exception) {
            onError(oauthAuthErrorMessage(provider, null, e.message))
        }
    }

    private fun handleAuthSuccess(
        user: FirebaseUser,
        onSuccess: (FirebaseUser) -> Unit,
        onError: (String) -> Unit
    ) {
        scope.launch {
            try {
                resolveProfileRepository()?.ensureProfile(user)
                onSuccess(user)
            } catch (e: Exception) {
                // Profile sync failed; provide clear actionable message
                onError("Authenticated successfully, but profile sync failed. Please check your connection.")
            }
        }
    }

    private fun extractErrorInfo(exception: Exception): Pair<String?, String?> {
        val errorCode = (exception as? FirebaseAuthException)?.errorCode
        val message = exception.message
        return errorCode to message
    }
}
