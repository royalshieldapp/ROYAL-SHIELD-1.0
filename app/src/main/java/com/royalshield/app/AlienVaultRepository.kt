package com.royalshield.app

import android.util.Log
import com.royalshield.app.managers.PreferencesManager
import com.royalshield.app.models.ThreatAlert
import com.royalshield.app.models.ThreatType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Repository to fetch real-time threat data from AlienVault OTX.
 */
class AlienVaultRepository(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .build(),
    private val baseUrl: String = "https://otx.alienvault.com/api/v1",
    private val apiKeyProvider: () -> String? = { PreferencesManager.getAlienVaultApiKey() }
) {
    private val gson = com.google.gson.Gson()

    private fun getApiKey(): String? {
        return apiKeyProvider()
    }

    /**
     * Fetches recent "Pulses" (threat indicators) from OTX.
     * Returns empty list if no API key is configured, service fails, or no indicators found.
     * Never returns simulated/mocked threats.
     */
    suspend fun getRecentThreats(lat: Double? = null, lng: Double? = null): List<ThreatAlert> = withContext(Dispatchers.IO) {
        val apiKey = getApiKey()
        if (apiKey.isNullOrBlank() || apiKey == "YOUR_OTX_KEY_HERE") {
            Log.d("AlienVaultRepo", "No valid AlienVault API Key configured. Returning empty threat list.")
            return@withContext emptyList()
        }

        try {
            val request = Request.Builder()
                .url("$baseUrl/pulses/subscribed?limit=20")
                .addHeader("X-OTX-API-KEY", apiKey)
                .get()
                .build()

            val response = client.newCall(request).execute()
            if (!response.isSuccessful) {
                Log.e("AlienVaultRepo", "API Error: ${response.code}")
                return@withContext emptyList()
            }

            val body = response.body?.string() ?: return@withContext emptyList()
            val otxResponse = gson.fromJson(body, OtxResponse::class.java) ?: return@withContext emptyList()
            val results = otxResponse.results ?: return@withContext emptyList()
            
            val alerts = mutableListOf<ThreatAlert>()
            for (i in results.indices) {
                val pulse = results[i]
                val indicators = pulse.indicators
                
                if (!indicators.isNullOrEmpty()) {
                    for (j in indicators.indices) {
                        val indicator = indicators[j]
                        val type = indicator.type
                        
                        if (type == "IPv4" || type == "URL") {
                            val indicatorLat = indicator.latitude
                            val indicatorLon = indicator.longitude
                            
                            if (indicatorLat != null && indicatorLon != null && !indicatorLat.isNaN() && !indicatorLon.isNaN()) {
                                alerts.add(
                                    ThreatAlert(
                                        id = "OTX_${pulse.id ?: "pulse"}_$j",
                                        type = determineThreatType(pulse.name),
                                        label = pulse.name ?: "Unknown Threat",
                                        lat = indicatorLat,
                                        lon = indicatorLon,
                                        timestamp = System.currentTimeMillis()
                                    )
                                )
                            }
                        }
                    }
                }
            }
            alerts
        } catch (e: Exception) {
            Log.e("AlienVaultRepo", "Network Error in AlienVault OTX", e)
            emptyList()
        }
    }

    private fun determineThreatType(name: String?): ThreatType {
        val lower = name?.lowercase() ?: ""
        return when {
            lower.contains("theft") || lower.contains("phishing") -> ThreatType.THEFT
            lower.contains("protest") || lower.contains("manifestation") -> ThreatType.MANIFESTATION
            else -> ThreatType.SUSPICIOUS
        }
    }
}

private data class OtxResponse(
    val results: List<OtxPulse>? = null
)

private data class OtxPulse(
    val id: String? = null,
    val name: String? = null,
    val indicators: List<OtxIndicator>? = null
)

private data class OtxIndicator(
    val type: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null
)
