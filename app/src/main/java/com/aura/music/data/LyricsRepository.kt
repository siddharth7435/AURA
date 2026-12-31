package com.aura.music.data

import com.aura.music.domain.Lyrics
import com.aura.music.domain.LyricsLine
import com.aura.music.domain.Track
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl

class LyricsRepository(private val http: AuraHttpClient, private val library: LibraryRepository) {
    private val timestamp = Regex("\\[(\\d+):(\\d+(?:\\.\\d+)?)\\]")

    suspend fun lyrics(track: Track): Lyrics? {
        val cached = library.cachedLyrics(track.key)
        if (cached != null && System.currentTimeMillis() - cached.fetchedAt < 7 * 24 * 60 * 60 * 1000L) {
            return cached.toDomain(track.key)
        }
        return try {
            val url = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
                .addQueryParameter("artist_name", track.artist)
                .addQueryParameter("track_name", track.title)
                .apply { track.album?.let { addQueryParameter("album_name", it) } }
                .apply { track.durationMs?.let { addQueryParameter("duration", (it / 1000).toString()) } }
                .build()
            val root = http.getJson(url.toString(), cacheMinutes = 0) as? JsonObject
                ?: return cached?.toDomain(track.key)
            val synced = root.string("syncedLyrics")
            val plain = root.string("plainLyrics")
            val lines = synced?.let(::parseSynced).orEmpty()
            if (lines.isEmpty() && plain.isNullOrBlank()) return cached?.toDomain(track.key)
            val entity = LyricsEntity(
                trackKey = track.key,
                syncedLyrics = synced,
                plainText = plain,
                source = "LRCLIB",
                fetchedAt = System.currentTimeMillis(),
            )
            library.cacheLyrics(entity)
            entity.toDomain(track.key)
        } catch (_: Exception) {
            // A cached lyric remains useful offline; otherwise availability is honestly reported.
            cached?.toDomain(track.key)
        }
    }

    /** Uses a real cached or network lyric when available, otherwise an explicitly labeled original fallback. */
    suspend fun lyricsWithFallback(track: Track): Lyrics = lyrics(track) ?: GeneratedLyrics.generate(track)

    fun parseSynced(raw: String): List<LyricsLine> = raw.lineSequence().flatMap { line ->
        val matches = timestamp.findAll(line).toList()
        val text = line.replace(timestamp, "").trim()
        if (text.isEmpty()) emptySequence()
        else matches.asSequence().map { match ->
            val minutes = match.groupValues[1].toLong()
            val seconds = match.groupValues[2].toDouble()
            LyricsLine(startMs = ((minutes * 60 + seconds) * 1000).toLong(), text = text)
        }
    }.sortedBy { it.startMs }.toList()

    private fun LyricsEntity.toDomain(trackKey: String): Lyrics = Lyrics(
        trackKey = trackKey,
        syncedLines = syncedLyrics?.let(::parseSynced).orEmpty(),
        plainText = plainText,
        source = source,
    )
}
