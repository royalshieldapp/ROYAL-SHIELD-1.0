package com.royalshield.app.managers

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.telephony.SmsManager
import android.widget.Toast
import com.google.firebase.auth.FirebaseAuth
import com.royalshield.app.BuildConfig
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

internal enum class SmsOutcome { ACCEPTED, NOT_SUBMITTED, UNKNOWN }

internal fun smsOutcome(code: Int, accepted: Int, success: Boolean, rejected: Boolean): SmsOutcome =
    when {
        code in 200..299 && success && accepted == 1 -> SmsOutcome.ACCEPTED
        code in listOf(400, 401, 403, 404, 405, 422, 429) || rejected ||
            (code in 200..299 && accepted == 0) -> SmsOutcome.NOT_SUBMITTED
        else -> SmsOutcome.UNKNOWN
    }

class SosSmsManager(context: Context) {
    private val app = context.applicationContext

    private companion object {
        val client = OkHttpClient.Builder().retryOnConnectionFailure(false)
            .followRedirects(false).followSslRedirects(false)
            .callTimeout(10, TimeUnit.SECONDS).build()
    }

    fun send(numbers: List<String>, message: String, lat: Double? = null, lng: Double? = null, impact: Boolean = false, silent: Boolean = false) {
        CoroutineScope(Dispatchers.IO).launch {
            val token = runCatching {
                withTimeout(4000) { FirebaseAuth.getInstance().currentUser?.getIdToken(false)?.await()?.token }
            }.getOrNull()
            val incident = UUID.randomUUID().toString()
            val results = numbers.distinct().map { phone ->
                async {
                    val result = if (token == null || !phone.startsWith("+")) SmsOutcome.NOT_SUBMITTED
                        else submit(phone, token, incident, lat, lng, impact)
                    phone to result
                }
            }.awaitAll()
            val manual = results.filter { it.second == SmsOutcome.NOT_SUBMITTED }
                .map { it.first }.filterNot { requestDeviceSms(it, message) }
            val unknown = results.count { it.second == SmsOutcome.UNKNOWN }
            val requested = results.size - manual.size - unknown
            withContext(Dispatchers.Main) {
                val summary = buildString {
                    append("SOS: $requested requested. Delivery not confirmed.")
                    if (unknown > 0) append(" $unknown unknown. Check before retrying.")
                    if (manual.isNotEmpty()) append(" ${manual.size} require manual SMS.")
                }
                if (!silent) Toast.makeText(app, summary, Toast.LENGTH_LONG).show()
                if (manual.isNotEmpty()) openDrafts(manual, message)
            }
        }
    }

    private fun submit(phone: String, token: String, id: String, lat: Double?, lng: Double?, impact: Boolean): SmsOutcome {
        val base = BuildConfig.API_BASE_URL.trimEnd('/')
        if (!base.startsWith("https://")) return SmsOutcome.NOT_SUBMITTED
        val payload = JSONObject().put("contacts", JSONArray().put(phone)).put("incidentId", id)
            .put("type", if (impact) "IMPACT" else "EMERGENCY")
        if (lat != null && lng != null) payload.put("location", JSONObject().put("lat", lat).put("lng", lng))
        return try {
            val request = Request.Builder().url("$base/api/sos/alert")
                .header("Authorization", "Bearer $token")
                .post(payload.toString().toRequestBody("application/json".toMediaType())).build()
            client.newCall(request).execute().use {
                val json = runCatching { JSONObject(it.body?.string().orEmpty()) }.getOrNull()
                smsOutcome(it.code, json?.optInt("smsSent", -1) ?: -1,
                    json?.optBoolean("success") == true, json?.optBoolean("notSubmitted") == true)
            }
        } catch (_: java.net.UnknownHostException) {
            SmsOutcome.NOT_SUBMITTED
        } catch (_: java.net.ConnectException) {
            SmsOutcome.NOT_SUBMITTED
        } catch (_: Exception) {
            // A timeout after transmission cannot safely trigger a second SMS.
            SmsOutcome.UNKNOWN
        }
    }

    private fun requestDeviceSms(phone: String, message: String): Boolean {
        if (app.checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) return false
        return runCatching {
            val sms = SmsManager.getDefault()
            sms.sendMultipartTextMessage(phone, null, sms.divideMessage(message), null, null)
        }.isSuccess
    }

    private fun openDrafts(numbers: List<String>, message: String) {
        // Separate drafts avoid exposing recipients to one another in a group MMS.
        for (phone in numbers) {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", phone, null))
                .putExtra("sms_body", message).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { app.startActivity(intent) }.isFailure) {
                Toast.makeText(app, "SMS unavailable. Contact your trusted people directly.", Toast.LENGTH_LONG).show()
                break
            }
        }
    }
}
