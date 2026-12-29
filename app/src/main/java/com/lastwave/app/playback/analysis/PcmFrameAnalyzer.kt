/*
 * Copyright (C) 2026 LastWave Authors (https://github.com/Clash-Projects/LastWave-Native)
 * Copyright (C) 2026 AURA Music Contributors
 *
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of AURA Music, a derivative work of LastWave.
 * AURA Music is free software: you can redistribute it and/or modify it under
 * the terms of the GNU General Public License as published by the Free Software
 * Foundation, version 3 of the License.
 */

package com.lastwave.app.playback.analysis

import androidx.media3.common.C
import androidx.media3.common.Format
import java.nio.ByteBuffer

/**
 * Read-only consumer of the decoded PCM stream.
 *
 * Fed from [com.lastwave.app.playback.NativeProcessingAudioSink.handleBuffer],
 * which is the one place every decoded buffer passes through with its
 * presentation time. Implementations must not mutate [buffer]: work on a
 * duplicate. They run on the audio thread, so they must avoid allocation in the
 * steady state and must never block or throw.
 */
interface PcmFrameAnalyzer {

    /**
     * @param buffer decoded PCM; treat as read-only.
     * @param format the configured output format, or null before configuration.
     * @param presentationTimeUs media time of the buffer's first frame.
     * @param positionUs the sink's currently audible media position.
     * @param playbackSpeed current playback speed (1.0 = realtime).
     * @param bufferDepthUs audio-track buffer depth, or [C.TIME_UNSET].
     */
    fun analyze(
        buffer: ByteBuffer,
        format: Format?,
        presentationTimeUs: Long,
        positionUs: () -> Long,
        playbackSpeed: () -> Float,
        bufferDepthUs: () -> Long = { C.TIME_UNSET },
    )

    /** Discards buffered samples after a seek/route change. */
    fun flush() {}

    /** Full reset when the sink is released. */
    fun reset() {}
}
