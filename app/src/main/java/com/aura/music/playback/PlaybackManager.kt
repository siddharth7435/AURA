package com.aura.music.playback

import android.content.ComponentName
import android.content.Context
import android.media.Equalizer
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.aura.music.data.LibraryRepository
import com.aura.music.data.MusicRepository
import com.aura.music.data.SettingsRepository
import com.aura.music.domain.AudioAnalysis
import com.aura.music.domain.PlaybackUiState
import com.aura.music.domain.ProviderId
import com.aura.music.domain.ResolvedStream
import com.aura.music.domain.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class PlaybackManager(
    context: Context,
    private val music: MusicRepository,
    private val library: LibraryRepository,
    settings: SettingsRepository,
    val analysis: SpectrumAnalyzer,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutationLock = Mutex()
    private val store = PlaybackStateStore(appContext)
    private val _state = kotlinx.coroutines.flow.MutableStateFlow(PlaybackUiState())
    val state = _state
    private var controller: MediaController? = null
    private var equalizer: Equalizer? = null
    private var currentEq = Pair(0f, 0f)
    private var restored = false

    init {
        scope.launch {
            settings.settings.collect { value ->
                currentEq = value.bassDb to value.trebleDb
                applyEqualizer(value.bassDb, value.trebleDb)
            }
        }
        connect()
    }

    private fun connect() {
        val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        future.addListener({
            try {
                val created = future.get()
                controller = created
                created.addListener(object : Player.Listener {
                    override fun onEvents(player: Player, events: Player.Events) = publish()
                    override fun onPlayerError(error: PlaybackException) {
                        _state.value = _state.value.copy(
                            isPlaying = false,
                            isBuffering = false,
                            errorMessage = error.message ?: "Playback failed",
                        )
                    }
                })
                publish()
                applyEqualizer(currentEq.first, currentEq.second)
                scope.launch { restoreIfNeeded() }
            } catch (_: Exception) {
                _state.value = _state.value.copy(connected = false, errorMessage = "Playback service is unavailable")
            }
        }, ContextCompat.getMainExecutor(appContext))
    }

    private fun publish() {
        val player = controller ?: return
        val current = player.currentMediaItem?.toTrack(player.duration)
        val queue = (0 until player.mediaItemCount).mapNotNull { player.getMediaItemAt(it).toTrack(player.duration) }
        _state.value = PlaybackUiState(
            currentTrack = current,
            isPlaying = player.isPlaying,
            isBuffering = player.playbackState == Player.STATE_BUFFERING,
            positionMs = player.currentPosition.coerceAtLeast(0),
            durationMs = player.duration.takeIf { it != C.TIME_UNSET }?.coerceAtLeast(0) ?: current?.durationMs ?: 0L,
            shuffleEnabled = player.shuffleModeEnabled,
            repeatMode = player.repeatMode,
            queue = queue,
            connected = true,
        )
        val keys = queue.map { it.key }
        scope.launch {
            store.save(current?.key, player.currentPosition, keys.ifEmpty { current?.key?.let(::listOf).orEmpty() })
        }
    }

    fun refreshPosition() {
        val player = controller ?: return
        _state.value = _state.value.copy(
            positionMs = player.currentPosition.coerceAtLeast(0),
            durationMs = player.duration.takeIf { it != C.TIME_UNSET }?.coerceAtLeast(0) ?: _state.value.durationMs,
            isPlaying = player.isPlaying,
            isBuffering = player.playbackState == Player.STATE_BUFFERING,
        )
    }

    fun playQueue(tracks: List<Track>, startIndex: Int = 0, autoplay: Boolean = true) {
        if (tracks.isEmpty()) return
        scope.launch {
            mutationLock.withLock {
                _state.value = _state.value.copy(errorMessage = null, isBuffering = true)
                val resolved = mutableListOf<ResolvedStream>()
                val failures = mutableListOf<String>()
                tracks.forEach { track ->
                    try {
                        music.prepareForPlayback(track)
                        resolved += music.resolve(track)
                    } catch (error: Exception) {
                        failures += "${track.title}: ${error.message ?: "unavailable"}"
                    }
                }
                if (resolved.isEmpty()) {
                    _state.value = _state.value.copy(isBuffering = false, errorMessage = failures.firstOrNull() ?: "No playable source")
                    return@withLock
                }
                val player = controller
                if (player == null) {
                    _state.value = _state.value.copy(isBuffering = false, errorMessage = "Playback service is not connected")
                    return@withLock
                }
                val requested = resolved.getOrNull(startIndex.coerceIn(0, resolved.lastIndex)) ?: resolved.first()
                val items = resolved.map { it.toMediaItem() }
                player.setMediaItems(items, items.indexOfFirst { it.mediaId == requested.track.key }.coerceAtLeast(0))
                player.prepare()
                player.playWhenReady = autoplay
                publish()
                if (failures.isNotEmpty()) _state.value = _state.value.copy(errorMessage = failures.joinToString(" • "))
            }
        }
    }

    fun togglePlayPause() {
        val player = controller ?: return
        if (player.isPlaying) player.pause() else player.play()
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs.coerceIn(0L, controller?.duration?.takeIf { it != C.TIME_UNSET } ?: Long.MAX_VALUE))
        refreshPosition()
    }

    fun next() = controller?.seekToNext()
    fun previous() = controller?.seekToPrevious()
    fun setShuffle(enabled: Boolean) { controller?.shuffleModeEnabled = enabled }
    fun setRepeat(mode: Int) { controller?.repeatMode = mode }

    fun addToQueue(track: Track, playNext: Boolean = false) {
        scope.launch {
            mutationLock.withLock {
                try {
                    val stream = music.resolve(track)
                    val player = controller ?: return@withLock
                    music.prepareForPlayback(track)
                    val item = stream.toMediaItem()
                    if (playNext) player.addMediaItem((player.currentMediaItemIndex + 1).coerceAtLeast(0), item)
                    else player.addMediaItem(item)
                    publish()
                } catch (error: Exception) {
                    _state.value = _state.value.copy(errorMessage = error.message ?: "Could not add track")
                }
            }
        }
    }

    fun removeFromQueue(index: Int) {
        val player = controller ?: return
        if (index in 0 until player.mediaItemCount) player.removeMediaItem(index)
        publish()
    }

    fun clearQueue() {
        controller?.clearMediaItems()
        publish()
    }

    private suspend fun restoreIfNeeded() {
        if (restored) return
        restored = true
        val player = controller ?: return
        if (player.mediaItemCount > 0) return
        val stored = store.load()
        val keys = stored.queueKeys.ifEmpty { stored.trackKey?.let(::listOf).orEmpty() }
        if (keys.isEmpty()) return
        val tracks = library.getTracks(keys.toSet()).sortedBy { keys.indexOf(it.key) }
        if (tracks.isNotEmpty()) playQueue(tracks, autoplay = false)
    }

    private fun applyEqualizer(bassDb: Float, trebleDb: Float) {
        val player = controller ?: return
        try {
            if (equalizer == null) equalizer = Equalizer(0, player.audioSessionId)
            val effect = equalizer ?: return
            val range = effect.bandLevelRange
            for (band in 0 until effect.numberOfBands) {
                val frequency = effect.getCenterFreq(band.toShort()).toInt()
                val gainDb = when {
                    frequency < 250 -> bassDb
                    frequency >= 4_000 -> trebleDb
                    else -> 0f
                }
                val level = (gainDb * 100).toInt().coerceIn(range[0].toInt(), range[1].toInt()).toShort()
                effect.setBandLevel(band.toShort(), level)
            }
            effect.enabled = true
        } catch (_: Exception) {
            // Some devices do not expose a configurable audio effect for this session.
            equalizer?.release()
            equalizer = null
        }
    }

    fun close() {
        equalizer?.release()
        controller?.release()
        scope.cancel()
    }

    private fun ResolvedStream.toMediaItem(): MediaItem {
        val extras = Bundle().apply {
            putString("provider", track.provider.name)
            putString("providerId", track.providerId)
            putLong("durationMs", track.durationMs ?: 0L)
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .setArtworkUri(track.artworkUrl?.let { android.net.Uri.parse(it) })
            .setExtras(extras)
            .build()
        return MediaItem.Builder()
            .setMediaId(track.key)
            .setUri(streamUri())
            .setMediaMetadata(metadata)
            .build()
    }

    private fun ResolvedStream.streamUri() = android.net.Uri.parse(url)

    private fun MediaItem.toTrack(fallbackDuration: Long): Track? {
        val extras = mediaMetadata.extras ?: return null
        val providerName = extras.getString("provider") ?: return null
        val providerId = extras.getString("providerId") ?: return null
        val provider = runCatching { ProviderId.valueOf(providerName) }.getOrDefault(ProviderId.LOCAL)
        return Track(
            provider = provider,
            providerId = providerId,
            title = mediaMetadata.title?.toString().orEmpty(),
            artist = mediaMetadata.artist?.toString().orEmpty(),
            album = mediaMetadata.albumTitle?.toString(),
            artworkUrl = mediaMetadata.artworkUri?.toString(),
            durationMs = extras.getLong("durationMs").takeIf { it > 0 } ?: fallbackDuration.takeIf { it != C.TIME_UNSET },
        )
    }
}
