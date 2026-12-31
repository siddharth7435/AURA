package com.aura.music.ui

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.aura.music.domain.AudioAnalysis
import com.aura.music.domain.Lyrics
import com.aura.music.domain.PlaybackUiState
import org.json.JSONArray
import org.json.JSONObject

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AuraVisualizerWebView(
    playback: PlaybackUiState,
    analysis: AudioAnalysis,
    lyrics: Lyrics?,
    modifier: Modifier = Modifier,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var webView by remember { mutableStateOf<WebView?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var pushCurrent by remember { mutableStateOf<(() -> Unit)?>(null) }

    val push: () -> Unit = push@{
        val view = webView ?: return@push
        if (!loaded) return@push
        val visible = playback.isPlaying && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        val audio = JSONObject()
            .put("available", analysis.available)
            .put("low", analysis.low.toDouble())
            .put("mid", analysis.mid.toDouble())
            .put("high", analysis.high.toDouble())
            .put("amplitude", analysis.amplitude.toDouble())
            .put("beat", analysis.beat.toDouble())
            .put("sampleRateHz", analysis.sampleRateHz)
        val lines = JSONArray()
        lyrics?.syncedLines?.forEach { line ->
            lines.put(JSONObject().put("startMs", line.startMs).put("text", line.text))
        }
        val payload = JSONObject()
            .put("audio", audio)
            .put("lyrics", lines)
            .put("positionMs", playback.positionMs)
            .put("playing", playback.isPlaying)
            .put("visible", visible)
            .put("title", playback.currentTrack?.title.orEmpty())
            .put("artist", playback.currentTrack?.artist.orEmpty())
            .toString()
        view.evaluateJavascript("if (window.AURA) window.AURA.update(${JSONObject.quote(payload)});", null)
    }
    SideEffect { pushCurrent = push }

    LaunchedEffect(playback, analysis, lyrics, loaded) { push() }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                webView = this
                loaded = false
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = false
                settings.allowFileAccess = true
                settings.allowContentAccess = false
                settings.builtInZoomControls = false
                settings.displayZoomControls = false
                settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                WebView.setWebContentsDebuggingEnabled(false)
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        loaded = true
                        pushCurrent?.invoke()
                    }
                }
                loadUrl("file:///android_asset/aura-visualiser/index.html")
            }
        },
        update = { view ->
            webView = view
            pushCurrent = push
            push()
        },
    )

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    webView?.onPause()
                    pushCurrent?.invoke()
                }
                Lifecycle.Event.ON_RESUME -> {
                    webView?.onResume()
                    pushCurrent?.invoke()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            webView?.destroy()
            webView = null
        }
    }
}
