package com.aura.music.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.aura.music.di.AppContainer
import com.aura.music.domain.Album
import com.aura.music.domain.Artist
import com.aura.music.domain.Playlist
import com.aura.music.domain.ProviderId
import com.aura.music.domain.LyricsProviderId
import com.aura.music.domain.SearchResults
import com.aura.music.domain.Track
import com.aura.music.data.LocalPlaylist
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CatalogError(val message: String? = null, val loading: Boolean = false)

class MainViewModel(private val container: AppContainer) : ViewModel() {
    val tracks = container.library.tracks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val favourites = container.library.favourites.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val history = container.library.history.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val playlists = container.library.playlists.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val searchHistory = container.library.searchHistory.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val playback = container.playback.state.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), container.playback.state.value)
    val settings = container.settings.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), com.aura.music.data.AuraSettings())
    val analysis = container.analysis.analysis.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), container.analysis.analysis.value)

    val searchQuery = MutableStateFlow("")
    val providerFilter = MutableStateFlow<ProviderId?>(null)
    val searchResults = MutableStateFlow(SearchResults())
    val searchLoading = MutableStateFlow(false)
    val suggestions = MutableStateFlow<List<String>>(emptyList())
    val discover = MutableStateFlow(SearchResults())
    val discoverLoading = MutableStateFlow(false)
    val message = MutableStateFlow<String?>(null)
    val albumDetail = MutableStateFlow<Album?>(null)
    val artistDetail = MutableStateFlow<Artist?>(null)
    val remotePlaylistDetail = MutableStateFlow<Playlist?>(null)
    val catalogError = MutableStateFlow<CatalogError>(CatalogError())
    val lyricsDetail = MutableStateFlow<com.aura.music.domain.Lyrics?>(null)
    val lyricsErrors = MutableStateFlow<List<String>>(emptyList())
    val lyricsLoading = MutableStateFlow(false)
    val accountName = MutableStateFlow(container.account.currentAccount()?.email)
    val googleSignInAvailable: Boolean get() = container.account.clientIdConfigured

    private val recommendationEngine = com.aura.music.domain.RecommendationEngine()
    val recommendations = combine(tracks, history, favourites) { all, recent, favourite ->
        recommendationEngine.recommend(recent, favourite, all)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            combine(searchQuery, providerFilter) { query, provider -> query to provider }
                .debounce(350)
                .distinctUntilChanged()
                .collect { (query, provider) ->
                    if (query.isBlank()) {
                        searchResults.value = SearchResults()
                        suggestions.value = emptyList()
                        searchLoading.value = false
                    } else {
                        searchLoading.value = true
                        container.library.addSearch(query)
                        val results = container.music.search(query, provider)
                        searchResults.value = results
                        searchLoading.value = false
                        suggestions.value = runCatching { container.music.suggestions(query) }.getOrDefault(emptyList())
                    }
                }
        }
        loadDiscover()
    }

    fun setQuery(value: String) { searchQuery.value = value }
    fun setProvider(value: ProviderId?) { providerFilter.value = value }
    fun clearSearch() {
        searchQuery.value = ""
        searchResults.value = SearchResults()
        suggestions.value = emptyList()
    }

    fun loadDiscover() {
        viewModelScope.launch {
            discoverLoading.value = true
            discover.value = runCatching { container.music.search("trending", ProviderId.YOUTUBE_MUSIC) }.getOrDefault(SearchResults())
            discoverLoading.value = false
        }
    }

    fun play(track: Track) = container.playback.playQueue(listOf(track))
    fun playTracks(tracks: List<Track>, startIndex: Int = 0) = container.playback.playQueue(tracks, startIndex)
    fun togglePlayPause() = container.playback.togglePlayPause()
    fun next() = container.playback.next()
    fun previous() = container.playback.previous()
    fun seekTo(positionMs: Long) = container.playback.seekTo(positionMs)
    fun refreshPlayback() = container.playback.refreshPosition()
    fun setShuffle(value: Boolean) = container.playback.setShuffle(value)
    fun setRepeat(value: Int) = container.playback.setRepeat(value)
    fun addToQueue(track: Track, playNext: Boolean = false) = container.playback.addToQueue(track, playNext)
    fun removeFromQueue(index: Int) = container.playback.removeFromQueue(index)
    fun clearQueue() = container.playback.clearQueue()

    fun toggleFavourite(track: Track) {
        viewModelScope.launch {
            val favourite = container.library.toggleFavourite(track)
            message.value = if (favourite) "Added to Favourite Songs" else "Removed from Favourite Songs"
        }
    }

    fun createPlaylist(name: String, onCreated: (Int) -> Unit = {}) {
        viewModelScope.launch {
            runCatching { container.library.createPlaylist(name) }.onSuccess { id ->
                message.value = "Playlist created"
                onCreated(id)
            }.onFailure { message.value = it.message ?: "Could not create playlist" }
        }
    }

    fun addToPlaylist(playlistId: Int, track: Track) {
        viewModelScope.launch {
            val added = container.library.addToPlaylist(playlistId, track)
            message.value = if (added) "Added to playlist" else "Track is already in this playlist"
        }
    }

    fun removeFromPlaylist(playlistId: Int, track: Track) {
        viewModelScope.launch { container.library.removeFromPlaylist(playlistId, track.key) }
    }

    fun reorderPlaylist(playlistId: Int, tracks: List<Track>) {
        viewModelScope.launch {
            if (!container.library.reorderPlaylist(playlistId, tracks)) {
                message.value = "Could not reorder playlist"
            }
        }
    }

    fun deletePlaylist(playlistId: Int) {
        viewModelScope.launch { container.library.deletePlaylist(playlistId); message.value = "Playlist deleted" }
    }

    fun renamePlaylist(playlistId: Int, name: String) {
        viewModelScope.launch { container.library.renamePlaylist(playlistId, name) }
    }

    fun playlist(id: Int) = container.library.playlist(id)

    fun loadAlbum(provider: ProviderId, id: String) {
        catalogError.value = CatalogError(loading = true)
        viewModelScope.launch {
            runCatching { container.music.album(provider, id) }
                .onSuccess { albumDetail.value = it; catalogError.value = CatalogError(if (it == null) "Album not found" else null) }
                .onFailure { catalogError.value = CatalogError(it.message ?: "Could not load album") }
            catalogError.value = catalogError.value.copy(loading = false)
        }
    }

    fun loadArtist(provider: ProviderId, id: String) {
        catalogError.value = CatalogError(loading = true)
        viewModelScope.launch {
            runCatching { container.music.artist(provider, id) }
                .onSuccess { artistDetail.value = it; catalogError.value = CatalogError(if (it == null) "Artist not found" else null) }
                .onFailure { catalogError.value = CatalogError(it.message ?: "Could not load artist") }
            catalogError.value = catalogError.value.copy(loading = false)
        }
    }

    fun loadRemotePlaylist(provider: ProviderId, id: String) {
        catalogError.value = CatalogError(loading = true)
        viewModelScope.launch {
            runCatching { container.music.playlist(provider, id) }
                .onSuccess { remotePlaylistDetail.value = it; catalogError.value = CatalogError(if (it == null) "Playlist not found" else null) }
                .onFailure { catalogError.value = CatalogError(it.message ?: "Could not load playlist") }
            catalogError.value = catalogError.value.copy(loading = false)
        }
    }

    fun loadLyrics(track: Track) {
        lyricsLoading.value = true
        lyricsDetail.value = null
        lyricsErrors.value = emptyList()
        viewModelScope.launch {
            val requestedKey = track.key
            val result = container.lyrics.lyricsWithFallback(track, settings.value.lyricsProvider)
            // A slower response for an old track must not replace the current track's lyrics.
            if (playback.value.currentTrack?.key == requestedKey) {
                lyricsDetail.value = result.lyrics
                lyricsErrors.value = result.errors
                lyricsLoading.value = false
            }
        }
    }

    fun setLyricsProvider(provider: LyricsProviderId) {
        if (!provider.integrated) return
        viewModelScope.launch {
            container.settings.setLyricsProvider(provider)
            playback.value.currentTrack?.let(::loadLyrics)
        }
    }

    fun setEq(subbass: Float, bass: Float, treble: Float) {
        viewModelScope.launch { container.settings.setEq(subbass, bass, treble) }
    }

    /** Kept for callers of the original two-band API. */
    fun setEq(bass: Float, treble: Float) {
        viewModelScope.launch { container.settings.setEq(bass, bass, treble) }
    }

    fun setDarkTheme(value: Boolean) {
        viewModelScope.launch { container.settings.setDarkTheme(value) }
    }

    fun setBassIntelligenceEnabled(value: Boolean) {
        viewModelScope.launch { container.settings.setBassIntelligenceEnabled(value) }
    }

    fun setVisualiserEnabled(value: Boolean) {
        viewModelScope.launch { container.settings.setVisualiserEnabled(value) }
    }

    fun importLocalAudio(uri: android.net.Uri) {
        viewModelScope.launch {
            runCatching {
                val track = container.localImporter.import(uri)
                container.library.saveTracks(listOf(track))
                track
            }.onSuccess { track ->
                message.value = "Imported ${track.title}"
            }.onFailure {
                message.value = it.message ?: "Could not import the selected audio"
            }
        }
    }

    fun googleSignInIntent(): android.content.Intent? = container.account.signInIntent()

    fun handleGoogleResult(data: android.content.Intent?) {
        try {
            accountName.value = container.account.accountFromResult(data).email
            message.value = "Google account connected"
        } catch (error: Exception) {
            message.value = error.message ?: "Google sign-in was not completed"
        }
    }

    fun disconnectGoogle() {
        container.account.signOut { accountName.value = null; message.value = "Google account disconnected" }
    }

    fun clearMessage() { message.value = null }
}

class MainViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = MainViewModel(container) as T
}
