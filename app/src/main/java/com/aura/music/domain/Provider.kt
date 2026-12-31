package com.aura.music.domain

enum class ProviderErrorKind { NETWORK, RATE_LIMIT, UNAVAILABLE, UNSUPPORTED, INVALID_RESPONSE }

class ProviderException(
    message: String,
    val kind: ProviderErrorKind = ProviderErrorKind.UNAVAILABLE,
    cause: Throwable? = null,
) : Exception(message, cause)

/**
 * A provider declares only the operations it can actually perform. Default methods are
 * deliberately unsupported rather than returning empty or simulated catalog data.
 */
interface MusicProvider {
    val id: ProviderId
    val capabilities: Set<ProviderCapability>

    suspend fun searchSongs(query: String): List<Track> = emptyList()
    suspend fun searchArtists(query: String): List<Artist> = emptyList()
    suspend fun searchAlbums(query: String): List<Album> = emptyList()
    suspend fun searchPlaylists(query: String): List<Playlist> = emptyList()
    suspend fun album(id: String): Album? = null
    suspend fun artist(id: String): Artist? = null
    suspend fun playlist(id: String): Playlist? = null
    suspend fun suggestions(query: String): List<String> = emptyList()

    suspend fun search(query: String): SearchResults = SearchResults(
        songs = searchSongs(query),
        artists = searchArtists(query),
        albums = searchAlbums(query),
        playlists = searchPlaylists(query),
    )

    suspend fun resolve(track: Track): ResolvedStream = throw ProviderException(
        "This provider does not expose an authorised playback resolver.",
        ProviderErrorKind.UNSUPPORTED,
    )
}

class ProviderRegistry(providers: List<MusicProvider>) {
    private val providers = providers.associateBy { it.id }
    val all: List<MusicProvider> get() = providers.values.toList()
    operator fun get(id: ProviderId): MusicProvider? = providers[id]
}
