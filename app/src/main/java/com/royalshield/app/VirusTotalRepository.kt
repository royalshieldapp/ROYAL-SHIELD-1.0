package com.royalshield.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import com.royalshield.app.services.PhishingDetectionService
import com.royalshield.app.models.PhishingRiskLevel
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import com.royalshield.app.managers.PreferencesManager

open class VirusTotalRepository(protected val client: OkHttpClient = OkHttpClient()) {

    private val baseUrl = "https://www.virustotal.com/api/v3"

    protected open fun getApiKey(): String? {
        return PreferencesManager.getVirusTotalApiKey()
    }

    suspend fun checkUrl(url: String): UrlResult = withContext(Dispatchers.IO) {
        val apiKey = getApiKey()
        if (apiKey.isNullOrBlank()) {
            return@withContext localUrlReview(url)
        }

        try {
            // 1. Submit URL
            val formBody = FormBody.Builder().add("url", url).build()
            val submitRequest = Request.Builder()
                .url("$baseUrl/urls")
                .post(formBody)
                .addHeader("x-apikey", apiKey)
                .build()

            val submitResponse = client.newCall(submitRequest).execute()
            if (!submitResponse.isSuccessful) {
                submitResponse.close()
                return@withContext localUrlReview(url)
            }
            
            val submitJson = JSONObject(submitResponse.body?.string() ?: "{}")
            val analysisId = submitJson.optJSONObject("data")?.optString("id")

            if (analysisId.isNullOrEmpty()) {
                return@withContext UrlResult("unknown", 0, "No analysis ID returned")
            }

            // 2. Poll for results (Simplified: just wait a bit and check once, or check URL directly if cached)
            // For a better UX, we might want to just get the URL report if it exists, 
            // but the proper flow is Submit -> Poll. 
            // To keep it responsive for this demo, let's try to get the URL report directly using the base64 ID.
            
            val urlId = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(url.toByteArray())
            val reportRequest = Request.Builder()
                .url("$baseUrl/urls/$urlId")
                .get()
                .addHeader("x-apikey", apiKey)
                .build()

            val reportResponse = client.newCall(reportRequest).execute()
            if (reportResponse.isSuccessful) {
                val reportJson = JSONObject(reportResponse.body?.string() ?: "{}")
                val attributes = reportJson.optJSONObject("data")?.optJSONObject("attributes")
                val stats = attributes?.optJSONObject("last_analysis_stats")
                
                return@withContext verdictFromStats(stats)
            } else {
                reportResponse.close()
                return@withContext localUrlReview(url)
            }
        } catch (_: Exception) {
            return@withContext localUrlReview(url)
        }
    }

    internal fun localUrlReview(input: String): UrlResult {
        val raw = input.trim()
        val candidate = if ("://" in raw) raw else "https://$raw"
        val url = candidate.toHttpUrlOrNull()
        if (url == null || "." !in url.host || url.username.isNotEmpty() || url.password.isNotEmpty()) {
            return UrlResult("unknown", 0, "Enter a valid web address without credentials.")
        }
        val local = PhishingDetectionService().analyzeUrl(url.toString())
        val detail = "Local check only. Online reputation unverified."
        return when (local.riskLevel) {
            PhishingRiskLevel.HIGH -> UrlResult("suspicious", 85, "$detail " + local.explanations.first())
            PhishingRiskLevel.MEDIUM -> UrlResult("suspicious", 50, "$detail " + local.explanations.first())
            PhishingRiskLevel.LOW -> UrlResult("unknown", 0, "$detail No local warning signs found.")
        }
    }

    private val gateway by lazy {
        client.newBuilder().followRedirects(false).followSslRedirects(false)
            .callTimeout(12, java.util.concurrent.TimeUnit.SECONDS).build()
    }

