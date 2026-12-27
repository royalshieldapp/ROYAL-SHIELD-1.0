package com.royalshield.app

import android.os.Bundle
import androidx.activity.compose.setContent
import com.royalshield.app.ui.screens.VoiceScamScreen
import com.royalshield.app.ui.theme.Royal_shieldTheme

class VoiceScamActivity : LocalizedActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            Royal_shieldTheme {
                VoiceScamScreen(onBack = { finish() })
            }
        }
    }
}
