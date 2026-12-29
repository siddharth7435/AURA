/*
 * Copyright (C) 2026 AURA Music Contributors
 *
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of AURA Music, a derivative work of LastWave.
 */

package com.lastwave.app.ui.aura

import android.webkit.JavascriptInterface

/**
 * The complete JS -> native surface, and deliberately nothing more.
 *
 * Security notes:
 *  - Only these three methods are reachable from JavaScript. There is no
 *    reflection, no file access and no generic "invoke" entry point, so a
 *    compromised page cannot reach arbitrary app code.
 *  - Every parameter is treated as untrusted data: the version string is
 *    length-capped, the error string is truncated, and the boolean is coerced.
 *  - Nothing here touches credentials, storage or the network.
 *  - The WebView that hosts this object loads a single local asset and cannot
 *    navigate anywhere, so `AuraNative` only ever answers the AURA bundle.
 */
class AuraVisualiserBridge(
    private val onReady: (version: String) -> Unit,
    private val onAnalysisRequested: (enabled: Boolean) -> Unit,
    private val onError: (message: String) -> Unit,
) {

    @JavascriptInterface
    fun ready(version: String?) {
        val safe = (version ?: "").take(16).filter { it.isLetterOrDigit() || it == '.' }
        onReady(safe)
    }

    @JavascriptInterface
    fun requestAnalysis(enabled: Boolean) {
        onAnalysisRequested(enabled)
    }

    @JavascriptInterface
    fun onError(message: String?) {
        onError((message ?: "unknown").take(200))
    }
}