    private suspend fun managedHashLookup(hash: String): ScanResult {
        val unavailable = ScanResult("unavailable", FileScanStatus.SERVICE_UNAVAILABLE,
            message = "Online reputation unavailable. The file has not been verified.")
        if (!hash.matches(Regex("[a-fA-F0-9]{64}"))) return unavailable
        val base = BuildConfig.API_BASE_URL.trimEnd('/')
        if (base.toHttpUrlOrNull()?.isHttps != true) return unavailable
        try {
            val token = withTimeoutOrNull(4000) {
                FirebaseAuth.getInstance().currentUser?.getIdToken(false)?.await()?.token
            } ?: return unavailable
            val body = JSONObject().put("hash", hash).toString().toRequestBody("application/json".toMediaType())
            for (path in listOf("/api/v1/scan/file-hash", "/api/scan/file-hash")) {
                val request = Request.Builder().url(base + path).header("Authorization", "Bearer $token").post(body).build()
                gateway.newCall(request).execute().use { response ->
                    if (response.code == 404) return@use
                    if (response.code == 429) return ScanResult("rate_limited", FileScanStatus.RATE_LIMITED)
                    if (!response.isSuccessful) return unavailable
                    val data = JSONObject(response.peekBody(65536).string())
                    if (!data.optBoolean("success") || !hash.equals(data.optString("hash"), true)) return unavailable
                    if (data.optBoolean("notFound")) return ScanResult("not_found", FileScanStatus.NOT_FOUND)
                    return resultFromStats(data.optJSONObject("stats"))
                }
            }
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (_: Exception) {
            return unavailable
        }
        return unavailable
    }

    open suspend fun scanFileHash(hash: String): ScanResult = withContext(Dispatchers.IO) {
        val apiKey = getApiKey()
        if (apiKey.isNullOrBlank()) return@withContext managedHashLookup(hash)

        try {
            val request = Request.Builder()
                .url("$baseUrl/files/$hash")
                .get()
                .addHeader("x-apikey", apiKey)
                .build()

            client.newCall(request).execute().use { response ->
                when (response.code) {
                    404 -> return@withContext ScanResult(
                        severity = "not_found",
                        status = FileScanStatus.NOT_FOUND,
                        message = "File hash not found in threat intelligence database."
                    )
                    429 -> return@withContext ScanResult(
                        severity = "rate_limited",
                        status = FileScanStatus.RATE_LIMITED,
                        message = "VirusTotal API query rate limit reached. Please try again later."
                    )
                    401, 403 -> return@withContext managedHashLookup(hash)
                    in 500..599 -> return@withContext ScanResult(
                        severity = "unavailable",
                        status = FileScanStatus.SERVICE_UNAVAILABLE,
                        message = "VirusTotal intelligence service is currently unavailable."
                    )
                }

                if (!response.isSuccessful) {
                    return@withContext ScanResult(
                        severity = "error",
                        status = FileScanStatus.ERROR,
                        message = "VirusTotal request failed with HTTP ${response.code}"
                    )
                }

                val bodyString = response.body?.string() ?: "{}"
                val json = JSONObject(bodyString)
                val attributes = json.optJSONObject("data")?.optJSONObject("attributes")
                val stats = attributes?.optJSONObject("last_analysis_stats")

                return@withContext resultFromStats(stats)
            }
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (_: Exception) {
            return@withContext ScanResult("error", FileScanStatus.ERROR, message = "Threat lookup unavailable.")
        }
    }

    private fun resultFromStats(stats: JSONObject?): ScanResult {
        if (stats == null) {
            return ScanResult(
                severity = "unavailable",
                status = FileScanStatus.SERVICE_UNAVAILABLE,
                message = "Threat intelligence response contained no analysis statistics."
            )
        }

        if (listOf("malicious", "suspicious", "harmless", "undetected").any {
                val value = stats.opt(it)
                value !is Int || value !in 0..100000
            }) {
            return ScanResult("unavailable", FileScanStatus.SERVICE_UNAVAILABLE,
                message = "Incomplete analysis. The file has not been verified.")
        }
        val malicious = stats.optInt("malicious", 0)
        val suspicious = stats.optInt("suspicious", 0)
        val harmless = stats.optInt("harmless", 0)
        val undetected = stats.optInt("undetected", 0)
        val total = malicious + suspicious + harmless + undetected

        if (total == 0) {
            return ScanResult(
                severity = "not_found",
                status = FileScanStatus.NOT_FOUND,
                message = "No engine analysis stats available for this file hash."
            )
        }

        val status = when {
            malicious > 0 -> FileScanStatus.MALICIOUS
            suspicious > 0 -> FileScanStatus.SUSPICIOUS
            else -> FileScanStatus.CLEAN
        }

        val severity = when (status) {
            FileScanStatus.MALICIOUS -> "high"
            FileScanStatus.SUSPICIOUS -> "medium"
            FileScanStatus.CLEAN -> "low"
            else -> "unknown"
        }

        return ScanResult(
            severity = severity,
            status = status,
            malicious = malicious,
            suspicious = suspicious,
            harmless = harmless,
            undetected = undetected,
            message = when (status) {
                FileScanStatus.MALICIOUS -> "$malicious security engines flagged this file as malicious."
                FileScanStatus.SUSPICIOUS -> "$suspicious security engines flagged this file as suspicious."
                FileScanStatus.CLEAN -> "No detections reported by $total engines. This does not guarantee safety."
                else -> ""
            }
        )
    }

    suspend fun uploadFile(file: java.io.File): ScanResult = withContext(Dispatchers.IO) {
        val apiKey = getApiKey()
        if (apiKey.isNullOrBlank()) {
            return@withContext ScanResult("unavailable", FileScanStatus.SERVICE_UNAVAILABLE, message = "File upload unavailable.")
        }

        try {
            // 1. Upload File
            val requestBody = okhttp3.MultipartBody.Builder()
                .setType(okhttp3.MultipartBody.FORM)
                .addFormDataPart("file", file.name,
                    file.asRequestBody("application/octet-stream".toMediaType()))
                .build()

            val request = Request.Builder()
                .url("$baseUrl/files")
                .post(requestBody)
                .addHeader("x-apikey", apiKey)
                .build()

            val response = client.newCall(request).execute()
            if (!response.isSuccessful) {
                return@withContext ScanResult("Upload failed: ${response.code}")
            }

            val json = JSONObject(response.body?.string() ?: "{}")
            val analysisId = json.optJSONObject("data")?.optString("id")

            if (analysisId.isNullOrEmpty()) {
                return@withContext ScanResult("No analysis ID")
            }

            // 2. Poll for results (Simplified: wait a bit and check)
            // In a real app, you should poll periodically. Here we wait 5s and check once.
            kotlinx.coroutines.delay(5000)

            val reportRequest = Request.Builder()
                .url("$baseUrl/analyses/$analysisId")
                .get()
                .addHeader("x-apikey", apiKey)
                .build()

            val reportResponse = client.newCall(reportRequest).execute()
            if (!reportResponse.isSuccessful) {
                return@withContext ScanResult("Analysis pending")
            }

            val reportJson = JSONObject(reportResponse.body?.string() ?: "{}")
            val attributes = reportJson.optJSONObject("data")?.optJSONObject("attributes")
            val stats = attributes?.optJSONObject("stats") // Analysis object uses 'stats', not 'last_analysis_stats'

            val verdict = verdictFromStats(stats)
            val severity = when (verdict.verdict) {
                "malicious" -> "high"
                "suspicious" -> "medium"
                else -> "low"
            }

            return@withContext ScanResult(severity)

        } catch (e: Exception) {
            e.printStackTrace()
            return@withContext ScanResult("Upload error: ${e.message}")
        }
    }

    fun isFileUploadEnabled(): Boolean {
        // Check if API key is present and maybe some other logic
        return !getApiKey().isNullOrBlank()
    }

    private fun verdictFromStats(stats: JSONObject?): UrlResult {
        if (stats == null) return UrlResult("unknown", 50, "No stats")

        val malicious = stats.optInt("malicious", 0)
        val suspicious = stats.optInt("suspicious", 0)
        val harmless = stats.optInt("harmless", 0)
        val undetected = stats.optInt("undetected", 0)

        return when {
            malicious > 0 -> UrlResult("malicious", 100, "$malicious engines detected malware")
            suspicious > 0 -> UrlResult("suspicious", 60, "$suspicious engines suspicious")
            harmless > 0 -> UrlResult("safe", 0, "Clean")
            else -> UrlResult("unknown", 50, "No data")
        }
    }
}

enum class FileScanStatus {
    MALICIOUS,
    SUSPICIOUS,
    CLEAN,
    NOT_FOUND,
    CONFIG_MISSING,
    RATE_LIMITED,
    SERVICE_UNAVAILABLE,
    ERROR;

    companion object {
        fun fromSeverity(severity: String): FileScanStatus = when (severity.lowercase()) {
            "high", "malicious" -> MALICIOUS
            "medium", "suspicious" -> SUSPICIOUS
            "low", "safe", "clean" -> CLEAN
            "not_found" -> NOT_FOUND
            "api key missing" -> CONFIG_MISSING
            "rate_limited" -> RATE_LIMITED
            "unavailable" -> SERVICE_UNAVAILABLE
            else -> ERROR
        }
    }
}

data class UrlResult(val verdict: String, val score: Int, val reason: String)

data class ScanResult(
    val severity: String,
    val status: FileScanStatus = FileScanStatus.fromSeverity(severity),
    val malicious: Int = 0,
    val suspicious: Int = 0,
    val harmless: Int = 0,
    val undetected: Int = 0,
    val message: String = ""
)

fun calculateSHA256(file: java.io.File): String {
    val digest = java.security.MessageDigest.getInstance("SHA-256")
    val fis = java.io.FileInputStream(file)
    val buffer = ByteArray(8192)
    var bytesRead: Int
    while (fis.read(buffer).also { bytesRead = it } != -1) {
        digest.update(buffer, 0, bytesRead)
    }
    fis.close()
    return digest.digest().joinToString("") { "%02x".format(it) }
}
