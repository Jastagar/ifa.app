package com.ifanotif.ifanotif.ui.avatar

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewClientCompat
import androidx.webkit.WebViewCompat
import com.ifanotif.ifanotif.ifa.IfaState
import com.ifanotif.ifanotif.ifa.Phase
import com.ifanotif.ifanotif.service.IfaVoiceService
import com.ifanotif.ifanotif.utils.AppLogger

private const val PAGE = "https://appassets.androidplatform.net/assets/avatar/avatar.html"

/** Ifa as an anime character: the 3D page in assets/avatar, plus her latest reply as a subtitle. */
@Composable
fun AvatarScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val phase by IfaState.phase.collectAsState()
    val chat by IfaState.chat.collectAsState()
    val hasCharacter = remember { context.assets.list("avatar/aikeya/models")?.contains("utsuwa.vrm") == true }

    Box(modifier.fillMaxSize()) {
        if (hasCharacter) {
            AndroidView(
                factory = ::avatarWebView,
                onRelease = { it.destroy() },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            LaunchedEffect(Unit) { report("the character files aren't in the app; it was built without them") }
            Text(
                "The character wasn't downloaded when the app was built. Rebuild the app with internet on.",
                modifier = Modifier.align(Alignment.Center).padding(32.dp),
                textAlign = TextAlign.Center,
            )
        }

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val reply = chat.lastOrNull()?.takeIf { !it.fromUser }?.text
            if (phase == Phase.SPEAKING && !reply.isNullOrBlank()) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)),
                ) {
                    Text(reply, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp), textAlign = TextAlign.Center)
                }
            }
            Text(phase.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** What the page asks the app each frame. Called on WebView's own thread. */
private class AvatarBridge {
    @JavascriptInterface
    fun phase(): String = IfaState.phase.value.name

    @JavascriptInterface
    fun bands(): String = IfaVoiceService.instance?.speechBands()?.joinToString(",") ?: ""

    @JavascriptInterface
    fun log(text: String) = report(text)
}

/** Avatar problems go to the phone's log and to Ifa's console, where they can be read from the PC. */
private fun report(text: String) {
    AppLogger.log("Avatar: $text")
    IfaVoiceService.instance?.sendLog("Avatar: $text")
}

@SuppressLint("SetJavaScriptEnabled")
private fun avatarWebView(context: Context): WebView {
    // Serves the bundled page over https, so its JavaScript modules load (file:// URLs block them).
    val assets = WebViewAssetLoader.Builder()
        .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
        .build()
    return WebView(context).apply {
        // Opaque on purpose: a transparent WebView makes WebGL draw black on some phones. The page paints its own background.
        setBackgroundColor(Color.rgb(0x15, 0x12, 0x1d))
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true // the page remembers your camera view
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        addJavascriptInterface(AvatarBridge(), "IfaBridge")
        // 3D (WebGL) only reaches the screen when Android draws the WebView with the GPU.
        addOnAttachStateChangeListener(object : android.view.View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: android.view.View) {
                v.post {
                    val layer = when (v.layerType) {
                        android.view.View.LAYER_TYPE_HARDWARE -> "hardware"
                        android.view.View.LAYER_TYPE_SOFTWARE -> "software"
                        else -> "none"
                    }
                    report("view: GPU drawing ${v.isHardwareAccelerated}, layer $layer, size ${v.width}x${v.height}, " +
                        "window GPU ${(v.context as? android.app.Activity)?.window?.attributes?.flags?.and(android.view.WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED) != 0}")
                }
            }

            override fun onViewDetachedFromWindow(v: android.view.View) = Unit
        })
        // Script errors (a module that fails to load, WebGL missing) only show up in the page's console.
        webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                if (message.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                    report("${message.message()} (${message.sourceId().substringAfterLast('/')}:${message.lineNumber()})")
                }
                return true
            }
        }
        webViewClient = object : WebViewClientCompat() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                assets.shouldInterceptRequest(request.url).also {
                    if (it == null) report("missing file ${request.url.path}")
                }

            // The page never navigates anywhere; keep it that way.
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true
        }
        val webView = WebViewCompat.getCurrentWebViewPackage(context)
        report("opening (WebView ${webView?.versionName ?: "unknown"})")
        loadUrl(PAGE)
    }
}
