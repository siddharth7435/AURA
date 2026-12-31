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
import com.aura.music.domain.SearchResults
import com.aura.music.domain.ResolvedStream
import com.aura.music.domain.Track
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * InnerTube is an undocumented, changeable protocol. Configuration and parsing are isolated here;
 * no Google password or browser cookie is collected by AURA.
 */
class YouTubeMusicProvider(
    private val http: AuraHttpClient,
    private val streamResolver: NewPipeStreamResolver,
) : MusicProvider {
    override val id = ProviderId.YOUTUBE_MUSIC
    override val capabilities = setOf(
        ProviderCapability.SEARCH,
        ProviderCapability.PLAYBACK,
        ProviderCapability.ALBUM_DETAILS,
        ProviderCapability.ARTIST_DETAILS,
        ProviderCapability.PLAYLIST_DETAILS,
    )

    private val userAgent = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36"
    @Volatile private var configuration: Pair<String, String>? = null
    @Volatile private var configurationAt = 0L

    override suspend fun searchSongs(query: String): List<Track> =
        searchInternal(query).songs.distinctBy { it.key }

    override suspend fun searchArtists(query: String): List<Artist> =
        searchInternal(query).artists.distinctBy { it.id }

    override suspend fun searchAlbums(query: String): List<Album> =
        searchInternal(query).albums.distinctBy { it.id }

    override suspend fun searchPlaylists(query: String): List<Playlist> =
        searchInternal(query).playlists.distinctBy { it.id }

    override suspend fun search(query: String): SearchResults {
        val parsed = searchInternal(query)
        return SearchResults(
            songs = parsed.songs,
            artists = parsed.artists,
            albums = parsed.albums,
            playlists = parsed.playlists,
        )
    }

    override suspend fun suggestions(query: String): List<String> {
        if (query.isBlank()) return emptyList()
        val root = innerTube("music/get_search_suggestions", buildJsonObject { put("query", query) })
        return root.walkObjects().flatMap { it.array("contents").asSequence() }
            .mapNotNull { it.stringValue() }.filter { it.isNotBlank() }.distinct().take(8).toList()
    }

    override suspend fun album(id: String): Album? {
        val root = browse(id)
        val tracks = root.walkObjects().mapNotNull(::trackFromRenderer).toList().distinctBy { it.key }
        return Album(
            provider = ProviderId.YOUTUBE_MUSIC,
            id = id,
            title = pageTitle(root) ?: "Album",
            artist = pageSubtitle(root).orEmpty(),
            artworkUrl = pageArtwork(root),
            tracks = tracks,
        )
    }

    override suspend fun artist(id: String): Artist? {
        val root = browse(id)
        val tracks = root.walkObjects().mapNotNull(::trackFromRenderer).toList().distinctBy { it.key }
        val albums = root.walkObjects().mapNotNull(::albumFromRenderer).toList().distinctBy { it.id }
        return Artist(
            provider = ProviderId.YOUTUBE_MUSIC,
            id = id,
            name = pageTitle(root) ?: "Artist",
            artworkUrl = pageArtwork(root),
            description = pageDescription(root),
            popularTracks = tracks,
            albums = albums,
        )
    }

    override suspend fun playlist(id: String): Playlist? {
        val root = browse(id)
        return Playlist(
            provider = ProviderId.YOUTUBE_MUSIC,
            id = id,
            title = pageTitle(root) ?: "Playlist",
            owner = pageSubtitle(root),
            artworkUrl = pageArtwork(root),
            description = pageDescription(root),
            tracks = root.walkObjects().mapNotNull(::trackFromRenderer).toList().distinctBy { it.key },
        )
    }

    override suspend fun resolve(track: Track): ResolvedStream = streamResolver.resolve(track)

    private data class ParsedSearch(
        val songs: List<Track> = emptyList(),
        val artists: List<Artist> = emptyList(),
        val albums: List<Album> = emptyList(),
        val playlists: List<Playlist> = emptyList(),
    )

    private suspend fun searchInternal(query: String): ParsedSearch {
        if (query.isBlank()) return ParsedSearch()
        val root = innerTube("search", buildJsonObject { put("query", query) })
        val objects = root.walkObjects().toList()
        return ParsedSearch(
            songs = objects.mapNotNull(::trackFromRenderer).distinctBy { it.key },
            artists = objects.mapNotNull(::artistFromRenderer).distinctBy { it.id },
            albums = objects.mapNotNull(::albumFromRenderer).distinctBy { it.id },
            playlists = objects.mapNotNull(::playlistFromRenderer).distinctBy { it.id },
        )
    }

    private suspend fun browse(id: String): JsonElement = innerTube("browse", buildJsonObject { put("browseId", id) })

    private suspend fun innerTube(endpoint: String, body: JsonObject): JsonElement {
        val (key, version) = configuration()
        val context = buildJsonObject {
            putJsonObject("client") {
                put("clientName", "WEB_REMIX")
                put("clientVersion", version)
                put("hl", "en")
                put("gl", "IN")
                put("userAgent", userAgent)
            }
        }
        val request = buildJsonObject {
            put("context", context)
            body.forEach { (key, value) -> put(key, value) }
        }
        val url = "https://music.youtube.com/youtubei/v1/$endpoint".toHttpUrl().newBuilder()
            .addQueryParameter("key", key).build()
        return try {
            http.postJson(url.toString(), request, mapOf(
                "User-Agent" to userAgent,
                "Origin" to "https://music.youtube.com",
                "Referer" to "https://music.youtube.com/",
                "Content-Type" to "application/json",
            ))
        } catch (error: ProviderException) {
            throw error
        } catch (error: Exception) {
            throw ProviderException("YouTube Music catalog request failed.", ProviderErrorKind.NETWORK, error)
        }
    }

    private suspend fun configuration(): Pair<String, String> {
        if (configuration != null && System.currentTimeMillis() - configurationAt < 6 * 60 * 60 * 1000L) {
            return configuration!!
        }
        val html = http.getText("https://music.youtube.com/", mapOf("User-Agent" to userAgent))
        val key = Regex("\"INNERTUBE_API_KEY\"\\s*:\\s*\"([^\"]+)\"").find(html)?.groupValues?.get(1)
        val version = Regex("\"INNERTUBE_CLIENT_VERSION\"\\s*:\\s*\"([^\"]+)\"").find(html)?.groupValues?.get(1)
        if (key.isNullOrBlank() || version.isNullOrBlank()) {
            throw ProviderException(
                "YouTube Music client configuration could not be read; catalog access is temporarily unavailable.",
                ProviderErrorKind.UNSUPPORTED,
            )
        }
        return (key to version).also {
            configuration = it
            configurationAt = System.currentTimeMillis()
        }
    }

    private fun trackFromRenderer(value: JsonObject): Track? {
        val renderer = value.obj("musicResponsiveListItemRenderer")
            ?: value.obj("musicTwoRowItemRenderer")
            ?: value.obj("musicResponsiveListItemLockupRenderer")
            ?: return null
        val videoId = renderer.deepString("videoId") ?: return null
        val columns = renderer.array("flexColumns").mapNotNull { (it as? JsonObject)?.obj("musicResponsiveListItemFlexColumnRenderer") }
        val title = text(renderer.get("title")) ?: columns.firstOrNull()?.let { text(it.get("text")) } ?: return null
        val subtitle = text(renderer.get("subtitle")) ?: columns.getOrNull(1)?.let { text(it.get("text")) }.orEmpty()
        val parts = subtitle.split(Regex("\\s+•\\s+"))
        val duration = parts.lastOrNull { parseDurationMs(it) != null }?.let(::parseDurationMs)
        val artist = parts.firstOrNull { parseDurationMs(it) == null && it.isNotBlank() }
            ?: subtitle.substringBefore(" • ").takeIf { it.isNotBlank() }
            ?: return null
        val album = parts.getOrNull(1)?.takeUnless { parseDurationMs(it) != null }
        return Track(
            provider = ProviderId.YOUTUBE_MUSIC,
            providerId = videoId,
            title = title,
            artist = artist,
            album = album,
            artworkUrl = thumbnail(renderer.get("thumbnail")),
            durationMs = duration,
        )
    }

    private fun artistFromRenderer(value: JsonObject): Artist? {
        val renderer = value.obj("musicTwoRowItemRenderer") ?: value.obj("musicResponsiveListItemRenderer") ?: return null
        val browseId = renderer.obj("navigationEndpoint")?.obj("browseEndpoint")?.string("browseId")
            ?: renderer.deepString("browseId") ?: return null
        if (!browseId.startsWith("UC") && !browseId.startsWith("MPAD")) return null
        val name = text(renderer.get("title")) ?: return null
        return Artist(
            provider = ProviderId.YOUTUBE_MUSIC,
            id = browseId,
            name = name,
            artworkUrl = thumbnail(renderer.get("thumbnail")),
        )
    }

    private fun albumFromRenderer(value: JsonObject): Album? {
        val renderer = value.obj("musicTwoRowItemRenderer") ?: return null
        val browseId = renderer.obj("navigationEndpoint")?.obj("browseEndpoint")?.string("browseId")
            ?: renderer.deepString("browseId") ?: return null
        if (!browseId.startsWith("MPRE") && !browseId.startsWith("OLAK")) return null
        return Album(
            provider = ProviderId.YOUTUBE_MUSIC,
            id = browseId,
            title = text(renderer.get("title")) ?: return null,
            artist = text(renderer.get("subtitle")).orEmpty(),
            artworkUrl = thumbnail(renderer.get("thumbnail")),
        )
    }

    private fun playlistFromRenderer(value: JsonObject): Playlist? {
        val renderer = value.obj("musicTwoRowItemRenderer") ?: return null
        val browseId = renderer.obj("navigationEndpoint")?.obj("browseEndpoint")?.string("browseId")
            ?: renderer.deepString("browseId") ?: return null
        if (!browseId.startsWith("VL") && !browseId.startsWith("RD") && !browseId.startsWith("PL")) return null
        return Playlist(
            provider = ProviderId.YOUTUBE_MUSIC,
            id = browseId,
            title = text(renderer.get("title")) ?: return null,
            owner = text(renderer.get("subtitle")),
            artworkUrl = thumbnail(renderer.get("thumbnail")),
        )
    }

    private fun pageTitle(root: JsonElement): String? = root.walkObjects()
        .firstOrNull { it.containsKey("musicDetailHeaderRenderer") || it.containsKey("pageHeaderRenderer") }
        ?.let { renderer ->
            val detail = renderer.obj("musicDetailHeaderRenderer") ?: renderer.obj("pageHeaderRenderer")
            text(detail?.get("title")) ?: text(detail?.get("headline"))
        } ?: root.walkObjects().mapNotNull { text(it.get("title")) }.firstOrNull()

    private fun pageSubtitle(root: JsonElement): String? = root.walkObjects()
        .mapNotNull { text(it.get("subtitle")) }.firstOrNull()

    private fun pageDescription(root: JsonElement): String? = root.walkObjects()
        .mapNotNull { text(it.get("description")) }.firstOrNull()

    private fun pageArtwork(root: JsonElement): String? = root.walkObjects()
        .mapNotNull { thumbnail(it.get("thumbnail")) }.firstOrNull()

    private fun thumbnail(value: JsonElement?): String? {
        val objects = value?.walkObjects()?.toList().orEmpty()
        val urls = objects.mapNotNull { it.array("thumbnails") }
            .flatten().mapNotNull { (it as? JsonObject)?.string("url") }
        return urls.lastOrNull()?.replaceFirst("http://", "https://")
    }

    private fun text(value: JsonElement?): String? = when (value) {
        is JsonPrimitive -> value.stringValue()
        is JsonObject -> value.string("text", "simpleText") ?: value.array("runs")
            .mapNotNull { (it as? JsonObject)?.string("text") }.joinToString("").ifBlank { null }
        is JsonArray -> value.mapNotNull { text(it) }.joinToString("").ifBlank { null }
        else -> null
    }

    private fun JsonObject.deepString(key: String): String? = walkObjects().mapNotNull { it.string(key) }.firstOrNull()

    private fun parseDurationMs(value: String): Long? {
        val parts = value.trim().split(':')
        if (parts.size !in 2..3 || parts.any { it.toLongOrNull() == null }) return null
        val numbers = parts.map { it.toLong() }
        return when (numbers.size) {
            2 -> (numbers[0] * 60 + numbers[1]) * 1000
            else -> (numbers[0] * 3600 + numbers[1] * 60 + numbers[2]) * 1000
        }
    }
}
