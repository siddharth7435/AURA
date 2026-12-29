/*
 * Copyright (C) 2026 AURA Music Contributors
 *
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of AURA Music, a derivative work of LastWave.
 */

package com.lastwave.app.ui.aura

import android.content.ComponentName
import android.media.MediaMetadata
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lastwave.app.playback.MusicPlaybackService
import com.lastwave.app.playback.analysis.AuraSpectrumAnalyser
import kotlinx.coroutines.delay

/**
 * "AURA Bubble" — the reactive music sphere, full screen.
 *
 * Transport data is real: a platform [MediaBrowser] binds to the existing
 * [MusicPlaybackService] (a MediaBrowserServiceCompat) and a [MediaController]
 * reports the live playback state and metadata. Nothing is simulated.
 *
 * Spectrum data comes from [AuraSpectrumAnalyser], fed by the decoded PCM in the
 * audio sink, so the sphere reacts to the audio actually being played.
 *
 * Honest limitation: line-synced lyrics are supported by the visualiser and the
 * bridge, but this screen has no lyric source — lyrics live in the player's
 * LyricsUiState, which is not exposed through the media session. See
 * docs/LIMITATIONS.md.
 */
class AuraBubbleActivity : ComponentActivity() {

    private data class Transport(
        val playing: Boolean = false,
        val positionMs: Long = 0L,
        val durationMs: Long = 0L,
        val title: String = "",
        val artist: String = "",
    )

    private val transport = mutableStateOf(Transport())
    private var browser: MediaBrowser? = null
    private var controller: MediaController? = null

    private val controllerCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = refreshTransport()

        override fun onMetadataChanged(metadata: MediaMetadata?) = refreshTransport()

        override fun onSessionDestroyed() = refreshTransport()
    }

    private val connectionCallback = object : MediaBrowser.ConnectionCallback() {
        override fun onConnected() {
            val token = runCatching { browser?.sessionToken }.getOrNull() ?: return
            val created = runCatching {
                MediaController(this@AuraBubbleActivity, token).also {
                    it.registerCallback(controllerCallback)
                }
            }.getOrNull() ?: return
            controller = created
            refreshTransport()
        }

        override fun onConnectionFailed() {
            // Service not running yet: the bubble still animates on the analyser
            // singleton (which stays silent until audio starts). No fake data.
            refreshTransport()
        }

        override fun onConnectionSuspended() = refreshTransport()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        connectToPlaybackService()

        setContent {
            val current = transport.value
            AuraBubbleScreen(
                transport = current,
                onClose = { finish() },
            )
        }
    }

    private fun connectToPlaybackService() {
        val component = ComponentName(this, MusicPlaybackService::class.java)
        browser = MediaBrowser(this, component, connectionCallback, null).also { it.connect() }
    }

    /** Reads the controller and projects the live position forward to "now". */
    private fun refreshTransport() {
        val playbackState = controller?.playbackState
        val metadata = controller?.metadata
        val playing = playbackState?.state == PlaybackState.STATE_PLAYING

        val base = playbackState?.position ?: 0L
        val sinceUpdate = SystemClock.elapsedRealtime() - (playbackState?.lastPositionUpdateTime ?: 0L)
        val speed = playbackState?.playbackSpeed ?: 1f
        val projected = if (playing && sinceUpdate > 0L) {
            base + (sinceUpdate * speed).toLong()
        } else {
            base
        }
        val duration = metadata?.duration ?: 0L

        transport.value = Transport(
            playing = playing,
            positionMs = if (duration > 0L) projected.coerceIn(0L, duration) else projected,
            durationMs = if (duration > 0L) duration else 0L,
            title = metadata?.description?.title?.toString().orEmpty(),
            artist = metadata?.description?.subtitle?.toString().orEmpty(),
        )
    }

    override fun onDestroy() {
        AuraSpectrumAnalyser.isRequested = false
        controller?.let { runCatching { it.unregisterCallback(controllerCallback) } }
        controller = null
        browser?.let { runCatching { it.disconnect() } }
        browser = null
        super.onDestroy()
    }

    @Composable
    private fun AuraBubbleScreen(transport: Transport, onClose: () -> Unit) {
        // Local ticker: the media session only notifies on state changes, so the
        // position is advanced here to keep the bubble's progress truthful.
        LaunchedEffect(transport.playing) {
            while (true) {
                delay(500L)
                refreshTransport()
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            AuraVisualiser(
                accentHex = ACCENT_HEX,
                reducedMotion = false,
                playing = transport.playing,
                positionMs = transport.positionMs,
                durationMs = transport.durationMs,
                title = transport.title,
                artist = transport.artist,
                modifier = Modifier.fillMaxSize(),
            )

            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Close",
                    tint = Color.White.copy(alpha = 0.75f),
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 28.dp, start = 32.dp, end = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = transport.title.ifBlank { "AURA" },
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (transport.artist.isNotBlank()) {
                    Text(
                        text = transport.artist,
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
            }
        }
    }

    private companion object {
        /** AURA lavender. Matches the design system accent. */
        const val ACCENT_HEX = "C9AFFA"
    }
}
