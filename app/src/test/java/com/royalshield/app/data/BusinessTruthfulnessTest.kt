package com.royalshield.app.data

import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.IOException

class BusinessTruthfulnessTest {

    @Test
    fun networkFailureReturnsFalseNeverSyntheticSuccess() = runTest {
        val failingClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { _ ->
                throw IOException("Network unreachable test")
            })
            .build()

        val repository = BusinessRepository(client = failingClient)
        val result = repository.submitQuote(
            QuoteRequest(
                typeOfUse = "Enterprise",
                devicesCount = "50",
                region = "US-East",
                email = "enterprise@example.com",
                features = listOf("VPN", "ThreatMap")
            )
        )

        assertFalse("Network failure must fail closed and never return true", result)
    }

    @Test
    fun httpErrorReturnsFalseNeverSyntheticSuccess() = runTest {
        val errorClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(404)
                    .message("Not Found")
                    .body("""{"detail":"route not found"}""".toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()

        val repository = BusinessRepository(client = errorClient)
        val result = repository.submitQuote(
            QuoteRequest(
                typeOfUse = "Enterprise",
                devicesCount = "25",
                region = "US-East",
                email = "enterprise@example.com",
                features = listOf("VPN")
            )
        )

        assertFalse("HTTP 404/503 must return false and never claim quote accepted", result)
    }

    @Test
    fun blankEmailReturnsFalseWithoutNetworkCall() = runTest {
        val repository = BusinessRepository()
        val result = repository.submitQuote(
            QuoteRequest(
                typeOfUse = "Enterprise",
                devicesCount = "10",
                region = "Global",
                email = "   ",
                features = emptyList()
            )
        )

        assertFalse(result)
    }
}
