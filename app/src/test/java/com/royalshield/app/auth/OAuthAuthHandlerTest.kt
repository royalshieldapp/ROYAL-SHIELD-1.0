package com.royalshield.app.auth

import com.royalshield.app.ui.screens.RegistrationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class OAuthAuthHandlerTest {

    @Test
    fun oAuthProviderScopesAndIdsMatchApprovedConfiguration() {
        val handler = OAuthAuthHandler()

        val githubScopes = handler.getRequestedScopes(RegistrationProvider.GITHUB)
        assertTrue(githubScopes.contains("read:user"))
        assertTrue(githubScopes.contains("user:email"))

        val fbScopes = handler.getRequestedScopes(RegistrationProvider.FACEBOOK)
        assertTrue(fbScopes.contains("public_profile"))
        assertTrue(fbScopes.contains("email"))

        val appleScopes = handler.getRequestedScopes(RegistrationProvider.APPLE)
        assertTrue(appleScopes.contains("name"))
        assertTrue(appleScopes.contains("email"))

        assertEquals("github.com", RegistrationProvider.GITHUB.providerId)
        assertEquals("facebook.com", RegistrationProvider.FACEBOOK.providerId)
        assertEquals("apple.com", RegistrationProvider.APPLE.providerId)
    }

    @Test
    fun nonOAuthProvidersAreRejectedByOAuthBuilder() {
        val handler = OAuthAuthHandler()

        listOf(RegistrationProvider.PHONE, RegistrationProvider.GOOGLE, RegistrationProvider.EMAIL).forEach { nonOAuth ->
            try {
                handler.buildOAuthProvider(nonOAuth)
                fail("Expected IllegalArgumentException for provider $nonOAuth")
            } catch (e: IllegalArgumentException) {
                assertTrue(e.message?.contains("does not use Firebase OAuthProvider") == true)
            }
        }
    }

    @Test
    fun providerMetadataIsCorrectlyConfigured() {
        assertTrue(RegistrationProvider.GITHUB.isOAuthSupported)
        assertTrue(RegistrationProvider.FACEBOOK.isOAuthSupported)
        assertTrue(RegistrationProvider.APPLE.isOAuthSupported)
        assertFalse(RegistrationProvider.GOOGLE.isOAuthSupported)
        assertFalse(RegistrationProvider.PHONE.isOAuthSupported)
        assertFalse(RegistrationProvider.EMAIL.isOAuthSupported)

        assertEquals("github.com", RegistrationProvider.GITHUB.providerId)
        assertEquals("facebook.com", RegistrationProvider.FACEBOOK.providerId)
        assertEquals("apple.com", RegistrationProvider.APPLE.providerId)
        assertEquals("google.com", RegistrationProvider.GOOGLE.providerId)
        assertEquals("phone", RegistrationProvider.PHONE.providerId)
        assertEquals("password", RegistrationProvider.EMAIL.providerId)

        assertEquals("GitHub", RegistrationProvider.GITHUB.displayName)
        assertEquals("Facebook", RegistrationProvider.FACEBOOK.displayName)
        assertEquals("Apple", RegistrationProvider.APPLE.displayName)
        assertEquals("Google", RegistrationProvider.GOOGLE.displayName)
        assertEquals("Phone", RegistrationProvider.PHONE.displayName)
        assertEquals("Email", RegistrationProvider.EMAIL.displayName)
    }

    @Test
    fun errorMappingSanitizesAndInformsSafely() {
        assertEquals(
            "GitHub sign-in is not enabled in Firebase Authentication.",
            oauthAuthErrorMessage(
                provider = RegistrationProvider.GITHUB,
                errorCode = "ERROR_INTERNAL_ERROR",
                detail = "Provider configuration not found [ CONFIGURATION_NOT_FOUND ]"
            )
        )

        assertEquals(
            "Apple sign-in was cancelled.",
            oauthAuthErrorMessage(
                provider = RegistrationProvider.APPLE,
                errorCode = "ERROR_WEB_CONTEXT_CANCELED",
                detail = "The web context was canceled by the user."
            )
        )

        assertEquals(
            "A sign-in screen is already active. Please complete or close it first.",
            oauthAuthErrorMessage(
                provider = RegistrationProvider.FACEBOOK,
                errorCode = "ERROR_WEB_CONTEXT_ALREADY_PRESENTED",
                detail = null
            )
        )

        assertEquals(
            "Facebook sign-in could not reach Firebase. Check your connection and try again.",
            oauthAuthErrorMessage(
                provider = RegistrationProvider.FACEBOOK,
                errorCode = "ERROR_NETWORK_REQUEST_FAILED",
                detail = null
            )
        )

        assertEquals(
            "An account already exists with this email using another sign-in method.",
            oauthAuthErrorMessage(
                provider = RegistrationProvider.GITHUB,
                errorCode = "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL",
                detail = null
            )
        )

        assertEquals(
            "This account is disabled. Contact Royal Shield support.",
            oauthAuthErrorMessage(
                provider = RegistrationProvider.APPLE,
                errorCode = "ERROR_USER_DISABLED",
                detail = null
            )
        )

        assertEquals(
            "GitHub sign-in is currently disabled in the security configuration.",
            oauthAuthErrorMessage(
                provider = RegistrationProvider.GITHUB,
                errorCode = "ERROR_OPERATION_NOT_ALLOWED",
                detail = null
            )
        )

        assertEquals(
            "Apple authentication failed. Please try again.",
            oauthAuthErrorMessage(
                provider = RegistrationProvider.APPLE,
                errorCode = "ERROR_UNKNOWN",
                detail = "Unknown internal error"
            )
        )
    }
}
