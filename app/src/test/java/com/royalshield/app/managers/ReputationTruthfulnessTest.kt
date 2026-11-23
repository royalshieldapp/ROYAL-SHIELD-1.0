package com.royalshield.app.managers

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ReputationTruthfulnessTest {

    private val originalBaseUrl = ReputationManager.baseUrl
    private val originalClient = ReputationManager.client

    @Before
    fun setUp() {
        ReputationManager.baseUrl = "https://example.com/api"
    }

    @After
    fun tearDown() {
        ReputationManager.baseUrl = originalBaseUrl
        ReputationManager.client = originalClient
    }

    @Test
    fun checkPhoneNumber_unreachableBackend_returnsUnavailableStatus() = runBlocking {
        ReputationManager.client = OkHttpClient.Builder()
            .addInterceptor {
                throw java.io.IOException("Connection refused")
            }
            .build()

        val result = ReputationManager.checkPhoneNumber("+13055551234")
        assertEquals(ReputationStatus.UNAVAILABLE, result.status)
        assertEquals("UNAVAILABLE", result.riskLevel)
        assertEquals(0, result.score)
        assertEquals("unavailable", result.source)
    }

    @Test
    fun checkPhoneNumber_numberEndingIn666_neverFabricatesFakeScamWhenBackendDown() = runBlocking {
        // In the legacy mock, any number ending in 666 was falsely flagged as IRS Impersonation
        ReputationManager.client = OkHttpClient.Builder()
            .addInterceptor {
                throw java.io.IOException("Service down")
            }
            .build()

        val result = ReputationManager.checkPhoneNumber("+18005550666")
        assertEquals(ReputationStatus.UNAVAILABLE, result.status)
        assertNotEquals(ReputationStatus.MALICIOUS, result.status)
        assertNotEquals("CRITICAL", result.riskLevel)
    }

    @Test
    fun checkPhoneNumber_http500Error_returnsUnavailableWithoutMockFallback() = runBlocking {
        ReputationManager.client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(500)
                    .message("Internal Server Error")
                    .body("Server error".toResponseBody("text/plain".toMediaType()))
                    .build()
            }
            .build()

        val result = ReputationManager.checkPhoneNumber("+12125550199")
        assertEquals(ReputationStatus.UNAVAILABLE, result.status)
        assertEquals(0, result.score)
    }

    @Test
    fun checkPhoneNumber_validBackendResponse_parsesRealVerdict() = runBlocking {
        val json = """
            {
                "valid": true,
                "number": "+12125550100",
                "score": 85,
                "status": "SAFE",
                "riskLevel": "LOW",
                "carrier": "Verified Carrier",
                "source": "backend",
                "tags": ["Verified"]
            }
        """.trimIndent()

        ReputationManager.client = OkHttpClient.Builder()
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

        val result = ReputationManager.checkPhoneNumber("+12125550100")
        assertEquals(ReputationStatus.SAFE, result.status)
        assertEquals(85, result.score)
        assertEquals("Verified Carrier", result.carrier)
        assertEquals("backend", result.source)
    }
}
