package com.aura.music.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.aura.music.domain.ProviderId
import com.aura.music.domain.Track
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "tracks")
data class TrackEntity(
    @PrimaryKey val key: String,
    val provider: String,
    val providerId: String,
    val title: String,
    val artist: String,
    val album: String?,
    val artworkUrl: String?,
    val durationMs: Long?,
    val language: String?,
    val recordingVersion: String?,
    val favorite: Boolean = false,
    val lastPlayedAt: Long? = null,
    val playCount: Int = 0,
    val localUri: String? = null,
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val description: String = "",
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "trackKey"],
)
data class PlaylistTrackEntity(
    val playlistId: Int,
    val trackKey: String,
    val position: Int,
    val provider: String,
    val providerId: String,
    val title: String,
    val artist: String,
    val album: String?,
    val artworkUrl: String?,
    val durationMs: Long?,
    val language: String?,
    val recordingVersion: String?,
    val localUri: String? = null,
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(@PrimaryKey val query: String, val searchedAt: Long)

@Entity(tableName = "lyrics")
data class LyricsEntity(
    @PrimaryKey val trackKey: String,
    val syncedLyrics: String?,
    val plainText: String?,
    val source: String,
    val fetchedAt: Long,
)

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val trackKey: String,
    val filePath: String,
    val progress: Float = 0f,
    val state: String = "DOWNLOADING",
    val error: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
)

fun Track.toEntity(favorite: Boolean = false): TrackEntity = TrackEntity(
    key = key,
    provider = provider.name,
    providerId = providerId,
    title = title,
    artist = artist,
    album = album,
    artworkUrl = artworkUrl,
    durationMs = durationMs,
    language = language,
    recordingVersion = recordingVersion,
    favorite = favorite,
    localUri = if (provider == ProviderId.LOCAL) providerId else null,
)

fun TrackEntity.toDomain(): Track = Track(
    provider = runCatching { ProviderId.valueOf(provider) }.getOrDefault(ProviderId.LOCAL),
    providerId = providerId,
    title = title,
    artist = artist,
    album = album,
    artworkUrl = artworkUrl,
    durationMs = durationMs,
    language = language,
    recordingVersion = recordingVersion,
)

fun TrackEntity.toLocalDomain(): Track = toDomain().let {
    if (localUri == null) it else it.copy(provider = ProviderId.LOCAL, providerId = localUri)
}

fun PlaylistTrackEntity.toDomain(): Track = Track(
    provider = runCatching { ProviderId.valueOf(provider) }.getOrDefault(ProviderId.LOCAL),
    providerId = providerId,
    title = title,
    artist = artist,
    album = album,
    artworkUrl = artworkUrl,
    durationMs = durationMs,
    language = language,
    recordingVersion = recordingVersion,
).let { if (localUri == null) it else it.copy(provider = ProviderId.LOCAL, providerId = localUri) }

// Room does not generate companion factories for entities; this top-level factory keeps call sites clear.
fun playlistTrack(track: Track, playlistId: Int, position: Int): PlaylistTrackEntity = PlaylistTrackEntity(
    playlistId = playlistId,
    trackKey = track.key,
    position = position,
    provider = track.provider.name,
    providerId = track.providerId,
    title = track.title,
    artist = track.artist,
    album = track.album,
    artworkUrl = track.artworkUrl,
    durationMs = track.durationMs,
    language = track.language,
    recordingVersion = track.recordingVersion,
    localUri = if (track.provider == ProviderId.LOCAL) track.providerId else null,
)

