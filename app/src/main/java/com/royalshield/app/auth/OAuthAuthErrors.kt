package com.royalshield.app.auth

import com.royalshield.app.ui.screens.RegistrationProvider

/**
 * Maps Firebase Auth and OAuth provider error codes to safe, human-readable English messages.
 * Never leaks raw tokens, client secrets, internal credentials, or sensitive exceptions.
 */
fun oauthAuthErrorMessage(
    provider: RegistrationProvider?,
    errorCode: String?,
    detail: String?
): String {
    val providerName = provider?.displayName ?: "Provider"
    return when {
        detail?.contains("CONFIGURATION_NOT_FOUND", ignoreCase = true) == true ->
            "$providerName sign-in is not enabled in Firebase Authentication."
        errorCode == "ERROR_WEB_CONTEXT_CANCELED" ||
            detail?.contains("canceled", ignoreCase = true) == true ||
            detail?.contains("cancelled", ignoreCase = true) == true ->
            "$providerName sign-in was cancelled."
        errorCode == "ERROR_WEB_CONTEXT_ALREADY_PRESENTED" ->
            "A sign-in screen is already active. Please complete or close it first."
        errorCode == "ERROR_NETWORK_REQUEST_FAILED" ->
            "$providerName sign-in could not reach Firebase. Check your connection and try again."
        errorCode == "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" ->
            "An account already exists with this email using another sign-in method."
        errorCode == "ERROR_USER_DISABLED" ->
            "This account is disabled. Contact Royal Shield support."
        errorCode == "ERROR_OPERATION_NOT_ALLOWED" ->
            "$providerName sign-in is currently disabled in the security configuration."
        errorCode == "ERROR_INVALID_CREDENTIAL" ->
            "The credentials provided for $providerName are invalid."
        else ->
            "$providerName authentication failed. Please try again."
    }
}
