package com.royalshield.app

import android.os.Bundle
import androidx.activity.compose.setContent
import com.royalshield.app.ui.screens.FileScanContent
import com.royalshield.app.ui.theme.Royal_shieldTheme

/** The existing standalone entry point shares the content-URI and result flow. */
class FileScanActivity : LocalizedActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            Royal_shieldTheme {
                FileScanContent(onBack = { finish() }, onNavigateToPremium = {
                    startActivity(android.content.Intent(this, SubscriptionActivity::class.java))
                })
            }
        }
    }
}
