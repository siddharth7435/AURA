package com.aura.music.data

import com.aura.music.domain.Lyrics
import com.aura.music.domain.LyricsLine
import com.aura.music.domain.Track

/**
 * A small, deterministic original-lyrics fallback for offline use.
 * It is explicitly marked as generated and is never cached as sourced lyrics.
 */
object GeneratedLyrics {
    fun generate(track: Track): Lyrics {
        val title = track.title.ifBlank { "this song" }
        val artist = track.artist.ifBlank { "the artist" }
        val motifs = listOf("midnight", "ocean", "neon", "starlight")
        val motif = motifs[(track.key.hashCode() and Int.MAX_VALUE) % motifs.size]
        val lines = listOf(
            "Under the $motif light,",
            "I hear $artist in the sound,",
            "Every note of $title pulls me home,",
            "Through the noise, I find my way,",
            "Let the rhythm carry me,",
            "Till the morning breaks.",
        )
        val plain = lines.joinToString("\n")
        return Lyrics(
            trackKey = track.key,
            syncedLines = lines.mapIndexed { index, text -> LyricsLine(startMs = index * 4_000L, text = text) },
            plainText = plain,
            source = "AURA Original · AI-generated",
            isGenerated = true,
        )
    }
}
