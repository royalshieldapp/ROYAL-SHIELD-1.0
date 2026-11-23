package com.royalshield.app.security

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Test

class LegacyVoiceUnlockContainmentTest {
    private val scannerSource = File(
        "src/main/java/com/royalshield/app/QrScannerActivity.kt",
    ).readText()

    @Test
    fun `qr scanner cannot grant voice unlock locally`() {
        assertFalse(scannerSource.contains("setVoiceUnlocked(true)"))
    }

    @Test
    fun `legacy static unlock credential is absent from Android source`() {
        assertFalse(scannerSource.contains("ROYAL-VOICE-UNLOCKED-2026"))
    }
}
