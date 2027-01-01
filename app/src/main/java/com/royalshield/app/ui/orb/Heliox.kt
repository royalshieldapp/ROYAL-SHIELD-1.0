package com.royalshield.app.ui.orb

import android.annotation.SuppressLint
import android.util.Log
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.viewinterop.AndroidView
import java.io.ByteArrayInputStream

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun Heliox(
    speaking: Boolean,
    level: Float,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val html = remember(context) {
        context.assets.open("Heliox.html").bufferedReader().use { it.readText() }
            .replace("background:#000", "background:transparent")
            .replace(
                "g.fillStyle='#000';g.fillRect(-50000,-50000,100000,100000);",
                "g.clearRect(-50000,-50000,100000,100000);"
            )
            .replace(
                "<script>",
                "<script>window.helioxEmbed=true;window.onerror=(m,s,l)=>console.log('ERR:'+m+'@'+l);"
            )
            .replace(
                "face.onload=()=>{mapFace(face);size();window.ready=true;start()};",
                "face.onerror=()=>console.log('FACE_ERR');face.onload=()=>{console.log('FACE_OK '+face.naturalWidth+'x'+face.naturalHeight);mapFace(face);console.log('PTS='+pts.length+' vp='+innerWidth+'x'+innerHeight);size();window.ready=true;start()};"
            )
    }
    val renderWebView: @Composable (Modifier) -> Unit = { webModifier ->
        AndroidView(
            modifier = webModifier.aspectRatio(6f / 7f),
            factory = { ctx ->
                WebView(ctx).apply {
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                    isClickable = false
                    isFocusable = false
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    settings.apply {
                        allowFileAccess = false
                        allowContentAccess = false
                        blockNetworkLoads = false
                        javaScriptEnabled = true
                        domStorageEnabled = false
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean {
                            Log.d("HelioxOrb", "${consoleMessage.messageLevel()}: ${consoleMessage.message()} (${consoleMessage.lineNumber()})")
                            return true
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): WebResourceResponse? {
                            val scheme = request?.url?.scheme?.lowercase()
                            return if (scheme == "data" || scheme == "about") {
                                null
                            } else {
                                WebResourceResponse("text/plain", "UTF-8", 403, "Blocked", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                            }
                        }

                        override fun onPageFinished(view: WebView, url: String) {
                            Log.d("HelioxOrb", "onPageFinished url=$url view=${view.width}x${view.height}")
                            (view.tag as? String)?.let { view.evaluateJavascript(it, null) }
                        }
                    }
                    loadDataWithBaseURL("https://heliox.local/", html, "text/html", "UTF-8", null)
                }
            },
            onRelease = { it.destroy() },
            update = { view ->
                val value = if (level.isFinite()) level.coerceIn(0f, 1f) else 0f
                val command = "window.setVoice && window.setVoice($speaking,$value)"
                view.tag = command
                view.evaluateJavascript(command, null)
            }
        )
    }

    if (onClick != null) {
        Box(
            modifier = modifier.clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = "Open Royal Agent",
                onClick = onClick,
            ),
            contentAlignment = Alignment.Center,
        ) {
            renderWebView(Modifier.fillMaxSize())
        }
    } else {
        renderWebView(modifier)
    }
}
