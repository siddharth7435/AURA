package com.aura.music.domain

import java.time.LocalDate

/** Deterministic local affinity recommendations; no remote or AI service is involved. */
class RecommendationEngine {
    fun recommend(
        history: List<Track>,
        favourites: List<Track>,
        candidates: List<Track>,
        limit: Int = 10,
        day: LocalDate = LocalDate.now(),
    ): List<Track> {
        if (candidates.isEmpty()) return emptyList()
        val historyKeys = history.map { it.key }.toSet()
        val favouriteKeys = favourites.map { it.key }.toSet()
        val artistWeights = (history + favourites).groupingBy { it.artist }.eachCount()
        val albumWeights = (history + favourites).mapNotNull { it.album }.groupingBy { it }.eachCount()
        val plays = history.groupingBy { it.key }.eachCount()
        val seed = day.toEpochDay()
        return candidates.filter { it.key !in historyKeys }
            .map { candidate ->
                val affinity = artistWeights[candidate.artist] ?: 0
                val albumAffinity = candidate.album?.let { albumWeights[it] ?: 0 } ?: 0
                val score = affinity * 8 + albumAffinity * 4 + (plays[candidate.key] ?: 0) * 3 +
                    if (candidate.key in favouriteKeys) 5 else 0
                Triple(candidate, score, ((candidate.key.hashCode().toLong() + seed) and 0xffff))
            }
            .filter { it.second > 0 }
            .sortedWith(compareByDescending<Triple<Track, Int, Long>> { it.second }.thenBy { it.third })
            .take(limit.coerceAtLeast(0)).map { it.first }
    }
}
