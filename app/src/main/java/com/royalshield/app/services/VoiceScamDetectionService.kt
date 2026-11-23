package com.royalshield.app.services

import android.telecom.Call
import android.telecom.CallScreeningService
import android.util.Log
import com.royalshield.app.managers.AnalyticsManager
import com.royalshield.app.security.SecurityEventLog

/**
 * Service to detect AI Voice Scams using Call Screening API.
 * This service is triggered on every incoming call.
 */
class VoiceScamDetectionService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        Log.d("VoiceScamService", SecurityEventLog.callScreeningStarted())

        val assessment = VoiceScamAssessmentPolicy.assess()
        AnalyticsManager.logEvent("call_assessment_unavailable")
        Log.w(
            "VoiceScamService",
            "Call assessment unavailable; reason=${assessment.reason}",
        )

        // Fail open for call delivery, but fail closed for any security claim.
        val response = CallResponse.Builder()
            .setDisallowCall(false)
            .setRejectCall(false)
            .setSkipCallLog(false)
            .setSkipNotification(false)
            .build()

        respondToCall(callDetails, response)
    }
}
