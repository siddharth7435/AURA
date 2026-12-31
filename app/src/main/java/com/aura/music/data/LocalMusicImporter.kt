package com.aura.music.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.aura.music.domain.ProviderId
import com.aura.music.domain.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Imports user-selected audio with SAF; no broad storage permission or provider data is invented. */
class LocalMusicImporter(private val context: Context) {
    private val appContext = context.applicationContext

    suspend fun import(uri: Uri): Track = withContext(Dispatchers.IO) {
        val resolver = appContext.contentResolver
        val displayName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index) else null
            } else null
        }.orEmpty().ifBlank { "device-audio" }
        val mimeType = resolver.getType(uri)
        val extension = displayName.substringAfterLast('.', "").lowercase()
            .takeIf { it in SUPPORTED_EXTENSIONS }
            ?: when (mimeType) {
                "audio/mpeg" -> "mp3"
                "audio/mp4", "audio/x-m4a" -> "m4a"
                "audio/aac" -> "aac"
                "audio/ogg" -> "ogg"
                "audio/flac" -> "flac"
                "audio/wav", "audio/x-wav" -> "wav"
                else -> "audio"
            }
        val baseName = displayName.substringBeforeLast('.', displayName)
            .replace(Regex("[^A-Za-z0-9._-]+"), "_")
            .trim('_')
            .take(80)
            .ifBlank { "device-audio" }
        val directory = File(appContext.filesDir, "music").apply { mkdirs() }
        val target = File(directory, "$baseName-${System.currentTimeMillis()}.$extension")
        try {
            val input = resolver.openInputStream(uri)
                ?: throw IOException("The selected audio could not be opened.")
            input.use { source ->
                target.outputStream().use { destination -> source.copyTo(destination) }
            }
        } catch (error: Exception) {
            target.delete()
            throw error
        }

        var title: String? = null
        var artist: String? = null
        var album: String? = null
        var durationMs: Long? = null
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(target.absolutePath)
            title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() }
            artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.takeIf { it.isNotBlank() }
            album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                ?.takeIf { it.isNotBlank() }
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        } catch (_: Exception) {
            // Some audio containers do not expose metadata; the copied file remains playable.
        } finally {
            runCatching { retriever.release() }
        }
        return Track(
            provider = ProviderId.LOCAL,
            providerId = Uri.fromFile(target).toString(),
            title = title ?: baseName,
            artist = artist ?: "Unknown artist",
            album = album,
            durationMs = durationMs,
        )
    }

    private companion object {
        val SUPPORTED_EXTENSIONS = setOf("mp3", "m4a", "aac", "ogg", "flac", "wav", "opus")
    }
}
