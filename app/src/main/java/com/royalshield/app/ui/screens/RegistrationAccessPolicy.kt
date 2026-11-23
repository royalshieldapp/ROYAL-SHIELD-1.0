package com.royalshield.app.ui.screens

enum class RegistrationProvider(val isAvailable: Boolean) {
    PHONE(true),
    GOOGLE(true),
    APPLE(false),
    GITHUB(false),
    FACEBOOK(false),
    EMAIL(false);

    val isOAuthSupported: Boolean
        get() = this == GITHUB || this == FACEBOOK || this == APPLE

    val providerId: String
        get() = when (this) {
            PHONE -> "phone"
            GOOGLE -> "google.com"
            APPLE -> "apple.com"
            GITHUB -> "github.com"
            FACEBOOK -> "facebook.com"
            EMAIL -> "password"
        }

    val displayName: String
        get() = when (this) {
            PHONE -> "Phone"
            GOOGLE -> "Google"
            APPLE -> "Apple"
            GITHUB -> "GitHub"
            FACEBOOK -> "Facebook"
            EMAIL -> "Email"
        }
}

fun canEnterProtectedApp(hasAuthenticatedUser: Boolean): Boolean = hasAuthenticatedUser
