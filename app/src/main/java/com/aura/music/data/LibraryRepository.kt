package com.aura.music.data

import androidx.room.withTransaction
import com.aura.music.domain.Playlist
import com.aura.music.domain.Track
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

data class LocalPlaylist(
    val id: Int,
    val name: String,
    val description: String,
    val updatedAt: Long,
    val tracks: List<Track>,
) {
    fun toDomain(): Playlist = Playlist(
        provider = com.aura.music.domain.ProviderId.LOCAL,
        id = id.toString(),
        title = name,
        description = description,
        tracks = tracks,
    )
}

class LibraryRepository(private val database: AuraDatabase) {
    private val trackDao = database.tracks()
    private val playlistDao = database.playlists()

    val tracks: Flow<List<Track>> = trackDao.all().map { it.map(TrackEntity::toLocalDomain) }
    val favourites: Flow<List<Track>> = trackDao.favourites().map { it.map(TrackEntity::toLocalDomain) }
    val history: Flow<List<Track>> = trackDao.history(100).map { it.map(TrackEntity::toLocalDomain) }
    val searchHistory: Flow<List<String>> = database.searchHistory().recent(12).map { it.map { item -> item.query } }
    val downloads = database.downloads().all()

    val playlists: Flow<List<LocalPlaylist>> = playlistDao.all().flatMapLatest { entities ->
        if (entities.isEmpty()) return@flatMapLatest flowOf(emptyList())
        combine(entities.map { entity ->
            playlistDao.tracks(entity.id).map { tracks ->
                LocalPlaylist(
                    id = entity.id,
                    name = entity.name,
                    description = entity.description,
                    updatedAt = entity.updatedAt,
                    tracks = tracks.map(PlaylistTrackEntity::toDomain),
                )
            }
        }) { it.toList() }
    }

    fun playlist(id: Int): Flow<LocalPlaylist?> = playlistDao.all().flatMapLatest { entities ->
        val entity = entities.firstOrNull { it.id == id }
        if (entity == null) return@flatMapLatest flowOf(null)
        playlistDao.tracks(id).map { tracks ->
            LocalPlaylist(entity.id, entity.name, entity.description, entity.updatedAt, tracks.map(PlaylistTrackEntity::toDomain))
        }
    }

    suspend fun saveTracks(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val existing = trackDao.byKeys(tracks.map { it.key }).associateBy { it.key }
        trackDao.upsertAll(tracks.map { track ->
            val old = existing[track.key]
            track.toEntity(favorite = old?.favorite ?: false).copy(
                lastPlayedAt = old?.lastPlayedAt,
                playCount = old?.playCount ?: 0,
                localUri = old?.localUri ?: if (track.provider == com.aura.music.domain.ProviderId.LOCAL) track.providerId else null,
            )
        })
    }

    suspend fun getTrack(key: String): Track? = trackDao.byKey(key)?.toLocalDomain()

    suspend fun getTracks(keys: Set<String>): List<Track> = trackDao.byKeys(keys.toList()).map(TrackEntity::toLocalDomain)

    suspend fun toggleFavourite(track: Track): Boolean {
        val old = trackDao.byKey(track.key)
        val favourite = !(old?.favorite ?: false)
        if (old == null) trackDao.upsert(track.toEntity(favorite = true))
        else trackDao.setFavourite(track.key, favourite)
        return favourite
    }

    suspend fun recordPlay(track: Track) {
        saveTracks(listOf(track))
        trackDao.recordPlay(track.key, System.currentTimeMillis())
    }

    suspend fun createPlaylist(name: String, description: String = ""): Int {
        require(name.isBlank().not()) { "Playlist name cannot be empty" }
        val now = System.currentTimeMillis()
        return playlistDao.insert(PlaylistEntity(name = name.trim(), description = description.trim(), createdAt = now, updatedAt = now)).toInt()
    }

    suspend fun renamePlaylist(id: Int, name: String) {
        require(name.isBlank().not()) { "Playlist name cannot be empty" }
        playlistDao.byId(id)?.let { playlistDao.update(it.copy(name = name.trim(), updatedAt = System.currentTimeMillis())) }
    }

    suspend fun deletePlaylist(id: Int) = database.withTransaction {
        playlistDao.deleteTracks(id)
        playlistDao.delete(id)
    }

    /** Returns false for a duplicate or missing playlist without leaving orphan rows. */
    suspend fun addToPlaylist(playlistId: Int, track: Track): Boolean = database.withTransaction {
        val playlist = playlistDao.byId(playlistId) ?: return@withTransaction false
        saveTracks(listOf(track))
        val position = playlistDao.nextPosition(playlistId)
        val inserted = playlistDao.addTrack(playlistTrack(track, playlistId, position))
        if (inserted < 0) return@withTransaction false
        playlistDao.update(playlist.copy(updatedAt = System.currentTimeMillis()))
        true
    }

    suspend fun removeFromPlaylist(playlistId: Int, trackKey: String) {
        playlistDao.removeTrack(playlistId, trackKey)
        playlistDao.byId(playlistId)?.let { playlistDao.update(it.copy(updatedAt = System.currentTimeMillis())) }
    }

    suspend fun reorderPlaylist(playlistId: Int, tracks: List<Track>): Boolean = database.withTransaction {
        val playlist = playlistDao.byId(playlistId) ?: return@withTransaction false
        val existingKeys = playlistDao.tracksOnce(playlistId).map { it.trackKey }.toSet()
        val requestedKeys = tracks.map { it.key }
        if (requestedKeys.size != existingKeys.size || requestedKeys.toSet() != existingKeys) {
            return@withTransaction false
        }
        playlistDao.deleteTracks(playlistId)
        tracks.forEachIndexed { index, track ->
            saveTracks(listOf(track))
            playlistDao.addTrack(playlistTrack(track, playlistId, index))
        }
        playlistDao.update(playlist.copy(updatedAt = System.currentTimeMillis()))
        true
    }

    suspend fun addSearch(query: String) {
        if (query.isBlank()) return
        database.searchHistory().add(SearchHistoryEntity(query.trim(), System.currentTimeMillis()))
    }

    suspend fun removeSearch(query: String) = database.searchHistory().remove(query)
    suspend fun clearSearch() = database.searchHistory().clear()

    suspend fun cachedLyrics(trackKey: String): LyricsEntity? = database.lyrics().byKey(trackKey)
    suspend fun cacheLyrics(entity: LyricsEntity) = database.lyrics().upsert(entity)
}
