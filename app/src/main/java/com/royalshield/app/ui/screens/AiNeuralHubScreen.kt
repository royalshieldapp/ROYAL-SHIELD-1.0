package com.royalshield.app.ui.screens

import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.viewinterop.AndroidView
import com.royalshield.app.WebAppInterface

private const val ALLOWED_NEURAL_HUB_URL = "file:///android_asset/index.html"

@Composable
fun AiNeuralHubScreen(
    onBack: () -> Unit = {},
    onTriggerSos: () -> Unit = {},
    onCheckUrl: (String) -> Unit = {}
) {
    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                @Suppress("DEPRECATION")
                settings.allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                settings.allowUniversalAccessFromFileURLs = false
                settings.domStorageEnabled = true
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW

                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val url = request?.url?.toString().orEmpty()
                        // Only allow the bundled local asset page inside the bridged WebView.
                        return url != ALLOWED_NEURAL_HUB_URL
                    }
                }

                addJavascriptInterface(
                    WebAppInterface(
                        context = ctx,
                        onTriggerSos = onTriggerSos,
                        onCheckUrl = onCheckUrl
                    ),
                    "Android"
                )
                loadUrl(ALLOWED_NEURAL_HUB_URL)
            }
        },
        update = { /* Do nothing to prevent reloading loops */ }
    )
}
