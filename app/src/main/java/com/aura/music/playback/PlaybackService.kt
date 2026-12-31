package com.aura.music.playback

import android.content.Context
import android.media.audiofx.Equalizer
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.aura.music.AuraApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var player: ExoPlayer? = null
    private var session: MediaSession? = null
    private var equalizer: Equalizer? = null
    private var bassDb = 0f
    private var trebleDb = 0f

    override fun onCreate() {
        super.onCreate()
        val container = (application as AuraApplication).container
        val analyzer = container.analysis
        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(false)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(AuraAnalysisAudioProcessor(analyzer)))
                    .build()
            }
        }
        player = ExoPlayer.Builder(this)
            .setRenderersFactory(renderersFactory)
            .setHandleAudioBecomingNoisy(true)
            .build()
        player?.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                equalizer?.release()
                equalizer = null
                applyEqualizer(bassDb, trebleDb)
            }
        })
        session = MediaSession.Builder(this, player!!).setId("aura-playback").build()
        serviceScope.launch {
            container.settings.settings.collect { value ->
                bassDb = value.bassDb
                trebleDb = value.trebleDb
                applyEqualizer(bassDb, trebleDb)
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    private fun applyEqualizer(bass: Float, treble: Float) {
        val currentPlayer = player ?: return
        val sessionId = currentPlayer.audioSessionId
        if (sessionId == C.AUDIO_SESSION_ID_UNSET) return
        try {
            if (equalizer == null) equalizer = Equalizer(0, sessionId)
            val effect = equalizer ?: return
            val range = effect.bandLevelRange
            for (band in 0 until effect.numberOfBands) {
                val frequency = effect.getCenterFreq(band.toShort()).toInt()
                val gainDb = when {
                    frequency < 250 -> bass
                    frequency >= 4_000 -> treble
                    else -> 0f
                }
                val level = (gainDb * 100).toInt()
                    .coerceIn(range[0].toInt(), range[1].toInt())
                    .toShort()
                effect.setBandLevel(band.toShort(), level)
            }
            effect.enabled = true
        } catch (_: Exception) {
            // Some devices do not expose a configurable effect for this audio session.
            equalizer?.release()
            equalizer = null
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        equalizer?.release()
        equalizer = null
        session?.release()
        player?.release()
        session = null
        player = null
        super.onDestroy()
    }
}
