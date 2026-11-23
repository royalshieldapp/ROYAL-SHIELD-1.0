package com.royalshield.app.managers

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class ReputationResult(
    val number: String,
    val score: Int, // 0-100 (100 = Safe)
    val status: ReputationStatus,
    val carrier: String = "Unknown",
    val country: String = "Unknown",
    val tags: List<String> = emptyList(),
    val valid: Boolean = true,
    val localFormat: String = "",
    val internationalFormat: String = "",
    val countryPrefix: String = "",
    val countryCode: String = "",
    val location: String = "",
    val lineType: String = "unknown",
    val riskLevel: String = "LOW",
    val reportCount: Int = 0,
    val lastReported: String? = null,
    val source: String = "local"
)

enum class ReputationStatus {
    SAFE, CAUTION, SPAM, MALICIOUS, UNAVAILABLE
}

/**
 * API response model matching the backend JSON structure.
 */
private data class PhoneCheckApiResponse(
    val valid: Boolean = true,
    val number: String = "",
    val localFormat: String = "",
    val internationalFormat: String = "",
    val countryPrefix: String = "",
    val countryCode: String = "",
    val countryName: String = "",
    val location: String = "",
    val carrier: String = "Unknown",
    val lineType: String = "unknown",
    val score: Int = 50,
    val status: String = "SAFE",
    val tags: List<String> = emptyList(),
    val riskLevel: String = "LOW",
    val reportCount: Int = 0,
    val lastReported: String? = null,
    val source: String = "mock",
    val checkedAt: String? = null,
    val error: String? = null
)

object ReputationManager {

    // Royal Shield Backend URL
    @Volatile
    var baseUrl: String = "https://server-beckend.onrender.com/api"

    @Volatile
    var client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val gson = Gson()

    /**
     * Checks a phone number against the Royal Shield backend.
     * Returns UNAVAILABLE if the backend is unreachable or not configured.
     * Never returns simulated/mocked phone reputations.
     */
    suspend fun checkPhoneNumber(number: String): ReputationResult {
        return withContext(Dispatchers.IO) {
            try {
                checkViaBackend(number)
            } catch (e: Exception) {
                unavailableResult(number, e.message ?: "Service unreachable")
            }
        }
    }

    /**
     * Calls the Royal Shield backend API: GET /api/phone/check?number=...
     */
    private fun checkViaBackend(number: String): ReputationResult {
        val encodedNumber = java.net.URLEncoder.encode(number, "UTF-8")
        val url = "$baseUrl/phone/check?number=$encodedNumber"

        val request = Request.Builder()
            .url(url)
            .get()
            .addHeader("Accept", "application/json")
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                return unavailableResult(number, "Backend returned HTTP ${response.code}")
            }

            val body = response.body?.string()
                ?: return unavailableResult(number, "Empty response body")

            val apiResponse = gson.fromJson(body, PhoneCheckApiResponse::class.java)

            if (apiResponse.error != null) {
                return unavailableResult(number, "Backend error: ${apiResponse.error}")
            }

            val status = try {
                ReputationStatus.valueOf(apiResponse.status.uppercase())
            } catch (_: Exception) {
                ReputationStatus.UNAVAILABLE
            }

            return ReputationResult(
                number = apiResponse.number.ifEmpty { number },
                score = apiResponse.score.coerceIn(0, 100),
                status = status,
                carrier = apiResponse.carrier,
                country = apiResponse.countryName.ifEmpty { apiResponse.countryCode },
                tags = apiResponse.tags,
                valid = apiResponse.valid,
                localFormat = apiResponse.localFormat,
                internationalFormat = apiResponse.internationalFormat,
                countryPrefix = apiResponse.countryPrefix,
                countryCode = apiResponse.countryCode,
                location = apiResponse.location,
                lineType = apiResponse.lineType,
                riskLevel = apiResponse.riskLevel,
                reportCount = apiResponse.reportCount,
                lastReported = apiResponse.lastReported,
                source = apiResponse.source
            )
        }
    }

    /**
     * Honest unavailable result when backend or intelligence provider is not accessible.
     */
    fun unavailableResult(number: String, reason: String = "Service unavailable"): ReputationResult {
        return ReputationResult(
            number = number,
            score = 0,
            status = ReputationStatus.UNAVAILABLE,
            carrier = "Service Unavailable",
            country = "Unknown",
            tags = listOf("Unavailable", reason),
            valid = false,
            riskLevel = "UNAVAILABLE",
            reportCount = 0,
            lastReported = null,
            source = "unavailable"
        )
    }
}
