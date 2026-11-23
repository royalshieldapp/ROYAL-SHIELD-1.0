package com.royalshield.app.data

import com.google.gson.Gson
import com.royalshield.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

data class QuoteRequest(
    val typeOfUse: String,
    val devicesCount: String,
    val region: String,
    val email: String,
    val features: List<String> = emptyList()
)

class BusinessRepository(
    private val client: OkHttpClient = OkHttpClient(),
    private val baseUrl: String = "${BuildConfig.API_BASE_URL.trimEnd('/')}/api"
) {
    private val gson = Gson()

    suspend fun submitQuote(request: QuoteRequest): Boolean {
        if (request.email.isBlank()) return false

        return withContext(Dispatchers.IO) {
            try {
                val json = gson.toJson(request)
                val mediaType = "application/json; charset=utf-8".toMediaType()
                val body = json.toRequestBody(mediaType)
                
                val requestObj = Request.Builder()
                    .url("$baseUrl/business/quote")
                    .post(body)
                    .build()

                client.newCall(requestObj).execute().use { response ->
                    response.isSuccessful
                }
            } catch (e: Exception) {
                e.printStackTrace()
                false
            }
        }
    }
}

