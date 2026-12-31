package com.aura.music.domain

import java.text.Normalizer
import java.util.Locale

/** Conservative recording identity matching; a title-only match is never sufficient. */
object RecordingMatcher {
    private val versionTerms = listOf(
        "live", "remix", "cover", "karaoke", "instrumental", "slowed", "reverb",
        "nightcore", "acoustic", "remastered", "radio edit", "extended", "mashup",
    )

    fun normalise(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFKD)
        .replace(Regex("[\\u0300-\\u036f]"), "")
        .lowercase(Locale.ROOT)
        .replace("&", " and ")
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()
        .replace(Regex("\\s+"), " ")

    private fun core(value: String): String = normalise(
        value.replace(Regex("\\([^)]*\\)|\\[[^]]*]"), " ")
            .substringBefore(" - ")
            .replace(Regex("\\s(?:feat|ft)\\.?\\s.*$", RegexOption.IGNORE_CASE), ""),
    )

    private fun versions(value: String): Set<String> {
        val text = normalise(value)
        return versionTerms.filter { term ->
            Regex("(?:^|\\s)${Regex.escape(normalise(term))}(?:\\s|$)").containsMatchIn(text)
        }.toSet()
    }

    private fun words(value: String): Set<String> = normalise(value).split(' ').filter { it.length > 1 }.toSet()

    /**
     * Returns a score when the recording identity is compatible, or null when it is not.
     * Duration differences over 15 seconds and conflicting version markers reject a candidate.
     */
    fun score(wanted: Track, candidate: Track): Int? {
        if (wanted.title.isBlank() || wanted.artist.isBlank() || candidate.title.isBlank() || candidate.artist.isBlank()) {
            return null
        }
        val wantedTitle = core(wanted.title)
        val candidateTitle = core(candidate.title)
        if (wantedTitle.isBlank() || candidateTitle.isBlank()) return null
        if (wantedTitle != candidateTitle && normalise(wanted.title) != normalise(candidate.title)) return null

        val wantedVersions = versions("${wanted.title} ${wanted.album.orEmpty()}")
        val candidateVersions = versions("${candidate.title} ${candidate.album.orEmpty()}")
        if (wantedVersions != candidateVersions) return null

        val wantedArtists = words(wanted.artist)
        val candidateArtists = words(candidate.artist)
        if (wantedArtists.isEmpty() || candidateArtists.isEmpty()) return null
        val artistOverlap = wantedArtists.intersect(candidateArtists).size
        val artistCoverage = artistOverlap.toFloat() / wantedArtists.size.coerceAtLeast(1)
        if (artistCoverage < 0.5f) return null

        val wantedDuration = wanted.durationMs?.let { it / 1000 }
        val candidateDuration = candidate.durationMs?.let { it / 1000 }
        if (wantedDuration != null && candidateDuration != null && wantedDuration > 0 && candidateDuration > 0) {
            val delta = kotlin.math.abs(wantedDuration - candidateDuration)
            if (delta > 15) return null
        }

        var score = 45 + artistOverlap * 12 + (artistCoverage * 20).toInt()
        if (normalise(wanted.title) == normalise(candidate.title)) score += 20
        if (!wanted.album.isNullOrBlank() && !candidate.album.isNullOrBlank()) {
            val expected = words(wanted.album)
            val actual = words(candidate.album)
            when {
                normalise(wanted.album) == normalise(candidate.album) -> score += 15
                expected.intersect(actual).size >= 2 -> score += 7
                expected.isNotEmpty() && actual.isNotEmpty() && expected.intersect(actual).isEmpty() -> score -= 12
            }
        }
        if (wantedDuration != null && candidateDuration != null) {
            val delta = kotlin.math.abs(wantedDuration - candidateDuration)
            score += when {
                delta <= 5 -> 10
                delta <= 12 -> 4
                else -> -5
            }
        }
        if (wanted.language != null && candidate.language != null &&
            normalise(wanted.language) != normalise(candidate.language)
        ) return null
        return score.coerceAtLeast(0)
    }

    fun bestMatch(wanted: Track, candidates: List<Track>): Track? = candidates
        .mapNotNull { candidate -> score(wanted, candidate)?.let { candidate to it } }
        .maxByOrNull { it.second }
        ?.first
        ?.takeIf { score(wanted, it) != null && score(wanted, it)!! >= 65 }

    fun deduplicate(tracks: List<Track>): List<Track> {
        val result = mutableListOf<Track>()
        val seen = mutableSetOf<String>()
        tracks.sortedByDescending { track ->
            track.durationMs ?: Long.MAX_VALUE
        }.forEach { track ->
            val identity = listOf(
                normalise(core(track.title)),
                normalise(track.artist),
                versions("${track.title} ${track.album.orEmpty()}").sorted().joinToString(","),
                ((track.durationMs ?: 0L) / 15_000L).toString(),
            ).joinToString("|")
            if (seen.add(identity)) result += track
        }
        return result
    }
}
