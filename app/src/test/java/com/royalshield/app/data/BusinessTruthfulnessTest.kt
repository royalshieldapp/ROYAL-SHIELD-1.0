package com.royalshield.app.data

import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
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
