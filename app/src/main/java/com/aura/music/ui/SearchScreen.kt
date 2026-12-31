package com.aura.music.ui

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.aura.music.domain.ProviderId
import com.aura.music.domain.SearchResults

@Composable
fun SearchScreen(
    viewModel: MainViewModel,
    onArtist: (ProviderId, String) -> Unit,
    onAlbum: (ProviderId, String) -> Unit,
    onRemotePlaylist: (ProviderId, String) -> Unit,
) {
    val query by viewModel.searchQuery.collectAsState()
    val provider by viewModel.providerFilter.collectAsState()
    val results by viewModel.searchResults.collectAsState()
    val loading by viewModel.searchLoading.collectAsState()
    val suggestions by viewModel.suggestions.collectAsState()
    val history by viewModel.searchHistory.collectAsState()

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Search", style = MaterialTheme.typography.headlineMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = viewModel::setQuery,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Songs, artists, albums…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = viewModel::clearSearch) { Icon(Icons.Rounded.Close, contentDescription = "Clear search") }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { viewModel.setQuery(query) }),
            )
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FilterChip(selected = provider == null, onClick = { viewModel.setProvider(null) }, label = { Text("All providers") }) }
                item { FilterChip(selected = provider == ProviderId.JIOSAAVN, onClick = { viewModel.setProvider(ProviderId.JIOSAAVN) }, label = { Text("JioSaavn") }) }
                item { FilterChip(selected = provider == ProviderId.YOUTUBE_MUSIC, onClick = { viewModel.setProvider(ProviderId.YOUTUBE_MUSIC) }, label = { Text("YouTube Music") }) }
            }
        }
        if (query.isBlank()) {
            item { Text("Recent searches", style = MaterialTheme.typography.titleMedium) }
            if (history.isEmpty()) item { Text("Your recent searches will appear here.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(history) { recent ->
                        FilterChip(selected = false, onClick = { viewModel.setQuery(recent) }, label = { Text(recent) })
                    }
                }
            }
        } else {
            if (suggestions.isNotEmpty()) {
                item { Text("Suggestions", style = MaterialTheme.typography.titleMedium) }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(suggestions) { suggestion -> FilterChip(selected = false, onClick = { viewModel.setQuery(suggestion) }, label = { Text(suggestion) }) }
                    }
                }
            }
            item {
                if (loading) CircularProgressIndicator(modifier = Modifier.padding(12.dp)) else Text("Results from your selected providers", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            results.errors.forEach { error -> item { ErrorMessage(error) } }
            if (results.songs.isNotEmpty()) {
                item { Text("Songs", style = MaterialTheme.typography.titleLarge) }
                items(results.songs, key = { it.key }) { track ->
                    TrackRow(track, onClick = { viewModel.play(track) }, onFavourite = { viewModel.toggleFavourite(track) })
                }
            }
            if (results.artists.isNotEmpty()) {
                item { Text("Artists", style = MaterialTheme.typography.titleLarge) }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(results.artists, key = { "${it.provider}:${it.id}" }) { artist ->
                            MediaCard(artist.name, "Artist", artist.artworkUrl) { onArtist(artist.provider, artist.id) }
                        }
                    }
                }
            }
            if (results.albums.isNotEmpty()) {
                item { Text("Albums", style = MaterialTheme.typography.titleLarge) }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(results.albums, key = { "${it.provider}:${it.id}" }) { album ->
                            MediaCard(album.title, album.artist, album.artworkUrl) { onAlbum(album.provider, album.id) }
                        }
                    }
                }
            }
            if (results.playlists.isNotEmpty()) {
                item { Text("Playlists", style = MaterialTheme.typography.titleLarge) }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(results.playlists, key = { "${it.provider}:${it.id}" }) { playlist ->
                            MediaCard(playlist.title, playlist.owner, playlist.artworkUrl) { onRemotePlaylist(playlist.provider, playlist.id) }
                        }
                    }
                }
            }
            if (!loading && results.songs.isEmpty() && results.artists.isEmpty() && results.albums.isEmpty() && results.playlists.isEmpty()) {
                item { EmptyState("No recordings found", "Try another spelling or choose both providers.") }
            }
        }
    }
}
