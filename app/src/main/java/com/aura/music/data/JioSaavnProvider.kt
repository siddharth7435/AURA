package com.aura.music.data

import com.aura.music.domain.Album
import com.aura.music.domain.Artist
import com.aura.music.domain.MediaType
import com.aura.music.domain.MusicProvider
import com.aura.music.domain.Playlist
import com.aura.music.domain.ProviderCapability
import com.aura.music.domain.ProviderErrorKind
import com.aura.music.domain.ProviderException
import com.aura.music.domain.ProviderId
import com.aura.music.domain.ResolvedStream
import com.aura.music.domain.Track
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl

/** Native adapter for JioSaavn's observable catalog endpoints. No stream decryption is performed. */
class JioSaavnProvider(private val http: AuraHttpClient) : MusicProvider {
    override val id = ProviderId.JIOSAAVN
    override val capabilities = setOf(
        ProviderCapability.SEARCH,
        ProviderCapability.PLAYBACK,
        ProviderCapability.ALBUM_DETAILS,
        ProviderCapability.ARTIST_DETAILS,
        ProviderCapability.PLAYLIST_DETAILS,
    )

    private val headers = mapOf(
        "User-Agent" to "AURA-Music/1.0 (Android)",
        "Referer" to "https://www.jiosaavn.com/",
        "Accept-Language" to "en-IN,en;q=0.9",
    )

    override suspend fun searchSongs(query: String): List<Track> =
        search(query, MediaType.SONG).mapNotNull { parseTrack(it) }.distinctBy { it.key }

    override suspend fun searchArtists(query: String): List<Artist> =
        search(query, MediaType.ARTIST).mapNotNull { parseArtist(it) }.distinctBy { it.id }

    override suspend fun searchAlbums(query: String): List<Album> =
        search(query, MediaType.ALBUM).mapNotNull { parseAlbum(it) }.distinctBy { it.id }

    override suspend fun searchPlaylists(query: String): List<Playlist> =
        search(query, MediaType.PLAYLIST).mapNotNull { parsePlaylist(it) }.distinctBy { it.id }

    override suspend fun album(id: String): Album? {
        val root = call("album.getDetails", mapOf("albid" to id))
        return root.walkObjects().mapNotNull { parseAlbum(it) }
            .firstOrNull { it.id == id } ?: root.walkObjects().mapNotNull { parseAlbum(it) }.firstOrNull()
    }

    override suspend fun artist(id: String): Artist? {
        val root = call("artist.getDetails", mapOf("id" to id))
        return root.walkObjects().mapNotNull { parseArtist(it) }
            .firstOrNull { it.id == id } ?: root.walkObjects().mapNotNull { parseArtist(it) }.firstOrNull()
    }

    override suspend fun playlist(id: String): Playlist? {
        val root = call("playlist.getDetails", mapOf("id" to id))
        return root.walkObjects().mapNotNull { parsePlaylist(it) }
            .firstOrNull { it.id == id } ?: root.walkObjects().mapNotNull { parsePlaylist(it) }.firstOrNull()
    }

    override suspend fun resolve(track: Track): ResolvedStream {
        val root = call("song.getDetails", mapOf("pids" to track.providerId))
        val song = root.walkObjects().firstOrNull { parseTrack(it)?.providerId == track.providerId }
            ?: root.walkObjects().firstOrNull { parseTrack(it) != null }
            ?: throw ProviderException("JioSaavn did not return this recording.", ProviderErrorKind.UNAVAILABLE)
        val info = song.obj("more_info") ?: JsonObject(emptyMap())
        val direct = info.string("media_url", "mediaUrl") ?: song.string("media_url", "mediaUrl")
        if (direct == null) {
            val reason = if (song.string("encrypted_media_url") != null || info.string("encrypted_media_url") != null) {
                "JioSaavn returned an encrypted media reference; AURA does not decrypt or bypass it."
            } else {
                "JioSaavn did not provide a playable media URL for this recording."
            }
            throw ProviderException(reason, ProviderErrorKind.UNSUPPORTED)
        }
        val url = direct.toHttpUrlOrNull()?.takeIf { it.scheme == "https" }?.toString()
            ?: throw ProviderException("JioSaavn returned an unsafe or invalid media URL.", ProviderErrorKind.INVALID_RESPONSE)
        val extension = url.substringBefore('?').substringAfterLast('.', "").lowercase()
        val mime = when (extension) {
            "mp3" -> "audio/mpeg"
            "aac" -> "audio/aac"
            "m4a", "mp4" -> "audio/mp4"
            else -> null
        }
        val bitrate = info.string("bitrate", "bitrate_kbps")?.toIntOrNull()
            ?: song.string("bitrate", "bitrate_kbps")?.toIntOrNull()
        val expires = info.long("expiry", "expires_at") ?: song.long("expiry", "expires_at")
        return ResolvedStream(
            track = parseTrack(song) ?: track,
            url = url,
            mimeType = mime,
            bitrateKbps = bitrate,
            headers = headers,
            expiresAtMs = expires?.let { if (it < 10_000_000_000L) it * 1000 else it },
        )
    }

