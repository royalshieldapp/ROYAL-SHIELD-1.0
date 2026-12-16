package com.royalshield.app.data

import com.google.firebase.auth.FirebaseAuth
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class AssistantHistoryEntry(
    val role: String,
    val content: String
)

sealed interface AssistantRepositoryResult {
    data class Success(val reply: String) : AssistantRepositoryResult
    data class Error(val message: String) : AssistantRepositoryResult
}

class AssistantRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(85, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build()
) {
    private val endpoint = "${com.royalshield.app.BuildConfig.API_BASE_URL.trimEnd('/')}/api/assistant/chat"
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun sendMessage(
        message: String,
        history: List<AssistantHistoryEntry>
    ): AssistantRepositoryResult = sendMessage(message, history, null)

    suspend fun sendMessage(
        message: String,
        history: List<AssistantHistoryEntry>,
        systemInstruction: String?
    ): AssistantRepositoryResult = withContext(Dispatchers.IO) {
        val normalizedMessage = message.trim()
        if (normalizedMessage.isEmpty() || normalizedMessage.length > MAX_MESSAGE_LENGTH) {
            return@withContext AssistantRepositoryResult.Error(
                "Message must be between 1 and $MAX_MESSAGE_LENGTH characters."
            )
        }

        val user = auth.currentUser
        val token = user?.let {
            try {
                it.getIdToken(false).await().token
            } catch (_: Exception) {
                null
            }
        } ?: run {
            return@withContext AssistantRepositoryResult.Error(
                "Sign in to use Royal Agent."
            )
        }
        if (token.isBlank()) {
            return@withContext AssistantRepositoryResult.Error(
                "Unable to validate session. Please sign in again."
            )
        }

        val payload = JSONObject()
            .put("message", normalizedMessage)
            .put(
                "history",
                JSONArray().apply {
                    history.takeLast(MAX_HISTORY_ENTRIES).forEach { entry ->
                        put(
                            JSONObject()
                                .put("role", entry.role)
                                .put("content", entry.content.take(MAX_MESSAGE_LENGTH))
                        )
                    }
                }
            )

        if (!systemInstruction.isNullOrBlank()) {
            payload.put("systemInstruction", systemInstruction)
        }

        val request = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer $token")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val responseBody = response.body?.string().orEmpty()
                val json = runCatching { JSONObject(responseBody) }.getOrNull()
                if (response.isSuccessful) {
                    val reply = (json?.opt("reply") as? String).orEmpty().trim()
                    if (reply.isNotEmpty()) {
                        AssistantRepositoryResult.Success(reply)
                    } else {
                        AssistantRepositoryResult.Error("The assistant returned an empty response.")
                    }
                } else {
                    AssistantRepositoryResult.Error(userFacingError(response.code))
                }
            }
        } catch (_: java.net.SocketTimeoutException) {
            AssistantRepositoryResult.Error("Royal Agent timed out. Please retry.")
        } catch (_: IOException) {
            AssistantRepositoryResult.Error(
                "Unable to connect to Royal Agent. Please check your connection and try again."
            )
        }
    }

    private fun userFacingError(statusCode: Int): String = when (statusCode) {
        401, 403 -> "Access denied (HTTP $statusCode). Check your account and sign in again."
        404 -> "Royal Agent route missing on this server (HTTP 404)."
        422 -> "The server could not process the message (HTTP 422)."
        429 -> "Rate limit reached. Please retry later (HTTP 429)."
        503 -> "Royal Agent is unavailable (HTTP 503). Retry later."
        else -> "Royal Agent request failed (HTTP $statusCode)."
    }

    private companion object {
        const val MAX_MESSAGE_LENGTH = 4_000
        const val MAX_HISTORY_ENTRIES = 10
    }
}
