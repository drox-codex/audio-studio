package com.example.model

import android.net.Uri

enum class LibraryTab {
    SONGS,
    ALBUMS,
    ARTISTS,
    FOLDERS
}

enum class RepeatMode {
    OFF,
    ALL,
    ONE
}

enum class ExportFormat(val extension: String, val mimeType: String, val label: String) {
    M4A("m4a", "audio/mp4", "M4A (AAC 192 kbps)"),
    WAV("wav", "audio/wav", "WAV (Lossless PCM)")
}

data class AudioTrack(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val uri: Uri,
    val folderPath: String,
    val folderName: String,
    val albumArtUri: Uri? = null,
    val sampleRate: Int = 44100,
    val mimeType: String = "audio/*"
)

data class AlbumGroup(
    val albumId: Long,
    val name: String,
    val artist: String,
    val albumArtUri: Uri?,
    val trackCount: Int,
    val tracks: List<AudioTrack>
)

data class ArtistGroup(
    val name: String,
    val trackCount: Int,
    val albumCount: Int,
    val tracks: List<AudioTrack>
)

data class FolderGroup(
    val path: String,
    val name: String,
    val trackCount: Int,
    val tracks: List<AudioTrack>
)

data class EqPreset(
    val name: String,
    val bandsDb: List<Float> // 60Hz, 230Hz, 910Hz, 3.6kHz, 14kHz
) {
    companion object {
        val BAND_LABELS = listOf("60Hz", "230Hz", "910Hz", "3.6k", "14k")
        val PRESETS = listOf(
            EqPreset("Flat", listOf(0f, 0f, 0f, 0f, 0f)),
            EqPreset("Bass Boost", listOf(6.5f, 4.0f, 0.5f, -0.5f, 0f)),
            EqPreset("Vocal", listOf(-2.0f, -0.5f, 4.5f, 3.5f, 1.0f)),
            EqPreset("Treble", listOf(0f, 0f, 1.0f, 4.5f, 6.0f)),
            EqPreset("Electronic", listOf(5.0f, 2.5f, -1.5f, 2.5f, 5.0f)),
            EqPreset("Studio", listOf(2.5f, 1.0f, 0.5f, 2.0f, 3.0f))
        )
    }
}

data class AudioEditorSettings(
    val speed: Float = 1.0f,
    val pitchSemitones: Float = 0.0f,
    val varispeed: Boolean = false,
    val volume: Float = 1.0f,
    val reversed: Boolean = false,
    val abLoopEnabled: Boolean = false,
    val selectionStartMs: Long = 0L,
    val selectionEndMs: Long = 0L,
    val fadeInSec: Float = 0.0f,
    val fadeOutSec: Float = 0.0f,
    val eqBandsDb: List<Float> = listOf(0f, 0f, 0f, 0f, 0f),
    val eqPresetName: String = "Flat"
)

sealed interface ExportState {
    data object Idle : ExportState
    data class Exporting(val progress: Float, val fileName: String) : ExportState
    data class Completed(val uri: Uri, val displayName: String, val format: ExportFormat) : ExportState
    data class Error(val message: String) : ExportState
}
