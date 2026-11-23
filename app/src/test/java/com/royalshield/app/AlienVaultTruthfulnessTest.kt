package com.royalshield.app

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlienVaultTruthfulnessTest {

    @Test
    fun getRecentThreats_nullOrBlankApiKey_returnsEmptyListWithoutSimulation() = runBlocking {
        val repo = AlienVaultRepository(
            apiKeyProvider = { null }
        )

        val threats = repo.getRecentThreats(25.7617, -80.1918)
        assertTrue(threats.isEmpty())
    }

    @Test
    fun getRecentThreats_placeholderApiKey_returnsEmptyListWithoutSimulation() = runBlocking {
        val repo = AlienVaultRepository(
            apiKeyProvider = { "YOUR_OTX_KEY_HERE" }
        )

        val threats = repo.getRecentThreats(4.6097, -74.0817)
        assertTrue(threats.isEmpty())
    }

    @Test
    fun getRecentThreats_httpError_returnsEmptyListWithoutMockFallback() = runBlocking {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(500)
                    .message("Server Error")
                    .body("Error".toResponseBody("text/plain".toMediaType()))
                    .build()
            }
            .build()

        val repo = AlienVaultRepository(
            client = client,
            apiKeyProvider = { "valid_test_api_key" }
        )

        val threats = repo.getRecentThreats(4.6097, -74.0817)
        assertTrue(threats.isEmpty())
    }

    @Test
    fun getRecentThreats_validPulseWithIndicators_parsesRealThreatAlert() = runBlocking {
        val json = """
            {
                "results": [
                    {
                        "id": "pulse_123",
                        "name": "Active Phishing Botnet",
                        "indicators": [
                            {
                                "type": "IPv4",
                                "indicator": "198.51.100.4",
                                "latitude": 25.7617,
                                "longitude": -80.1918
                            }
                        ]
                    }
                ]
            }
        """.trimIndent()

        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(json.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val repo = AlienVaultRepository(
            client = client,
            apiKeyProvider = { "valid_test_api_key" }
        )

        val threats = repo.getRecentThreats(25.7617, -80.1918)
        assertEquals(1, threats.size)
        assertEquals("OTX_pulse_123_0", threats[0].id)
        assertEquals("Active Phishing Botnet", threats[0].label)
        assertEquals(25.7617, threats[0].lat, 0.0001)
        assertEquals(-80.1918, threats[0].lon, 0.0001)
    }
}
