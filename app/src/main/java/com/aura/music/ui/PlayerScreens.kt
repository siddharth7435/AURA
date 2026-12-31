package com.aura.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.aura.music.domain.LyricsProviderId
import com.aura.music.domain.PlaybackUiState
import com.aura.music.domain.Track
import kotlinx.coroutines.delay

@Composable
fun NowPlayingScreen(viewModel: MainViewModel, onBack: () -> Unit, onQueue: () -> Unit, onLyrics: () -> Unit) {
    val playback by viewModel.playback.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val analysis by viewModel.analysis.collectAsState()
    val lyrics by viewModel.lyricsDetail.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val favourites by viewModel.favourites.collectAsState()
    var showMore by remember { mutableStateOf(false) }
    var showPlaylistPicker by remember { mutableStateOf(false) }
    val track = playback.currentTrack

    LaunchedEffect(Unit) {
        while (true) {
            delay(500)
            viewModel.refreshPlayback()
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, contentDescription = "Back") }
            Text("Now Playing", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Box {
                IconButton(onClick = { showMore = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "More actions") }
                DropdownMenu(expanded = showMore, onDismissRequest = { showMore = false }) {
                    if (track != null) {
                        DropdownMenuItem(
                            text = { Text(if (favourites.any { it.key == track.key }) "Remove favourite" else "Add favourite") },
                            onClick = { viewModel.toggleFavourite(track); showMore = false },
                        )
                        DropdownMenuItem(text = { Text("Play next") }, onClick = { viewModel.addToQueue(track, true); showMore = false })
                        DropdownMenuItem(text = { Text("Add to queue") }, onClick = { viewModel.addToQueue(track); showMore = false })
                        DropdownMenuItem(text = { Text("Add to playlist") }, onClick = { showPlaylistPicker = true; showMore = false })
                    }
                }
            }
        }
        if (track == null) {
            EmptyState("Nothing playing", "Choose a song from Search to start AURA playback.")
            return@Column
        }

        if (settings.visualiserEnabled) {
            AuraWaveBubble(
                playback = playback,
                analysis = analysis,
                lyrics = lyrics,
                modifier = Modifier.fillMaxWidth().height(320.dp),
            )
        } else {
            AuraArtwork(track.artworkUrl, Modifier.fillMaxWidth().height(300.dp), rounded = 26)
        }
        Spacer(Modifier.height(18.dp))
        Text(track.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Text(track.artist, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
        if (track.album != null) Text(track.album, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(16.dp))
        val duration = playback.durationMs.coerceAtLeast(1L)
        Slider(
            value = playback.positionMs.coerceIn(0L, duration).toFloat(),
            onValueChange = { viewModel.seekTo(it.toLong()) },
            valueRange = 0f..duration.toFloat(),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(formatDuration(playback.positionMs), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            Spacer(Modifier.weight(1f))
            Text(formatDuration(if (playback.durationMs > 0) playback.durationMs else track.durationMs), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
        Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { viewModel.setShuffle(!playback.shuffleEnabled) }) {
                Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle", tint = if (playback.shuffleEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = viewModel::previous) { Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous") }
            IconButton(
                onClick = viewModel::togglePlayPause,
                modifier = Modifier.size(68.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
            ) {
                Icon(if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = if (playback.isPlaying) "Pause" else "Play", modifier = Modifier.size(34.dp), tint = MaterialTheme.colorScheme.onPrimary)
            }
            IconButton(onClick = viewModel::next) { Icon(Icons.Rounded.SkipNext, contentDescription = "Next") }
            IconButton(onClick = { viewModel.setRepeat((playback.repeatMode + 1) % 3) }) {
                Icon(if (playback.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, contentDescription = "Repeat", tint = if (playback.repeatMode != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            TextButton(onClick = onQueue) { Icon(Icons.Rounded.QueueMusic, contentDescription = null); Spacer(Modifier.width(6.dp)); Text("Queue") }
            TextButton(onClick = onLyrics) { Text("Lyrics") }
        }
        HorizontalDivider()
        Text("Source · ${track.provider.label}", modifier = Modifier.fillMaxWidth().padding(top = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Quality · Not reported by the source", modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        playback.errorMessage?.let { ErrorMessage(it) }
    }

    if (showPlaylistPicker && track != null) {
        AlertDialog(
            onDismissRequest = { showPlaylistPicker = false },
            title = { Text("Add to playlist") },
            text = {
                if (playlists.isEmpty()) Text("Create a playlist in Library first.")
                else LazyColumn { items(playlists, key = { it.id }) { playlist -> TextButton(onClick = { viewModel.addToPlaylist(playlist.id, track); showPlaylistPicker = false }) { Text("${playlist.name} · ${playlist.tracks.size} songs") } } }
            },
            confirmButton = { TextButton(onClick = { showPlaylistPicker = false }) { Text("Close") } },
        )
    }
}

@Composable
fun QueueScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val playback by viewModel.playback.collectAsState()
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, contentDescription = "Back") }
            Text("Queue", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = viewModel::clearQueue) { Text("Clear") }
        }
        if (playback.queue.isEmpty()) EmptyState("Queue is empty", "Play a song or add one from Now Playing.")
        LazyColumn {
            items(playback.queue.withIndex().toList(), key = { it.index }) { (index, track) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { TrackRow(track, onClick = { viewModel.playTracks(playback.queue, index) }) }
                    IconButton(onClick = { viewModel.removeFromQueue(index) }) { Text("Remove") }
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
fun LyricsScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val playback by viewModel.playback.collectAsState()
    val lyrics by viewModel.lyricsDetail.collectAsState()
    val lyricsErrors by viewModel.lyricsErrors.collectAsState()
    val loading by viewModel.lyricsLoading.collectAsState()
    val analysis by viewModel.analysis.collectAsState()
    val settings by viewModel.settings.collectAsState()
    var showProviders by remember { mutableStateOf(false) }
    val track = playback.currentTrack
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, contentDescription = "Back") }
            Text("Lyrics", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = { showProviders = true }) { Text("Sources") }
        }
        if (track == null) {
            EmptyState("No track selected", "Play a song to load available lyrics.")
        } else {
            LiquidGlassSurface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp)) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AuraWaveBubble(
                        playback = playback,
                        analysis = analysis,
                        lyrics = lyrics,
                        modifier = Modifier.fillMaxWidth().height(270.dp),
                    )
                    Text(track.artist, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "Source · ${lyrics?.source ?: settings.lyricsProvider.label}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    if (lyrics?.isGenerated == true) {
                        Text(
                            "AURA Original · AI-generated lyrics, not a licensed source",
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
            lyricsErrors.forEach { error ->
                Spacer(Modifier.height(10.dp))
                ErrorMessage(error)
            }
            Spacer(Modifier.height(16.dp))
            when {
                loading -> CircularProgressIndicator(modifier = Modifier.padding(24.dp).align(Alignment.CenterHorizontally))
                lyrics == null -> EmptyState("Lyrics unavailable", "No real provider returned lyrics for this recording.")
                lyrics!!.syncedLines.isEmpty() -> Text(
                    lyrics!!.plainText ?: "No lyrics available",
                    style = MaterialTheme.typography.bodyLarge,
                )
                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        lyrics!!.syncedLines.forEachIndexed { index, line ->
                            val current = playback.positionMs >= line.startMs &&
                                (lyrics!!.syncedLines.getOrNull(index + 1)?.startMs ?: Long.MAX_VALUE) > playback.positionMs
                            Text(
                                line.text,
                                modifier = Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (current) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                                    .padding(12.dp),
                                color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                style = if (current) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showProviders) {
        AlertDialog(
            onDismissRequest = { showProviders = false },
            title = { Text("Lyrics sources") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()).heightIn(max = 360.dp)) {
                    Text(
                        "Only verified public integrations can be selected. Unavailable sources are labeled honestly.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    LyricsProviderId.values().forEach { provider ->
                        TextButton(
                            enabled = provider.integrated,
                            onClick = {
                                viewModel.setLyricsProvider(provider)
                                showProviders = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(horizontalAlignment = Alignment.Start) {
                                Text(provider.label)
                                if (!provider.integrated) {
                                    Text("Not integrated", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showProviders = false }) { Text("Close") } },
        )
    }
}
