/*
 * Copyright (C) 2026 AURA Music Contributors
 *
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of AURA Music, a derivative work of LastWave.
 */

package com.lastwave.app.playback.analysis

/**
 * The narrow slice of spectrum analysis a renderer needs.
 *
 * Keeping this interface in the analysis package (rather than in the UI) means
 * the audio thread's implementation stays independent of Compose and WebView
 * code, and a test double can be supplied without touching the singleton.
 */
interface AuraAnalysisSource {

    /**
     * Enables measurement on the audio thread. Set true only while a visualiser
     * is actually on screen: a closed bubble must cost no CPU.
     */
    var isRequested: Boolean

    /** Latest measurement. Lock-free read; all values 0..1. */
    fun snapshot(): AuraSpectrum
}
