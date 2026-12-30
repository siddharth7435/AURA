/*
 * Copyright (C) 2026 AURA Music Contributors
 *
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of AURA Music, a derivative work of LastWave.
 */

package com.lastwave.app.ui.aura

import android.annotation.SuppressLint
import android.graphics.Color
import android.util.Log
import android.view.View
import android.webkit.WebResourceRequest
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.lastwave.app.playback.analysis.AuraAnalysisSource
import com.lastwave.app.playback.analysis.AuraSpectrumAnalyser
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.json.JSONObject

private const val TAG = "AuraVisualiser"

/** Packaged asset built from `visualiser/` by `npm run build`. Fully offline. */
private const val VISUALISER_URL = "file:///android_asset/aura-visualiser/index.html"

/** ~30 Hz bridge cadence: matches display refresh on most panels without flooding JS. */
private const val PUSH_INTERVAL_MS = 33L

/**
 * Hosts the AURA bubble WebView and streams real analysis into it.
 *
 * Why a WebView: the bubble is a Vite-built frontend module (see `visualiser/`),
 * compiled to one self-contained HTML file and shipped inside the APK, so it
 * runs offline with no server and no INTERNET dependency.
 *
 * Data flow, all real measurements:
 *   decoded PCM -> AuraSpectrumAnalyser (FFT) -> this loop -> window.AURA.post()
 *
 * The WebView can call exactly three methods back (see [AuraVisualiserBridge]),
 * loads only the local asset, and cannot navigate anywhere else.
 *
 * @param analyserOverride test hook; defaults to the process analyser.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun AuraVisualiser(
    accentHex: String,
    reducedMotion: Boolean,
    playing: Boolean,
    positionMs: Long,
    durationMs: Long,
    title: String,
    artist: String,
    lyrics: List<AuraLyricsFeed.Line> = emptyList(),
    modifier: Modifier = Modifier,
    analyserOverride: AuraAnalysisSource? = null,
) {
    val analysis: AuraAnalysisSource = analyserOverride ?: AuraSpectrumAnalyser
    var webView by remember { mutableStateOf<WebView?>(null) }
    var pageReady by remember { mutableStateOf(false) }
    /** Non-null when the page could not start; surfaced instead of a black screen. */
    var failure by remember { mutableStateOf<String?>(null) }

    // The push loop reads these through latest-state so it never needs restarting
    // when only the position or title changed.
    val latestPosition by rememberUpdatedState(positionMs)
    val latestDuration by rememberUpdatedState(durationMs)
    val latestPlaying by rememberUpdatedState(playing)
    val latestTitle by rememberUpdatedState(title)
    val latestArtist by rememberUpdatedState(artist)

    val bridge = remember {
        AuraVisualiserBridge(
            onReady = { pageReady = true },
            onAnalysisRequested = { enabled -> analysis.isRequested = enabled },
            onError = { message -> Log.w(TAG, "visualiser reported: $message") },
        )
    }

    Box(modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    // No storage, no geolocation, no popups: this page needs none of it.
                    settings.domStorageEnabled = false
                    settings.setGeolocationEnabled(false)
                    settings.javaScriptCanOpenWindowsAutomatically = false
                    settings.mediaPlaybackRequiresUserGesture = true
                    settings.cacheMode = WebSettings.LOAD_NO_CACHE
                    settings.allowContentAccess = false
                    // Needed to read file:///android_asset; cross-origin file reads stay off.
                    settings.allowFileAccess = true
                    settings.allowFileAccessFromFileURLs = false
                    settings.allowUniversalAccessFromFileURLs = false
                    settings.setSupportZoom(false)
                    settings.builtInZoomControls = false
                    setBackgroundColor(Color.TRANSPARENT)
                    setLayerType(View.LAYER_TYPE_HARDWARE, null)
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    overScrollMode = View.OVER_SCROLL_NEVER

                    webViewClient = object : WebViewClient() {
                        // Only the packaged asset may load; everything else is dropped.
                        override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean =
                            url != VISUALISER_URL && url?.startsWith("file:///android_asset/aura-visualiser/") != true

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean {
                            val url = request?.url?.toString() ?: return true
                            return !url.startsWith("file:///android_asset/aura-visualiser/")
                        }
                    }

                    addJavascriptInterface(bridge, "AuraNative")
                    loadUrl(VISUALISER_URL)
                    webView = this
                }
            },
        )

            if (failure != null) {
                // Never leave a silent black screen: say the visualiser could not
                // start and keep the reason in the logs (tag: AuraVisualiser).
                androidx.compose.material3.Text(
                    text = "Visualiser unavailable",
                    color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.align(androidx.compose.ui.Alignment.Center),
                )
            }
        }


    // The bridge calls back on ready; if it never does, say so rather than
    // leaving the screen black with no explanation.
    LaunchedEffect(webView) {
        delay(8_000L)
        if (!pageReady) {
            failure = failure ?: "page did not signal ready"
            Log.e(TAG, "visualiser page did not become ready within 8s")
        }
    }

    // Push spectrum + transport at a fixed cadence while the page is alive.
    LaunchedEffect(webView, pageReady) {
        val view = webView ?: return@LaunchedEffect
        if (!pageReady) return@LaunchedEffect
        analysis.isRequested = true
        try {
            while (isActive) {
                // Re-asserted every tick: returning from pause must resume analysis
                // even though the loop itself never restarted.
                analysis.isRequested = true
                val spectrum = analysis.snapshot()
                val payload = JSONObject().apply {
                    put(
                        "spectrum",
                        JSONObject().apply {
                            put("bass", spectrum.bass.toDouble())
                            put("lowMid", spectrum.lowMid.toDouble())
                            put("mid", spectrum.mid.toDouble())
                            put("highMid", spectrum.highMid.toDouble())
                            put("treble", spectrum.treble.toDouble())
                            put("rms", spectrum.rms.toDouble())
                            put("beat", spectrum.beat.toDouble())
                            put("transient", spectrum.transient.toDouble())
                        },
                    )
                    put(
                        "state",
                        JSONObject().apply {
                            put("playing", latestPlaying)
                            put("positionMs", latestPosition)
                            put("durationMs", latestDuration)
                            put("title", latestTitle)
                            put("artist", latestArtist)
                        },
                    )
                }
                // evaluateJavascript must run on the UI thread; this coroutine is
                // scoped to composition, which already is the main thread.
                view.evaluateJavascript("window.AURA && window.AURA.post(${JSONObject.quote(payload.toString())})", null)
                delay(PUSH_INTERVAL_MS)
            }
        } finally {
            // Bubble off screen: stop the analyser so a closed visualiser costs no CPU.
            analysis.isRequested = false
        }
    }

    // Lyrics: pushed when the track's timed lines change, not per frame.
    val latestLyrics by rememberUpdatedState(lyrics)
    LaunchedEffect(webView, pageReady, lyrics) {
        val view = webView ?: return@LaunchedEffect
        if (!pageReady) return@LaunchedEffect
        val array = org.json.JSONArray()
        for (line in latestLyrics) {
            array.put(
                JSONObject().apply {
                    put("t", line.t)
                    put("text", line.text)
                },
            )
        }
        val json = JSONObject().put("lyrics", JSONObject().put("lines", array))
        view.evaluateJavascript("window.AURA && window.AURA.post(${JSONObject.quote(json.toString())})", null)
    }

    // Theme/motion are pushed once per change, not per frame.
    LaunchedEffect(webView, pageReady, accentHex, reducedMotion) {
        val view = webView ?: return@LaunchedEffect
        if (!pageReady) return@LaunchedEffect
        val json = JSONObject().apply {
            put("theme", JSONObject().put("accent", accentHex.removePrefix("#")))
            put("motion", JSONObject().put("reduced", reducedMotion))
        }
        view.evaluateJavascript("window.AURA && window.AURA.post(${JSONObject.quote(json.toString())})", null)
    }

    DisposableEffect(webView) {
        onDispose {
            analysis.isRequested = false
            webView?.let { view ->
                view.removeJavascriptInterface("AuraNative")
                view.stopLoading()
                view.loadUrl("about:blank")
                view.destroy()
            }
            webView = null
        }
    }
}
