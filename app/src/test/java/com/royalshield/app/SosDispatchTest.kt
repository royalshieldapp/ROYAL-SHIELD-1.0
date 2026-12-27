package com.royalshield.app

import com.royalshield.app.managers.SmsOutcome
import com.royalshield.app.managers.smsOutcome
import org.junit.Assert.*
import org.junit.Test

class SosDispatchTest {
    @Test fun stripsFormattingAndRejectsMultipleRecipients() {
        assertEquals("+12025550101", cleanEmergencyNumber("+1 (202) 555-0101"))
        listOf("", "911", "+00000000", "2025550101;2025550102", "1234567#",
            "1234567 ext 5", "1234567890123456").forEach { assertNull(cleanEmergencyNumber(it)) }
    }

    @Test fun acceptedIsNotAnInstructionToSendAgain() {
        assertEquals(SmsOutcome.ACCEPTED, smsOutcome(202, 1, true, false))
        assertEquals(SmsOutcome.UNKNOWN, smsOutcome(200, -1, false, false))
        assertEquals(SmsOutcome.UNKNOWN, smsOutcome(502, 0, false, false))
        assertEquals(SmsOutcome.UNKNOWN, smsOutcome(504, -1, false, false))
    }

    @Test fun zeroSmsAndExplicitRejectionsAllowDeviceFallback() {
        assertEquals(SmsOutcome.NOT_SUBMITTED, smsOutcome(200, 0, true, false))
        assertEquals(SmsOutcome.NOT_SUBMITTED, smsOutcome(503, 0, false, true))
        assertEquals(SmsOutcome.NOT_SUBMITTED, smsOutcome(404, -1, false, false))
    }
}
