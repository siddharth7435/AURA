package com.aura.music.data

import com.aura.music.domain.Lyrics
import com.aura.music.domain.LyricsLine
import com.aura.music.domain.LyricsLoadResult
import com.aura.music.domain.LyricsProviderId
import com.aura.music.domain.Track
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl

class LyricsRepository(private val http: AuraHttpClient, private val library: LibraryRepository) {
    private val timestamp = Regex("\\[(\\d+):(\\d+(?:\\.\\d+)?)\\]")

    /** Real-only legacy lookup; callers that want a fallback should use [lyricsWithFallback]. */
    suspend fun lyrics(track: Track): Lyrics? {
        val cached = library.cachedLyrics(track.key)
        if (cached != null && isFresh(cached)) return cached.toDomain(track.key)
        return try {
            fetchReal(track)
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            // A cached lyric remains useful offline; otherwise availability is honestly reported.
            cached?.toDomain(track.key)
        }
    }

    /**
     * Returns a real/cached lyric when possible and an explicitly labeled original fallback otherwise.
     * Provider failures are returned to the UI instead of being hidden by the fallback.
     */
    suspend fun lyricsWithFallback(
        track: Track,
        provider: LyricsProviderId = LyricsProviderId.AUTO,
    ): LyricsLoadResult {
        if (provider != LyricsProviderId.AUTO && provider != LyricsProviderId.LRCLIB) {
            val fallback = library.cachedLyrics(track.key)?.toDomain(track.key)
                ?: GeneratedLyrics.generate(track)
            return LyricsLoadResult(
                lyrics = fallback,
                errors = listOf(
                    "${provider.label} has no verified public integration in this build. " +
                        "Showing ${if (fallback.isGenerated) "AI-generated original lyrics" else "cached lyrics"}.",
                ),
            )
        }

        val cached = library.cachedLyrics(track.key)
        if (cached != null && isFresh(cached)) {
            return LyricsLoadResult(cached.toDomain(track.key))
        }
        return try {
            val real = fetchReal(track)
            if (real != null) {
                LyricsLoadResult(real)
            } else {
                val fallback = cached?.toDomain(track.key) ?: GeneratedLyrics.generate(track)
                LyricsLoadResult(
                    lyrics = fallback,
                    errors = listOf(
                        "LRCLIB returned no lyrics for this recording. Showing " +
                            if (fallback.isGenerated) "AI-generated original lyrics." else "cached lyrics.",
                    ),
                )
            }
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            val fallback = cached?.toDomain(track.key) ?: GeneratedLyrics.generate(track)
            val reason = error.message?.take(240) ?: "request failed"
            LyricsLoadResult(
                lyrics = fallback,
                errors = listOf(
                    "LRCLIB unavailable: $reason. Showing " +
                        if (fallback.isGenerated) "AI-generated original lyrics." else "cached lyrics.",
                ),
            )
        }
    }

    private suspend fun fetchReal(track: Track): Lyrics? {
        val url = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
            .addQueryParameter("artist_name", track.artist)
            .addQueryParameter("track_name", track.title)
            .apply { track.album?.let { addQueryParameter("album_name", it) } }
            .apply { track.durationMs?.let { addQueryParameter("duration", (it / 1000).toString()) } }
            .build()
        val root = http.getJson(url.toString(), cacheMinutes = 0) as? JsonObject ?: return null
        val synced = root.string("syncedLyrics")
        val plain = root.string("plainLyrics")
        val lines = synced?.let(::parseSynced).orEmpty()
        if (lines.isEmpty() && plain.isNullOrBlank()) return null
        val entity = LyricsEntity(
            trackKey = track.key,
            syncedLyrics = synced,
            plainText = plain,
            source = "LRCLIB",
            fetchedAt = System.currentTimeMillis(),
        )
        library.cacheLyrics(entity)
        return entity.toDomain(track.key)
    }

    private fun isFresh(entity: LyricsEntity): Boolean =
        System.currentTimeMillis() - entity.fetchedAt < 7 * 24 * 60 * 60 * 1000L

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
