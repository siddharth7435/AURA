package com.aura.music.data

import com.aura.music.domain.Album
import com.aura.music.domain.Artist
import com.aura.music.domain.MusicProvider
import com.aura.music.domain.Playlist
import com.aura.music.domain.ProviderCapability
import com.aura.music.domain.ProviderErrorKind
import com.aura.music.domain.ProviderException
import com.aura.music.domain.ProviderId
import com.aura.music.domain.ProviderRegistry
import com.aura.music.domain.RecordingMatcher
import com.aura.music.domain.ResolvedStream
import com.aura.music.domain.SearchResults
import com.aura.music.domain.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

class MusicRepository(
    private val providers: ProviderRegistry,
    private val library: LibraryRepository,
) {
    suspend fun search(query: String, providerFilter: ProviderId? = null): SearchResults {
        if (query.isBlank()) return SearchResults()
        val selected = providers.all.filter { providerFilter == null || it.id == providerFilter }
        if (selected.isEmpty()) return SearchResults(errors = listOf("No provider selected."))
        val responses = coroutineScope {
            selected.map { provider ->
                async {
                    try {
                        provider to Result.success(provider.search(query))
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        provider to Result.failure(error)
                    }
                }
            }.awaitAll()
        }
        val songs = responses.mapNotNull { (provider, result) ->
            result.getOrNull()?.songs?.map { it }
        }.flatten()
        val errors = responses.mapNotNull { (provider, result) ->
            result.exceptionOrNull()?.let { "${provider.id.label}: ${it.message ?: "request failed"}" }
        }
        return SearchResults(
            songs = RecordingMatcher.deduplicate(songs),
            artists = responses.mapNotNull { it.second.getOrNull()?.artists }.flatten().distinctBy { "${it.provider}:${it.id}" },
            albums = responses.mapNotNull { it.second.getOrNull()?.albums }.flatten().distinctBy { "${it.provider}:${it.id}" },
            playlists = responses.mapNotNull { it.second.getOrNull()?.playlists }.flatten().distinctBy { "${it.provider}:${it.id}" },
            errors = errors,
        )
    }

    suspend fun suggestions(query: String): List<String> = providers.all
        .filter { it.id == ProviderId.YOUTUBE_MUSIC }
        .firstOrNull()?.suggestions(query).orEmpty()

    suspend fun album(provider: ProviderId, id: String): Album? = providers[provider]?.album(id)
    suspend fun artist(provider: ProviderId, id: String): Artist? = providers[provider]?.artist(id)
    suspend fun playlist(provider: ProviderId, id: String): Playlist? = providers[provider]?.playlist(id)

    suspend fun resolve(track: Track): ResolvedStream {
        if (track.provider == ProviderId.LOCAL &&
            (track.providerId.startsWith("file://") || track.providerId.startsWith("content://"))
        ) {
            return ResolvedStream(track = track, url = track.providerId)
        }
        val primary = providers[track.provider]
        var firstError: Throwable? = null
        if (primary != null && ProviderCapability.PLAYBACK in primary.capabilities) {
            try {
                return primary.resolve(track)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                firstError = error
            }
        }

        val alternatives = providers.all.filter {
            it.id != track.provider && ProviderCapability.PLAYBACK in it.capabilities
        }
        for (provider in alternatives) {
            try {
                val candidates = provider.searchSongs("${track.title} ${track.artist}")
                val match = RecordingMatcher.bestMatch(track, candidates) ?: continue
                return provider.resolve(match)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Try the next provider; the final error explains that no authorised source matched.
            }
        }
        throw ProviderException(
            "No authorised playable source matched this recording. ${firstError?.message.orEmpty()}",
            ProviderErrorKind.UNSUPPORTED,
            firstError,
        )
    }

    suspend fun prepareForPlayback(track: Track) = library.saveTracks(listOf(track))
}
