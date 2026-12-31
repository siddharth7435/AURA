package com.aura.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aura.music.R
import com.aura.music.domain.ProviderId
import com.aura.music.domain.Track
import java.util.Calendar

@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onSearch: () -> Unit,
    onLibrary: () -> Unit,
    onAlbum: (ProviderId, String) -> Unit,
    onRemotePlaylist: (ProviderId, String) -> Unit,
) {
    val history by viewModel.history.collectAsState()
    val favourites by viewModel.favourites.collectAsState()
    val recommendations by viewModel.recommendations.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val discover by viewModel.discover.collectAsState()
    val discoverLoading by viewModel.discoverLoading.collectAsState()
    val playback by viewModel.playback.collectAsState()
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val greeting = when (hour) { in 5..11 -> "Good morning"; in 12..17 -> "Good afternoon"; else -> "Good evening" }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.Image(
                    painter = painterResource(R.drawable.aura_icon),
                    contentDescription = "AURA",
                    modifier = Modifier.size(38.dp).clip(CircleShape),
                )
                Spacer(Modifier.width(10.dp))
                Text("AURA", fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Spacer(Modifier.weight(1f))
                Icon(Icons.Rounded.Search, contentDescription = "Search", modifier = Modifier.clickable(onClick = onSearch))
            }
            Spacer(Modifier.height(16.dp))
            Text(greeting, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            Text("Let the music move you.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
        }
        item {
            LiquidGlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                onClick = onSearch,
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Text("Search songs, artists, albums…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        if (history.isEmpty()) {
            item {
                EmptyState(
                    title = "Your listening space is ready",
                    message = "Search for a recording and play it. Continue Listening and personal mixes will appear here from your real activity.",
                    action = "Find music",
                    onAction = onSearch,
                )
            }
        } else {
            item { SectionHeader("Continue Listening", "Library", onLibrary) }
            items(history.take(2), key = { it.key }) { track ->
                ContinueListeningCard(
                    track = track,
                    playback = playback,
                    onPlay = { viewModel.play(track) },
                    onOpen = { viewModel.play(track) },
                )
            }
            item { SectionHeader("Recently Played") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(history.take(8), key = { it.key }) { track ->
                        MediaCard(track.title, track.artist, track.artworkUrl, onClick = { viewModel.play(track) })
                    }
                }
            }
        }

        item { SectionHeader("Made For You", subtitle = "Based on your listening") }
        if (recommendations.isEmpty()) {
            item {
                Text(
                    "Play a few songs or add favourites to build a local mix.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else {
            items(recommendations.take(4), key = { it.key }) { track ->
                TrackRow(track, onClick = { viewModel.play(track) })
            }
        }

        if (favourites.isNotEmpty()) {
            item { SectionHeader("Favourite Artists") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(favourites.map { it.artist }.distinct().take(8)) { artist ->
                        AssistChip(onClick = { viewModel.setQuery(artist); onSearch() }, label = { Text(artist) })
                    }
                }
            }
        }

        item { SectionHeader("Discover", "Refresh", { viewModel.loadDiscover() }) }
        if (discoverLoading) {
            item { CircularProgressIndicator(modifier = Modifier.size(24.dp)) }
        }
        if (discover.albums.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(discover.albums.take(8), key = { "${it.provider}:${it.id}" }) { album ->
                        MediaCard(album.title, album.artist, album.artworkUrl) { onAlbum(album.provider, album.id) }
                    }
                }
            }
        }
        if (discover.playlists.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(discover.playlists.take(8), key = { "${it.provider}:${it.id}" }) { playlist ->
                        MediaCard(playlist.title, playlist.owner, playlist.artworkUrl) { onRemotePlaylist(playlist.provider, playlist.id) }
                    }
                }
            }
        }
        if (!discoverLoading && discover.songs.isEmpty() && discover.albums.isEmpty() && discover.playlists.isEmpty()) {
            item {
                Text("Discovery is unavailable right now. Pull to refresh when the provider responds.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (playlists.isNotEmpty()) {
            item { SectionHeader("Your Playlists", "Library", onLibrary) }
            items(playlists.take(3), key = { it.id }) { playlist ->
                TrackRow(
                    track = Track(ProviderId.LOCAL, playlist.id.toString(), playlist.name, "${playlist.tracks.size} songs"),
                    onClick = onLibrary,
                )
            }
        }
    }
}

@Composable
private fun ContinueListeningCard(track: Track, playback: com.aura.music.domain.PlaybackUiState, onPlay: () -> Unit, onOpen: () -> Unit) {
    val active = playback.currentTrack?.key == track.key
    val progress = if (active && playback.durationMs > 0) (playback.positionMs.toFloat() / playback.durationMs).coerceIn(0f, 1f) else 0f
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onOpen).padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AuraArtwork(track.artworkUrl, Modifier.size(62.dp), rounded = 12)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(track.title, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(track.artist, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, maxLines = 1)
                Spacer(Modifier.height(8.dp))
                androidx.compose.material3.LinearProgressIndicator(progress = progress, modifier = Modifier.fillMaxWidth().height(3.dp))
            }
            PlayButton(track, onPlay)
        }
    }
}

@Composable
private fun SectionHeader(title: String, subtitle: String? = null, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(modifier = Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            if (subtitle != null) Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
        Spacer(Modifier.weight(1f))
        if (action != null && onAction != null) Text(action, color = MaterialTheme.colorScheme.primary, modifier = Modifier.clickable(onClick = onAction))
    }
}
