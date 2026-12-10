package com.example.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.audio.MediaCodecAudioDecoder
import com.example.model.AlbumGroup
import com.example.model.ArtistGroup
import com.example.model.AudioTrack
import com.example.model.FolderGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class AudioLibraryRepository(
    private val context: Context,
    private val decoder: MediaCodecAudioDecoder
) {

    suspend fun loadDeviceAudioTracks(): List<AudioTrack> = withContext(Dispatchers.IO) {
        val tracks = mutableListOf<AudioTrack>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.MIME_TYPE)
            add(MediaStore.Audio.Media.DATA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        val selection = "${MediaStore.Audio.Media.DURATION} > ?"
        val selectionArgs = arrayOf("500")
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        try {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else -1

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() } ?: "Untitled Track"
                    val rawArtist = cursor.getString(artistCol)
                    val artist = if (rawArtist.isNullOrBlank() || rawArtist == "<unknown>") {
                        "Unknown Artist"
                    } else rawArtist
                    val rawAlbum = cursor.getString(albumCol)
                    val album = if (rawAlbum.isNullOrBlank() || rawAlbum == "<unknown>") {
                        "Unknown Album"
                    } else rawAlbum
                    val albumId = cursor.getLong(albumIdCol)
                    val durationMs = cursor.getLong(durationCol).coerceAtLeast(0L)
                    val mime = cursor.getString(mimeCol) ?: "audio/*"

                    val dataPath = if (dataCol >= 0) cursor.getString(dataCol) else null
                    val relPath = if (relPathCol >= 0) cursor.getString(relPathCol) else null

                    val folderPath = when {
                        !dataPath.isNullOrBlank() -> File(dataPath).parent ?: "/Music"
                        !relPath.isNullOrBlank() -> relPath.trimEnd('/')
                        else -> "Device Music"
                    }
                    val folderName = folderPath.substringAfterLast('/').ifBlank { "Internal Storage" }

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id
                    )
                    val albumArtUri = if (albumId > 0L) {
                        ContentUris.withAppendedId(
                            Uri.parse("content://media/external/audio/albumart"),
                            albumId
                        )
                    } else null

                    tracks += AudioTrack(
                        id = id,
                        title = title,
                        artist = artist,
                        album = album,
                        albumId = albumId,
                        durationMs = durationMs,
                        uri = contentUri,
                        folderPath = folderPath,
                        folderName = folderName,
                        albumArtUri = albumArtUri,
                        mimeType = mime
                    )
                }
            }
        } catch (_: SecurityException) {
            return@withContext emptyList()
        }

        tracks
    }

    suspend fun buildTrackFromSafUri(uri: Uri): AudioTrack = withContext(Dispatchers.IO) {
        val meta = decoder.readAudioMetadata(uri)
        var displayName: String? = null
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) displayName = c.getString(idx)
                }
            }

        val fallbackTitle = displayName?.substringBeforeLast('.')?.ifBlank { "Imported Audio" } ?: "Imported Audio"
        val title = meta["title"]?.takeIf { it.isNotBlank() } ?: fallbackTitle
        val artist = meta["artist"]?.takeIf { it.isNotBlank() } ?: "Unknown Artist"
        val album = meta["album"]?.takeIf { it.isNotBlank() } ?: "Imported Files"
        val durationMs = meta["duration"]?.toLongOrNull() ?: 0L
        val sampleRate = meta["sampleRate"]?.toIntOrNull() ?: 44100
        val mime = meta["mimeType"] ?: context.contentResolver.getType(uri) ?: "audio/*"

        AudioTrack(
            id = uri.toString().hashCode().toLong(),
            title = title,
            artist = artist,
            album = album,
            albumId = -1L,
            durationMs = durationMs,
            uri = uri,
            folderPath = "Imported",
            folderName = "Imported",
            albumArtUri = null,
            sampleRate = sampleRate,
            mimeType = mime
        )
    }

    companion object {
        fun groupByAlbums(tracks: List<AudioTrack>): List<AlbumGroup> =
            tracks.groupBy { it.album to it.albumId }
                .map { (key, list) ->
                    AlbumGroup(
                        albumId = key.second,
                        name = key.first,
                        artist = list.firstOrNull()?.artist ?: "Unknown Artist",
                        albumArtUri = list.firstNotNullOfOrNull { it.albumArtUri },
                        trackCount = list.size,
                        tracks = list
                    )
                }
                .sortedBy { it.name.lowercase() }

        fun groupByArtists(tracks: List<AudioTrack>): List<ArtistGroup> =
            tracks.groupBy { it.artist }
                .map { (artist, list) ->
                    ArtistGroup(
                        name = artist,
                        trackCount = list.size,
                        albumCount = list.map { it.album }.distinct().size,
                        tracks = list
                    )
                }
                .sortedBy { it.name.lowercase() }

        fun groupByFolders(tracks: List<AudioTrack>): List<FolderGroup> =
            tracks.groupBy { it.folderPath }
                .map { (path, list) ->
                    FolderGroup(
                        path = path,
                        name = list.firstOrNull()?.folderName ?: path.substringAfterLast('/'),
                        trackCount = list.size,
                        tracks = list
                    )
                }
                .sortedBy { it.name.lowercase() }
    }
}