    private suspend fun search(query: String, type: MediaType): List<JsonObject> {
        if (query.isBlank()) return emptyList()
        val root = call("search.getResults", mapOf(
            "q" to query,
            "p" to "1",
            "n" to "20",
            "type" to type.name.lowercase(),
        ))
        val container = (root as? JsonObject)?.obj("results") ?: root
        return when (container) {
            is JsonObject -> container.array("results").mapNotNull { it as? JsonObject }
                .ifEmpty { container.array("songs").mapNotNull { it as? JsonObject } }
            else -> container.objects()
        }
    }

    private suspend fun call(method: String, parameters: Map<String, String>): JsonElement {
        val url = "https://www.jiosaavn.com/api.php".toHttpUrl().newBuilder()
            .addQueryParameter("__call", method)
            .addQueryParameter("_format", "json")
            .addQueryParameter("_marker", "0")
            .addQueryParameter("api_version", "4")
            .addQueryParameter("ctx", "android")
            .apply { parameters.forEach { (key, value) -> addQueryParameter(key, value) } }
            .build()
        return http.getJson(url.toString(), headers, cacheMinutes = if (method == "song.getDetails") 1 else 10)
    }

    internal fun parseTrack(value: JsonObject): Track? {
        val id = value.string("id", "song_id", "pids") ?: return null
        val title = value.string("song", "title", "name") ?: return null
        val info = value.obj("more_info")
        val artist = artistName(value, info) ?: return null
        return Track(
            provider = idProvider,
            providerId = id,
            title = title,
            artist = artist,
            album = value.string("album", "album_name") ?: info?.string("album"),
            artworkUrl = artworkFrom(value.get("image") ?: value.get("artwork")),
            durationMs = (value.long("duration") ?: info?.long("duration"))?.times(1000),
            language = value.string("language", "lang") ?: info?.string("language"),
            recordingVersion = value.string("version", "recording_version"),
        )
    }

    private fun parseAlbum(value: JsonObject): Album? {
        val id = value.string("id", "albid", "album_id") ?: return null
        val title = value.string("album", "title", "name") ?: return null
        val artist = artistName(value, value.obj("more_info")).orEmpty()
        val tracks = value.array("songs").plus(value.array("list")).mapNotNull { (it as? JsonObject)?.let(::parseTrack) }
        return Album(
            provider = idProvider,
            id = id,
            title = title,
            artist = artist,
            artworkUrl = artworkFrom(value.get("image") ?: value.get("artwork")),
            year = value.string("year", "release_date")?.take(4)?.toIntOrNull(),
            tracks = tracks,
        )
    }

    private fun parseArtist(value: JsonObject): Artist? {
        val id = value.string("id", "artist_id", "primary_artists_id") ?: return null
        val name = value.string("name", "artist", "primary_artists", "title") ?: return null
        val tracks = value.array("toptracks").plus(value.array("songs")).mapNotNull { (it as? JsonObject)?.let(::parseTrack) }
        val albums = value.array("albums").mapNotNull { (it as? JsonObject)?.let(::parseAlbum) }
        return Artist(
            provider = idProvider,
            id = id,
            name = name,
            artworkUrl = artworkFrom(value.get("image") ?: value.get("artwork")),
            description = value.string("description", "bio"),
            popularTracks = tracks,
            albums = albums,
        )
    }

    private fun artistName(value: JsonObject, info: JsonObject?): String? {
        value.string("primary_artists", "artist", "singers", "artist_name")?.let { return it }
        info?.string("music", "artist")?.let { return it }
        val names = info?.obj("artistMap")?.array("primary_artists")
            .orEmpty().mapNotNull { (it as? JsonObject)?.string("name") }
        return names.joinToString(", ").ifBlank { value.string("subtitle") }
    }

    private fun parsePlaylist(value: JsonObject): Playlist? {
        val id = value.string("id", "playlist_id") ?: return null
        val title = value.string("playlist", "title", "name") ?: return null
        val tracks = value.array("songs").plus(value.array("list")).mapNotNull { (it as? JsonObject)?.let(::parseTrack) }
        return Playlist(
            provider = idProvider,
            id = id,
            title = title,
            owner = value.string("owner", "author", "creator"),
            artworkUrl = artworkFrom(value.get("image") ?: value.get("artwork")),
            description = value.string("description"),
            tracks = tracks,
        )
    }

    private val idProvider = ProviderId.JIOSAAVN
}

private fun String.toHttpUrlOrNull() = runCatching { toHttpUrl() }.getOrNull()