@Dao
interface TrackDao {
    @Query("SELECT * FROM tracks ORDER BY title COLLATE NOCASE")
    fun all(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE favorite = 1 ORDER BY title COLLATE NOCASE")
    fun favourites(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE lastPlayedAt IS NOT NULL ORDER BY lastPlayedAt DESC LIMIT :limit")
    fun history(limit: Int): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE key = :key")
    suspend fun byKey(key: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE key IN (:keys)")
    suspend fun byKeys(keys: List<String>): List<TrackEntity>

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun upsert(track: TrackEntity)

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun upsertAll(tracks: List<TrackEntity>)

    @Query("UPDATE tracks SET favorite = :favorite WHERE key = :key")
    suspend fun setFavourite(key: String, favorite: Boolean)

    @Query("UPDATE tracks SET lastPlayedAt = :at, playCount = playCount + 1 WHERE key = :key")
    suspend fun recordPlay(key: String, at: Long)

    @Query("DELETE FROM tracks WHERE key = :key")
    suspend fun delete(key: String)
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY updatedAt DESC")
    fun all(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists WHERE id = :id")
    suspend fun byId(id: Int): PlaylistEntity?

    @Insert
    suspend fun insert(playlist: PlaylistEntity): Long

    @Update
    suspend fun update(playlist: PlaylistEntity)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun delete(id: Int)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :id")
    suspend fun deleteTracks(id: Int)

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :id ORDER BY position")
    fun tracks(id: Int): Flow<List<PlaylistTrackEntity>>

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :id ORDER BY position")
    suspend fun tracksOnce(id: Int): List<PlaylistTrackEntity>

    @Insert(onConflict = androidx.room.OnConflictStrategy.IGNORE)
    suspend fun addTrack(track: PlaylistTrackEntity): Long

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackKey = :trackKey")
    suspend fun removeTrack(playlistId: Int, trackKey: String)

    @Query("UPDATE playlist_tracks SET position = :position WHERE playlistId = :playlistId AND trackKey = :trackKey")
    suspend fun setPosition(playlistId: Int, trackKey: String, position: Int)

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun nextPosition(playlistId: Int): Int
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY searchedAt DESC LIMIT :limit")
    fun recent(limit: Int): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun add(item: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE query = :query")
    suspend fun remove(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clear()
}

@Dao
interface LyricsDao {
    @Query("SELECT * FROM lyrics WHERE trackKey = :trackKey")
    suspend fun byKey(trackKey: String): LyricsEntity?

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun upsert(item: LyricsEntity)
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY updatedAt DESC")
    fun all(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE trackKey = :trackKey")
    suspend fun byKey(trackKey: String): DownloadEntity?

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun upsert(item: DownloadEntity)

    @Query("DELETE FROM downloads WHERE trackKey = :trackKey")
    suspend fun delete(trackKey: String)
}

private fun SupportSQLiteDatabase.ensureColumn(table: String, column: String, definition: String) {
    val cursor = query("PRAGMA table_info($table)")
    val exists = try {
        val nameIndex = cursor.getColumnIndexOrThrow("name")
        var found = false
        while (cursor.moveToNext()) {
            if (cursor.getString(nameIndex) == column) {
                found = true
                break
            }
        }
        found
    } finally {
        cursor.close()
    }
    if (!exists) execSQL("ALTER TABLE $table ADD COLUMN $column $definition")
}

private fun SupportSQLiteDatabase.createAuraTables() {
    execSQL(
        """CREATE TABLE IF NOT EXISTS tracks (
            key TEXT NOT NULL PRIMARY KEY, provider TEXT NOT NULL, providerId TEXT NOT NULL,
            title TEXT NOT NULL, artist TEXT NOT NULL, album TEXT, artworkUrl TEXT,
            durationMs INTEGER, language TEXT, recordingVersion TEXT, favorite INTEGER NOT NULL,
            lastPlayedAt INTEGER, playCount INTEGER NOT NULL, localUri TEXT
        )""",
    )
    execSQL(
        """CREATE TABLE IF NOT EXISTS playlists (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL,
            description TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL
        )""",
    )
    execSQL(
        """CREATE TABLE IF NOT EXISTS playlist_tracks (
            playlistId INTEGER NOT NULL, trackKey TEXT NOT NULL, position INTEGER NOT NULL,
            provider TEXT NOT NULL, providerId TEXT NOT NULL, title TEXT NOT NULL, artist TEXT NOT NULL,
            album TEXT, artworkUrl TEXT, durationMs INTEGER, language TEXT, recordingVersion TEXT, localUri TEXT,
            PRIMARY KEY(playlistId, trackKey)
        )""",
    )
    execSQL(
        """CREATE TABLE IF NOT EXISTS search_history (
            query TEXT NOT NULL PRIMARY KEY, searchedAt INTEGER NOT NULL
        )""",
    )
    execSQL(
        """CREATE TABLE IF NOT EXISTS lyrics (
            trackKey TEXT NOT NULL PRIMARY KEY, syncedLyrics TEXT, plainText TEXT,
            source TEXT NOT NULL, fetchedAt INTEGER NOT NULL
        )""",
    )
    execSQL(
        """CREATE TABLE IF NOT EXISTS downloads (
            trackKey TEXT NOT NULL PRIMARY KEY, filePath TEXT NOT NULL, progress REAL NOT NULL,
            state TEXT NOT NULL, error TEXT, updatedAt INTEGER NOT NULL
        )""",
    )
}

private fun SupportSQLiteDatabase.ensureAuraColumns() {
    ensureColumn("tracks", "recordingVersion", "TEXT")
    ensureColumn("tracks", "favorite", "INTEGER NOT NULL DEFAULT 0")
    ensureColumn("tracks", "lastPlayedAt", "INTEGER")
    ensureColumn("tracks", "playCount", "INTEGER NOT NULL DEFAULT 0")
    ensureColumn("tracks", "localUri", "TEXT")
    ensureColumn("playlist_tracks", "recordingVersion", "TEXT")
    ensureColumn("playlist_tracks", "localUri", "TEXT")
}

@Database(
    entities = [TrackEntity::class, PlaylistEntity::class, PlaylistTrackEntity::class,
        SearchHistoryEntity::class, LyricsEntity::class, DownloadEntity::class],
    version = 2,
    exportSchema = true,
)
abstract class AuraDatabase : RoomDatabase() {
    abstract fun tracks(): TrackDao
    abstract fun playlists(): PlaylistDao
    abstract fun searchHistory(): SearchHistoryDao
    abstract fun lyrics(): LyricsDao
    abstract fun downloads(): DownloadDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.createAuraTables()
                database.ensureAuraColumns()
            }
        }

        fun build(context: Context): AuraDatabase = Room.databaseBuilder(
            context.applicationContext,
            AuraDatabase::class.java,
            "aura-music.db",
        ).addMigrations(MIGRATION_1_2).build()
    }
}

