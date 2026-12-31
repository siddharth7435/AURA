package com.aura.music.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aura.music.domain.Album
import com.aura.music.domain.Artist
import com.aura.music.domain.Playlist
import com.aura.music.domain.ProviderId
import com.aura.music.domain.Track

@Composable
fun CatalogScaffold(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, contentDescription = "Back") }
            Text(title, style = MaterialTheme.typography.titleLarge)
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) { content() }
    }
}

@Composable
fun AlbumScreen(viewModel: MainViewModel, provider: ProviderId, id: String, onBack: () -> Unit) {
    val album by viewModel.albumDetail.collectAsState()
    val error by viewModel.catalogError.collectAsState()
    LaunchedEffect(provider, id) { viewModel.loadAlbum(provider, id) }
    CatalogScaffold("Album", onBack) {
        if (error.loading) CircularProgressIndicator(modifier = Modifier.padding(24.dp))
        error.message?.let { ErrorMessage(it) }
        album?.let { value -> AlbumContent(value, viewModel) }
    }
}

@Composable
private fun AlbumContent(album: Album, viewModel: MainViewModel) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            AuraArtwork(album.artworkUrl, Modifier.fillMaxWidth().height(260.dp), rounded = 22)
            Spacer(Modifier.height(14.dp))
            Text(album.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Text(listOfNotNull(album.artist, album.year?.toString()).joinToString(" · "), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { viewModel.playTracks(album.tracks) }, enabled = album.tracks.isNotEmpty()) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null); Spacer(Modifier.width(6.dp)); Text("Play")
                }
                Button(onClick = { viewModel.setShuffle(true); viewModel.playTracks(album.tracks) }, enabled = album.tracks.isNotEmpty()) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = null); Spacer(Modifier.width(6.dp)); Text("Shuffle")
                }
            }
        }
        if (album.tracks.isEmpty()) item { Text("The provider did not return a tracklist for this album.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(album.tracks, key = { it.key }) { track -> TrackRow(track, onClick = { viewModel.play(track) }) }
    }
}

@Composable
fun ArtistScreen(viewModel: MainViewModel, provider: ProviderId, id: String, onBack: () -> Unit, onAlbum: (ProviderId, String) -> Unit) {
    val artist by viewModel.artistDetail.collectAsState()
    val error by viewModel.catalogError.collectAsState()
    LaunchedEffect(provider, id) { viewModel.loadArtist(provider, id) }
    CatalogScaffold("Artist", onBack) {
        if (error.loading) CircularProgressIndicator(modifier = Modifier.padding(24.dp))
        error.message?.let { ErrorMessage(it) }
        artist?.let { value ->
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    AuraArtwork(value.artworkUrl, Modifier.fillMaxWidth().height(240.dp), rounded = 120)
                    Spacer(Modifier.height(14.dp))
                    Text(value.name, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
                    value.description?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp)) }
                }
                if (value.popularTracks.isNotEmpty()) {
                    item { SectionHeader("Popular Tracks") }
                    items(value.popularTracks, key = { it.key }) { track -> TrackRow(track, onClick = { viewModel.play(track) }) }
                }
                if (value.albums.isNotEmpty()) {
                    item { SectionHeader("Discography") }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(value.albums, key = { "${it.provider}:${it.id}" }) { album ->
                                MediaCard(album.title, album.year?.toString(), album.artworkUrl) { onAlbum(album.provider, album.id) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RemotePlaylistScreen(viewModel: MainViewModel, provider: ProviderId, id: String, onBack: () -> Unit) {
    val playlist by viewModel.remotePlaylistDetail.collectAsState()
    val error by viewModel.catalogError.collectAsState()
    LaunchedEffect(provider, id) { viewModel.loadRemotePlaylist(provider, id) }
    CatalogScaffold("Playlist", onBack) {
        if (error.loading) CircularProgressIndicator(modifier = Modifier.padding(24.dp))
        error.message?.let { ErrorMessage(it) }
        playlist?.let { value ->
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    AuraArtwork(value.artworkUrl, Modifier.fillMaxWidth().height(240.dp), rounded = 22)
                    Spacer(Modifier.height(14.dp))
                    Text(value.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                    Text(listOfNotNull(value.owner, value.description).joinToString(" · "), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { viewModel.playTracks(value.tracks) }, enabled = value.tracks.isNotEmpty()) { Text("Play playlist") }
                }
                items(value.tracks, key = { it.key }) { track -> TrackRow(track, onClick = { viewModel.play(track) }) }
            }
        }
    }
}

@Composable
fun LocalPlaylistScreen(viewModel: MainViewModel, id: Int, onBack: () -> Unit) {
    val playlist by remember(id) { viewModel.playlist(id) }.collectAsState(initial = null)
    var editing by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    val value = playlist
    if (value == null) {
        CatalogScaffold("Playlist", onBack) {
            EmptyState("Playlist unavailable", "It may have been deleted or is still loading.")
        }
        return
    }
    CatalogScaffold(value.name, onBack) {
        LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Row {
                    TextButton(onClick = { name = value.name; editing = true }) { Text("Rename") }
                    TextButton(onClick = { viewModel.deletePlaylist(id); onBack() }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
                Button(onClick = { viewModel.playTracks(value.tracks) }, enabled = value.tracks.isNotEmpty()) { Text("Play playlist") }
                if (value.tracks.isEmpty()) Text("Add tracks from Search or Now Playing.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            itemsIndexed(value.tracks, key = { _, track -> track.key }) { index, track ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { TrackRow(track, onClick = { viewModel.play(track) }) }
                    IconButton(onClick = { viewModel.reorderPlaylist(id, value.tracks.toMutableList().apply { add(index - 1, removeAt(index)) }) }, enabled = index > 0) {
                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up")
                    }
                    IconButton(onClick = { viewModel.reorderPlaylist(id, value.tracks.toMutableList().apply { add(index + 1, removeAt(index)) }) }, enabled = index < value.tracks.lastIndex) {
                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down")
                    }
                    IconButton(onClick = { viewModel.removeFromPlaylist(id, track) }) { Icon(Icons.Rounded.Delete, contentDescription = "Remove") }
                }
                HorizontalDivider()
            }
        }
    }
    if (editing) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("Rename playlist") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true) },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = { viewModel.renamePlaylist(id, name); editing = false }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancel") } },
        )
    }
}
