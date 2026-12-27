package com.royalshield.app.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.royalshield.app.managers.PreferencesManager
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

data class UserProfile(
    val displayName: String = "",
    val email: String = "",
    val phone: String = "",
    val city: String = "",
    val country: String = "",
    val emergencyPhone: String = "",
    val photoUrl: String? = null
)

class UserProfileRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val database: FirebaseDatabase = FirebaseDatabase.getInstance()
) {
    suspend fun loadProfile(): UserProfile {
        val user = auth.currentUser ?: throw IllegalStateException("No authenticated user")
        val snapshot = runCatching {
            withTimeout(10_000L) {
                database.reference
                    .child("users")
                    .child(user.uid)
                    .child("profile")
                    .get()
                    .await()
            }
        }.getOrNull()

        return UserProfile(
            displayName = snapshot?.child("name")?.getValue(String::class.java)
                ?: user.displayName
                ?: PreferencesManager.getUserName().orEmpty(),
            email = user.email.orEmpty(),
            phone = snapshot?.child("phone")?.getValue(String::class.java)
                ?: user.phoneNumber.orEmpty(),
            city = snapshot?.child("city")?.getValue(String::class.java).orEmpty(),
            country = snapshot?.child("country")?.getValue(String::class.java).orEmpty(),
            emergencyPhone = snapshot?.child("emergencyPhone")?.getValue(String::class.java)
                ?: PreferencesManager.getEmergencyPhone().orEmpty(),
            photoUrl = user.photoUrl?.toString()
        )
    }

    suspend fun saveProfile(profile: UserProfile) {
        val user = auth.currentUser ?: throw IllegalStateException("No authenticated user")
        val cleanName = profile.displayName.trim()
        val cleanPhone = profile.phone.trim()
        val cleanCity = profile.city.trim()
        val cleanCountry = profile.country.trim()
        val cleanEmergency = profile.emergencyPhone.trim()

        // Always persist local encrypted copy immediately so user edits are never lost.
        PreferencesManager.saveUserName(cleanName)
        PreferencesManager.saveEmergencyPhone(cleanEmergency)

        // Update Firebase Auth display name with timeout so save never hangs.
        withTimeout(10_000L) {
            user.updateProfile(
                UserProfileChangeRequest.Builder()
                    .setDisplayName(cleanName)
                    .build()
            ).await()
        }

        // Write full profile document matching database.rules.json schema.
        val payload = mapOf<String, Any>(
            "name" to cleanName,
            "email" to user.email.orEmpty(),
            "phone" to cleanPhone,
            "city" to cleanCity,
            "country" to cleanCountry,
            "emergencyPhone" to cleanEmergency,
            "updatedAt" to ServerValue.TIMESTAMP
        )
        withTimeout(10_000L) {
            database.reference
                .child("users")
                .child(user.uid)
                .child("profile")
                .setValue(payload)
                .await()
        }
    }

    fun isAuthenticated(): Boolean = auth.currentUser != null

    fun signOut() = auth.signOut()
}
