package com.aura.music.playback

import android.content.Context
import android.media.audiofx.Equalizer
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.aura.music.AuraApplication
import com.aura.music.data.AuraSettings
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
    private var latestSettings = AuraSettings()
    private var currentMediaId: String? = null
    private var lastAdaptationAtMs: Long = 0L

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
            override fun onEvents(player: Player, events: Player.Events) {
                maybeAdaptEqualizer()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                currentMediaId = mediaItem?.mediaId
                lastAdaptationAtMs = 0L
                // Never analyse the new item with samples left over from the previous item.
                container.analysis.reset()
                applyEqualizer(latestSettings, null)
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                equalizer?.release()
                equalizer = null
                applyEqualizer(latestSettings, container.analysis.analysis.value)
            }
        })
        session = MediaSession.Builder(this, player!!).setId("aura-playback").build()
        serviceScope.launch {
            container.settings.settings.collect { value ->
                latestSettings = value
                applyEqualizer(value, container.analysis.analysis.value)
                maybeAdaptEqualizer()
            }
        }
        serviceScope.launch {
            container.analysis.analysis.collect { analysis ->
                maybeAdaptEqualizer(analysis)
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    private fun maybeAdaptEqualizer() {
        maybeAdaptEqualizer((application as AuraApplication).container.analysis.analysis.value)
    }

    private fun maybeAdaptEqualizer(analysis: com.aura.music.domain.AudioAnalysis) {
        val currentPlayer = player ?: return
        val mediaId = currentPlayer.currentMediaItem?.mediaId ?: return
        if (currentMediaId == null) currentMediaId = mediaId
        if (currentMediaId != mediaId || !latestSettings.bassIntelligenceEnabled) return
        if (!analysis.available || analysis.amplitude <= 0.02f) return
        val now = System.currentTimeMillis()
        // Analysis arrives frequently; update the audio effect at a bounded, glitch-resistant rate.
        if (now - lastAdaptationAtMs < 1_500L) return
        lastAdaptationAtMs = now
        applyEqualizer(latestSettings, analysis)
    }

    private fun applyEqualizer(settings: AuraSettings, analysis: com.aura.music.domain.AudioAnalysis?) {
        val currentPlayer = player ?: return
        val sessionId = currentPlayer.audioSessionId
        if (sessionId == C.AUDIO_SESSION_ID_UNSET) return
        val profile = BassIntelligence.profile(settings, analysis)
        try {
            if (equalizer == null) equalizer = Equalizer(0, sessionId)
            val effect = equalizer ?: return
            val range = effect.bandLevelRange
            for (band in 0 until effect.numberOfBands) {
                val frequency = effect.getCenterFreq(band.toShort()).toInt()
                val gainDb = when {
                    frequency < 80 -> profile.subbassDb
                    frequency < 250 -> profile.bassDb
                    frequency >= 4_000 -> profile.trebleDb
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
