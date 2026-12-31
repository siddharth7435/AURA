package com.aura.music.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aura.music.domain.ProviderId
import com.aura.music.domain.Track

@Composable
fun LibraryScreen(viewModel: MainViewModel, onPlaylist: (Int) -> Unit) {
    val tracks by viewModel.tracks.collectAsState()
    val favourites by viewModel.favourites.collectAsState()
    val history by viewModel.history.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val favouriteKeys = favourites.map { it.key }.toSet()
    val recentTracks = (history + tracks).distinctBy { it.key }.take(8)
    var showCreate by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    val importAudio = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEach(viewModel::importLocalAudio)
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Library", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { showCreate = true }) { Icon(Icons.Rounded.Add, contentDescription = "Create playlist") }
            }
            Text("${tracks.size} tracks · ${favourites.size} favourites · ${playlists.size} playlists", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item { SectionHeader("Favourite Songs") }
        if (favourites.isEmpty()) {
            item { Text("Favourite a song from Search to keep it here.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            items(favourites.take(5), key = { it.key }) { track ->
                TrackRow(track, onClick = { viewModel.play(track) }, onFavourite = { viewModel.toggleFavourite(track) }, favourite = true)
            }
        }
        item { SectionHeader("My Playlists") }
        if (playlists.isEmpty()) {
            item {
                TextButton(onClick = { showCreate = true }) { Text("Create your first playlist") }
            }
        } else {
            items(playlists, key = { it.id }) { playlist ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onPlaylist(playlist.id) }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AuraArtwork(playlist.tracks.firstOrNull()?.artworkUrl, Modifier.width(52.dp).height(52.dp), rounded = 12)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(playlist.name, fontWeight = FontWeight.Medium)
                        Text("${playlist.tracks.size} songs", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item { SectionHeader("Recent & saved") }
        if (recentTracks.isEmpty()) {
            item { Text("Tracks you play, import, or add to a playlist will appear here.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            items(recentTracks, key = { it.key }) { track ->
                TrackRow(track, onClick = { viewModel.play(track) }, onFavourite = { viewModel.toggleFavourite(track) }, favourite = track.key in favouriteKeys)
            }
        }
        item {
            SectionHeader(
                "Device Music",
                action = "Import audio",
                onAction = { importAudio.launch(arrayOf("audio/*")) },
            )
        }
        val localTracks = tracks.filter { it.provider == ProviderId.LOCAL }
        if (localTracks.isEmpty()) {
            item { Text("Import audio files you own to play them locally.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            items(localTracks, key = { it.key }) { track -> TrackRow(track, onClick = { viewModel.play(track) }) }
        }
    }

    if (showCreate) {
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("Create playlist") },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Playlist name") }, singleLine = true)
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    if (name.isNotBlank()) {
                        viewModel.createPlaylist(name) { showCreate = false; name = "" }
                    }
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Cancel") } },
        )
    }
}
