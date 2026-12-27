package com.royalshield.app.managers

import android.os.Handler
import android.os.Looper
import android.util.Log
import com.royalshield.app.BuildConfig
import com.royalshield.app.managers.PreferencesManager
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

/**
 * Manager to handle AI interactions.
 * Supports:
 * 1. Google Gemini API (FREE - prioritized)
 * 2. OpenAI API (paid fallback)
 * 3. Simulation mode (offline fallback)
 */
internal fun unavailableAiResult() =
    "AI security analysis is unavailable. No device assessment was performed."

class AiManager {

    private val executor = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private val client = OkHttpClient.Builder()
        .connectTimeout(35, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(35, TimeUnit.SECONDS)
        .build()
    private val _prompts = MutableSharedFlow<String>(replay = 5)
    val prompts = _prompts.asSharedFlow()
    
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    fun analyzeThreat(type: String, onResult: (String) -> Unit) {
        val prompt = buildPrompt(type)
        scope.launch {
            _prompts.emit(">>> NEURAL_HUB [REQUESTING]: $type")
            _prompts.emit(">>> SENDING_PROMPT: $prompt")
        }

        // Priority: Gemini (free) > Backend Server (OpenAI Proxy) > Simulation
        val geminiKey = PreferencesManager.getGeminiApiKey()

        if (!geminiKey.isNullOrBlank()) {
            Log.d("AiManager", "Using Google Gemini (FREE)")
            performGeminiAnalysis(geminiKey, prompt, onResult)
        } else {
            // Attempt to use our secure backend
            Log.d("AiManager", "Using Secure Backend (OpenAI)")
            performBackendAiAnalysis(type, prompt, onResult)
        }
    }

    /**
     * Google Gemini API Integration (FREE TIER)
     * Model: gemini-pro
     * Limit: 60 requests/min, 1 million tokens/month FREE
     */
    private fun performGeminiAnalysis(apiKey: String, prompt: String, onResult: (String) -> Unit) {
        val systemInstruction = if (prompt.contains("Voice Command:")) {
            "You are the Royal Security Sentinel (RS-Sentinel), the core intelligence of the Royal Shield ecosystem. " +
            "Your purpose is to assist the user in securing their device. " +
            "Keep your responses authoritative, polite, and extremely concise (1-2 sentences maximum, under 100 characters where possible) because your replies are spoken aloud.\n\n"
        } else {
            "You are AntiGravity, an advanced cybersecurity AI agent. Keep responses concise, technical, and formatted with bullet points.\n\n"
        }

        val jsonBody = JSONObject().apply {
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("parts", JSONArray().apply {
                        put(JSONObject().apply {
                            put("text", "$systemInstruction$prompt")
                        })
                    })
                })
            })
        }

        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/gemini-1.5-flash:generateContent?key=$apiKey")
            .post(jsonBody.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                Log.e("AiManager", "Gemini Request Failed", e)
                val errMsg = "Error connecting to Gemini AI: ${e.message}"
                scope.launch { _prompts.emit("!!! ERROR: $errMsg") }
                handler.post { onResult(errMsg) }
            }

            override fun onResponse(call: Call, response: Response) {
                val responseBody = response.body?.string()
                if (response.isSuccessful && responseBody != null) {
                    try {
                        val json = JSONObject(responseBody)
                        val candidates = json.optJSONArray("candidates")
                        if (candidates != null && candidates.length() > 0) {
                            val candidate = candidates.getJSONObject(0)
                            val contentObj = candidate.optJSONObject("content")
                            if (contentObj != null) {
                                val text = contentObj.getJSONArray("parts").getJSONObject(0).getString("text")
                                scope.launch { _prompts.emit("<<< NEURAL_RESPONSE: $text") }
                                handler.post { onResult(text) }
                            } else {
                                val finishReason = candidate.optString("finishReason", "UNKNOWN")
                                val errMsg = "Analysis blocked or empty. Reason: $finishReason"
                                scope.launch { _prompts.emit("!!! FILTER_TRIGGERED: $finishReason") }
                                handler.post { onResult(errMsg) }
                            }
                        } else {
                            handler.post { onResult("No response candidates from Gemini.") }
                        }
                    } catch (e: Exception) {
                        Log.e("AiManager", "Error parsing Gemini response: $responseBody", e)
                        val errMsg = "Error parsing AI response: ${e.localizedMessage}"
                        scope.launch { _prompts.emit("!!! PARSE_ERROR: $errMsg") }
                        handler.post { onResult(errMsg) }
                    }
                } else {
                    Log.e("AiManager", "Gemini HTTP Error: ${response.code} - $responseBody")
                    val errMsg = "Cloud analysis is unavailable. Please try again later."
                    scope.launch { _prompts.emit("!!! HUB_ERROR: $errMsg") }
                    handler.post { onResult(errMsg) }
                }
            }
        })
    }

    /**
     * OpenAI API Integration (PAID)
     * Model: gpt-3.5-turbo
     * Cost: ~$0.002 per request
     */
    /**
     * Backend AI Integration (Render Proxy)
     * Securely routes requests to OpenAI via our private server.
     */
    private fun performBackendAiAnalysis(type: String, prompt: String, onResult: (String) -> Unit) {
        val jsonBody = JSONObject().apply {
            put("prompt", prompt)
            put("message", prompt)
        }

        val baseUrl = BuildConfig.API_BASE_URL.ifBlank { "https://server-beckend.onrender.com" }.trimEnd('/')
        val request = Request.Builder()
            .url("$baseUrl/api/assistant/chat")
            .post(jsonBody.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                Log.e("AiManager", "Backend AI Request Failed", e)
                scope.launch { _prompts.emit("!!! SERVER_FAIL: Backend AI service unavailable.") }
                handler.post { onResult(unavailableAiResult()) }
            }

            override fun onResponse(call: Call, response: Response) {
                val responseBody = response.body?.string()
                if (response.isSuccessful && responseBody != null) {
                    try {
                        val json = JSONObject(responseBody)
                        val content = json.optString("reply")
                            .ifEmpty { json.optString("response") }
                            .ifEmpty { json.optString("message") }
                            .ifEmpty { json.optString("data") }
                            .ifEmpty { "Received content from server." }
                        
                        scope.launch { _prompts.emit("<<< SERVER_RESPONSE: $content") }
                        handler.post { onResult(content) }
                    } catch (e: Exception) {
                        scope.launch { _prompts.emit("!!! SERVER_PARSE_ERROR") }
                        handler.post { onResult("Error parsing Server response.") }
                    }
                } else {
                    scope.launch { _prompts.emit("!!! SERVER_ERROR: ${response.code}") }
                    handler.post { onResult(unavailableAiResult()) }
                }
            }
        })
    }

    /**
     * Build prompt based on analysis type
     */
    private fun buildPrompt(type: String): String {
        return when (type) {
            "Threat Intelligence" -> "Analyze the current Android device security state. Assume the device is clean. Return a threat intelligence summary with status, threat level, and anomalies."
            "Emergency Assistant" -> "Act as an emergency AI assistant. Check voice patterns and ambient noise. Tell me if I am in a safe zone based on typical scenarios."
            "Log Analyzer" -> "Analyze typical Android system logs for the past 24 hours. Check for unauthorized access attempts. Summarize findings."
            "Skill Optimizer" -> "Provide AI-driven tips to master cybersecurity skills. Focus on practical defense techniques for advanced users."
            else -> "Provide a security summary for module: $type"
        }
    }
}
