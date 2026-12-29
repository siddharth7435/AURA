/*
 * Copyright (C) 2026 AURA Music Contributors
 *
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of AURA Music, a derivative work of LastWave.
 */

package com.lastwave.app.ui.aura

import com.lastwave.app.ui.player.LyricsUiState

/**
 * Carries the currently loaded timed lyrics to the AURA bubble.
 *
 * Why a process-wide holder: the bubble runs in its own Activity and observes
 * playback through a platform MediaSession, which does not carry lyrics. The
 * player's own [LyricsUiState] is only reachable from the Compose player host,
 * so that host publishes here and the bubble reads it. Same process, same
 * application, no IPC and nothing persisted.
 *
 * Only synced lines with real timestamps are published: a bubble showing
 * unsynced text would have to invent a position for each line, which this app
 * does not do.
 */
object AuraLyricsFeed {

    /** One timed line. [t] is milliseconds from track start, offset already applied by the player. */
    data class Line(val t: Long, val text: String)

    @Volatile
    private var current: List<Line> = emptyList()

    /** Key of the track these lines belong to, so a stale track's lyrics are not shown. */
    @Volatile
    private var currentKey: String? = null

    fun update(state: LyricsUiState) {
        when (state) {
            is LyricsUiState.Success -> {
                if (!state.isSynced) {
                    // Unsynced lyrics cannot be synchronised; leave the bubble empty.
                    publish(emptyList(), state.trackKey)
                    return
                }
                val lines = state.lines
                    .asSequence()
                    .filter { it.text.isNotBlank() }
                    // Background/harmony rows would overlap the lead line inside the bubble.
                    .filter { it.role != com.lastwave.app.data.lyrics.VocalRole.BACKGROUND_SUBLINE }
                    .map { Line(it.timeMs, it.text.trim()) }
                    .sortedBy { it.t }
                    .toList()
                publish(lines, state.trackKey)
            }
            LyricsUiState.Idle, LyricsUiState.Loading, LyricsUiState.Empty,
            is LyricsUiState.Error,
            -> publish(emptyList(), null)
        }
    }

    private fun publish(lines: List<Line>, key: String?) {
        currentKey = key
        current = lines
    }

    /** Lines for the track that is playing now, or empty when unknown. */
    fun lines(): List<Line> = current

    /** Track the cached lines belong to, or null. */
    fun trackKey(): String? = currentKey

    fun clear() {
        current = emptyList()
        currentKey = null
    }
}
