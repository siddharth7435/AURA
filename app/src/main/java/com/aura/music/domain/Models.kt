package com.aura.music.domain

enum class ProviderId(val label: String) {
    JIOSAAVN("JioSaavn"),
    YOUTUBE_MUSIC("YouTube Music"),
    LOCAL("Device"),
}

enum class MediaType { SONG, ARTIST, ALBUM, PLAYLIST }

enum class ProviderCapability {
    SEARCH,
    PLAYBACK,
    ALBUM_DETAILS,
    ARTIST_DETAILS,
    PLAYLIST_DETAILS,
    ACCOUNT_SYNC,
    PLAYLIST_EDIT,
}

data class Track(
    val provider: ProviderId,
    val providerId: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val artworkUrl: String? = null,
    val durationMs: Long? = null,
    val language: String? = null,
    val recordingVersion: String? = null,
) {
    val key: String get() = "${provider.name}:$providerId"
}

data class Artist(
    val provider: ProviderId,
    val id: String,
    val name: String,
    val artworkUrl: String? = null,
    val description: String? = null,
    val popularTracks: List<Track> = emptyList(),
    val albums: List<Album> = emptyList(),
)

data class Album(
    val provider: ProviderId,
    val id: String,
    val title: String,
    val artist: String,
    val artworkUrl: String? = null,
    val year: Int? = null,
    val tracks: List<Track> = emptyList(),
)

data class Playlist(
    val provider: ProviderId,
    val id: String,
    val title: String,
    val owner: String? = null,
    val artworkUrl: String? = null,
    val description: String? = null,
    val tracks: List<Track> = emptyList(),
)

data class SearchResults(
    val songs: List<Track> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val albums: List<Album> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val errors: List<String> = emptyList(),
)

data class ResolvedStream(
    val track: Track,
    val url: String,
    val mimeType: String? = null,
    val bitrateKbps: Int? = null,
    val sampleRateHz: Int? = null,
    val headers: Map<String, String> = emptyMap(),
    val expiresAtMs: Long? = null,
)

data class LyricsLine(val startMs: Long, val text: String)

/** Requested lyric-source inventory. Only sources with a verified integration are selectable. */
enum class LyricsProviderId(val label: String, val integrated: Boolean = false) {
    AUTO("Auto", integrated = true),
    IRED("Irc.red"),
    APPLE_MUSIC("Apple Music"),
    BETTER_LYRICS("BetterLyrics"),
    QQ_OO_KARAOKE("QQ/OO Karaoke"),
    MEGALOBIZ("Megalobiz"),
    SPOTIFY("Spotify"),
    GENIUS("Genius"),
    YOULY_PLUS("YouLyPlus"),
    NETEASE("NetEase"),
    LRCLIB("LRCLIB", integrated = true),
    LYRICSPLUS("LyricsPlus"),
    UNISON("Unison"),
    YOUTUBE_CAPTIONS("YouTube Captions"),
    YOUTUBE_MUSIC("YouTube Music"),
    KUGOU("Kugou"),
    SYLLABLE_SYNC("Syllable-Sync"),
}

data class LyricsLoadResult(
    val lyrics: Lyrics,
    val errors: List<String> = emptyList(),
)

data class Lyrics(
    val trackKey: String,
    val syncedLines: List<LyricsLine>,
    val plainText: String?,
    val source: String,
    val isGenerated: Boolean = false,
)

data class PlaybackUiState(
    val currentTrack: Track? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = 0,
    val queue: List<Track> = emptyList(),
    val errorMessage: String? = null,
    val connected: Boolean = false,
)

data class AudioAnalysis(
    val available: Boolean = false,
    val low: Float = 0f,
    val mid: Float = 0f,
    val high: Float = 0f,
    val amplitude: Float = 0f,
    val beat: Float = 0f,
    val sampleRateHz: Int = 0,
)
