package com.example.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioEnginePort
import com.example.audio.AudioExporter
import com.example.audio.AudioPlaybackService
import com.example.audio.MediaCodecAudioDecoder
import com.example.audio.NativeAudioEngine
import com.example.data.AudioLibraryRepository
import com.example.model.AlbumGroup
import com.example.model.ArtistGroup
import com.example.model.AudioEditorSettings
import com.example.model.AudioTrack
import com.example.model.EqPreset
import com.example.model.ExportFormat
import com.example.model.ExportState
import com.example.model.FolderGroup
import com.example.model.LibraryTab
import com.example.model.RepeatMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.ln
import kotlin.math.roundToLong

data class AudioStudioUiState(
    val hasAudioPermission: Boolean = false,
    val isScanningLibrary: Boolean = false,
    val allTracks: List<AudioTrack> = emptyList(),
    val importedTracks: List<AudioTrack> = emptyList(),
    val albums: List<AlbumGroup> = emptyList(),
    val artists: List<ArtistGroup> = emptyList(),
    val folders: List<FolderGroup> = emptyList(),
    val selectedTab: LibraryTab = LibraryTab.SONGS,
    val selectedAlbum: AlbumGroup? = null,
    val selectedArtist: ArtistGroup? = null,
    val selectedFolder: FolderGroup? = null,
    val searchVisible: Boolean = false,
    val searchQuery: String = "",
    val currentTrack: AudioTrack? = null,
    val isLoadingTrack: Boolean = false,
    val isPlaying: Boolean = false,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val waveformPeaks: List<Float> = emptyList(),
    val isEditorExpanded: Boolean = false,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val editorSettings: AudioEditorSettings = AudioEditorSettings(),
    val canUndoEdit: Boolean = false,
    val exportState: ExportState = ExportState.Idle,
    val trackInfoDialog: AudioTrack? = null,
    val snackbarMessage: String? = null
) {
    val combinedTracks: List<AudioTrack>
        get() = (importedTracks + allTracks).distinctBy { it.uri }

    val displayedSongs: List<AudioTrack>
        get() {
            val base = when {
                selectedTab == LibraryTab.ALBUMS && selectedAlbum != null -> selectedAlbum.tracks
                selectedTab == LibraryTab.ARTISTS && selectedArtist != null -> selectedArtist.tracks
                selectedTab == LibraryTab.FOLDERS && selectedFolder != null -> selectedFolder.tracks
                else -> combinedTracks
            }
            val q = searchQuery.trim().lowercase()
            return if (q.isEmpty()) base else {
                base.filter {
                    it.title.lowercase().contains(q) ||
                        it.artist.lowercase().contains(q) ||
                        it.album.lowercase().contains(q)
                }
            }
        }
}

class AudioStudioViewModel(
    private val appContext: Context?,
    private val engine: AudioEnginePort,
    private val decoder: MediaCodecAudioDecoder?,
    private val repository: AudioLibraryRepository?,
    private val exporter: AudioExporter?
) : ViewModel() {

    private val _uiState = MutableStateFlow(AudioStudioUiState())
    val uiState: StateFlow<AudioStudioUiState> = _uiState.asStateFlow()

    private val playNextQueue = ArrayDeque<AudioTrack>()
    private var loadJob: Job? = null
    private var exportJob: Job? = null
    private var tickerJob: Job? = null

    init {
        startPositionTicker()
    }

    fun onPermissionChanged(granted: Boolean) {
        _uiState.update { it.copy(hasAudioPermission = granted) }
        if (granted) {
            refreshLibrary()
        }
    }

    fun refreshLibrary() {
        val repo = repository ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isScanningLibrary = true) }
            val tracks = repo.loadDeviceAudioTracks()
            val combined = (_uiState.value.importedTracks + tracks).distinctBy { it.uri }
            _uiState.update {
                it.copy(
                    isScanningLibrary = false,
                    allTracks = tracks,
                    albums = AudioLibraryRepository.groupByAlbums(combined),
                    artists = AudioLibraryRepository.groupByArtists(combined),
                    folders = AudioLibraryRepository.groupByFolders(combined)
                )
            }
        }
    }

    fun importAudioUri(uri: Uri, openInEditor: Boolean = false) {
        val repo = repository ?: return
        viewModelScope.launch {
            val track = repo.buildTrackFromSafUri(uri)
            _uiState.update { state ->
                val updatedImported = (listOf(track) + state.importedTracks).distinctBy { it.uri }
                val combined = (updatedImported + state.allTracks).distinctBy { it.uri }
                state.copy(
                    importedTracks = updatedImported,
                    albums = AudioLibraryRepository.groupByAlbums(combined),
                    artists = AudioLibraryRepository.groupByArtists(combined),
                    folders = AudioLibraryRepository.groupByFolders(combined)
                )
            }
            selectTrack(track, autoPlay = true, expandEditor = openInEditor)
        }
    }

    fun selectTab(tab: LibraryTab) {
        _uiState.update {
            it.copy(
                selectedTab = tab,
                selectedAlbum = null,
                selectedArtist = null,
                selectedFolder = null
            )
        }
    }

    fun openAlbum(album: AlbumGroup) {
        _uiState.update { it.copy(selectedAlbum = album) }
    }

    fun openArtist(artist: ArtistGroup) {
        _uiState.update { it.copy(selectedArtist = artist) }
    }

    fun openFolder(folder: FolderGroup) {
        _uiState.update { it.copy(selectedFolder = folder) }
    }

    fun navigateBackFromGroup(): Boolean {
        val s = _uiState.value
        return when {
            s.selectedAlbum != null -> {
                _uiState.update { it.copy(selectedAlbum = null) }
                true
            }
            s.selectedArtist != null -> {
                _uiState.update { it.copy(selectedArtist = null) }
                true
            }
            s.selectedFolder != null -> {
                _uiState.update { it.copy(selectedFolder = null) }
                true
            }
            s.searchVisible -> {
                _uiState.update { it.copy(searchVisible = false, searchQuery = "") }
                true
            }
            else -> false
        }
    }

    fun toggleSearch() {
        _uiState.update { state ->
            val nextVisible = !state.searchVisible
            state.copy(
                searchVisible = nextVisible,
                searchQuery = if (nextVisible) state.searchQuery else ""
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun setEditorExpanded(expanded: Boolean) {
        if (expanded && _uiState.value.currentTrack == null) return
        _uiState.update { it.copy(isEditorExpanded = expanded) }
    }

    fun selectTrack(
        track: AudioTrack,
        autoPlay: Boolean = true,
        expandEditor: Boolean = false
    ) {
        val dec = decoder ?: return
        loadJob?.cancel()
        engine.pause()
        _uiState.update {
            it.copy(
                currentTrack = track,
                isLoadingTrack = true,
                isPlaying = false,
                currentPositionMs = 0L,
                durationMs = track.durationMs,
                isEditorExpanded = expandEditor || it.isEditorExpanded,
                canUndoEdit = false
            )
        }

        loadJob = viewModelScope.launch {
            runCatching {
                val decoded = dec.decodeToEngine(track.uri, engine)
                val peaks = engine.computeWaveformPeaks(WAVEFORM_BUCKETS).toList()
                val duration = decoded.durationMs.coerceAtLeast(1000L)
                applySettingsToEngine(_uiState.value.editorSettings, duration)
                engine.setRepeatOne(_uiState.value.repeatMode == RepeatMode.ONE)

                val updatedTrack = track.copy(
                    durationMs = duration,
                    sampleRate = decoded.sampleRate
                )

                val started = if (autoPlay) engine.play() else false
                updateServiceNotification(updatedTrack, started)

                _uiState.update { state ->
                    state.copy(
                        currentTrack = updatedTrack,
                        isLoadingTrack = false,
                        isPlaying = started,
                        currentPositionMs = 0L,
                        durationMs = duration,
                        waveformPeaks = peaks,
                        editorSettings = state.editorSettings.copy(
                            abLoopEnabled = false,
                            selectionStartMs = 0L,
                            selectionEndMs = duration
                        ),
                        canUndoEdit = false
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingTrack = false,
                        isPlaying = false,
                        snackbarMessage = err.message ?: "Unable to decode audio file"
                    )
                }
            }
        }
    }

    /**
     * Used directly in unit tests when pre-loading PCM into a fake or native engine without MediaCodec.
     */
    internal fun bindLoadedTrackForTest(track: AudioTrack, peaks: List<Float>) {
        val sr = engine.getSampleRate().coerceAtLeast(8000)
        val totalFrames = engine.getTotalFrames()
        val duration = ((totalFrames * 1000L) / sr).coerceAtLeast(track.durationMs)
        _uiState.update {
            it.copy(
                currentTrack = track.copy(durationMs = duration, sampleRate = sr),
                isLoadingTrack = false,
                durationMs = duration,
                waveformPeaks = peaks,
                editorSettings = it.editorSettings.copy(
                    selectionStartMs = 0L,
                    selectionEndMs = duration
                )
            )
        }
    }

    fun playNext(track: AudioTrack) {
        playNextQueue.addLast(track)
        _uiState.update { it.copy(snackbarMessage = "Queued \"${track.title}\" to play next") }
    }

    fun showTrackInfo(track: AudioTrack?) {
        _uiState.update { it.copy(trackInfoDialog = track) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun togglePlayPause() {
        val track = _uiState.value.currentTrack ?: return
        if (engine.isPlaying()) {
            engine.pause()
            _uiState.update { it.copy(isPlaying = false) }
            updateServiceNotification(track, false)
        } else {
            val started = engine.play()
            _uiState.update { it.copy(isPlaying = started) }
            updateServiceNotification(track, started)
        }
    }

    fun seekToMs(positionMs: Long) {
        val duration = _uiState.value.durationMs.coerceAtLeast(1L)
        val clampedMs = positionMs.coerceIn(0L, duration)
        val frame = msToFrame(clampedMs)
        engine.seekToFrame(frame)
        _uiState.update { it.copy(currentPositionMs = clampedMs) }
    }

    fun seekRelativeMs(deltaMs: Long) {
        seekToMs(_uiState.value.currentPositionMs + deltaMs)
    }

    fun skipNext() {
        if (playNextQueue.isNotEmpty()) {
            selectTrack(playNextQueue.removeFirst(), autoPlay = true)
            return
        }
        val list = _uiState.value.combinedTracks
        if (list.isEmpty()) return
        val current = _uiState.value.currentTrack
        val nextTrack = if (_uiState.value.shuffleEnabled && list.size > 1) {
            list.filter { it.uri != current?.uri }.random()
        } else {
            val idx = list.indexOfFirst { it.uri == current?.uri }
            val nextIdx = if (idx < 0) 0 else (idx + 1) % list.size
            list[nextIdx]
        }
        selectTrack(nextTrack, autoPlay = true)
    }

    fun skipPrevious() {
        if (_uiState.value.currentPositionMs > 3000L) {
            seekToMs(0L)
            return
        }
        val list = _uiState.value.combinedTracks
        if (list.isEmpty()) return
        val current = _uiState.value.currentTrack
        val idx = list.indexOfFirst { it.uri == current?.uri }
        val prevIdx = if (idx <= 0) list.lastIndex else idx - 1
        selectTrack(list[prevIdx], autoPlay = true)
    }

    fun toggleShuffle() {
        _uiState.update { it.copy(shuffleEnabled = !it.shuffleEnabled) }
    }

    fun cycleRepeatMode() {
        val next = when (_uiState.value.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        engine.setRepeatOne(next == RepeatMode.ONE)
        _uiState.update { it.copy(repeatMode = next) }
    }

    fun setSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 4.0f)
        _uiState.update { state ->
            val updatedPitch = if (state.editorSettings.varispeed) {
                (12.0 * (ln(clamped.toDouble()) / ln(2.0))).toFloat().coerceIn(-12f, 12f)
            } else {
                state.editorSettings.pitchSemitones
            }
            val nextSettings = state.editorSettings.copy(
                speed = clamped,
                pitchSemitones = updatedPitch
            )
            engine.setSpeed(clamped)
            engine.setPitchSemitones(updatedPitch)
            state.copy(editorSettings = nextSettings)
        }
    }

    fun setPitchSemitones(semitones: Float) {
        val clamped = semitones.coerceIn(-12.0f, 12.0f)
        _uiState.update { state ->
            // Adjusting pitch independently switches off Varispeed lock
            val nextSettings = state.editorSettings.copy(
                pitchSemitones = clamped,
                varispeed = false
            )
            engine.setVarispeed(false)
            engine.setPitchSemitones(clamped)
            state.copy(editorSettings = nextSettings)
        }
    }

    fun toggleVarispeed() {
        _uiState.update { state ->
            val enabled = !state.editorSettings.varispeed
            val linkedPitch = if (enabled) {
                (12.0 * (ln(state.editorSettings.speed.toDouble()) / ln(2.0)))
                    .toFloat()
                    .coerceIn(-12f, 12f)
            } else {
                state.editorSettings.pitchSemitones
            }
            engine.setVarispeed(enabled)
            engine.setPitchSemitones(linkedPitch)
            state.copy(
                editorSettings = state.editorSettings.copy(
                    varispeed = enabled,
                    pitchSemitones = linkedPitch
                )
            )
        }
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0.0f, 1.5f)
        engine.setVolume(clamped)
        _uiState.update {
            it.copy(editorSettings = it.editorSettings.copy(volume = clamped))
        }
    }

    fun toggleReversed() {
        _uiState.update { state ->
            val nextRev = !state.editorSettings.reversed
            engine.setReversed(nextRev)
            state.copy(editorSettings = state.editorSettings.copy(reversed = nextRev))
        }
    }

    fun updateSelection(startMs: Long, endMs: Long) {
        val total = _uiState.value.durationMs.coerceAtLeast(500L)
        val minSpan = 250L.coerceAtMost(total)
        val s = startMs.coerceIn(0L, (total - minSpan).coerceAtLeast(0L))
        val e = endMs.coerceIn(s + minSpan, total)
        _uiState.update { state ->
            val next = state.editorSettings.copy(selectionStartMs = s, selectionEndMs = e)
            if (next.abLoopEnabled) {
                engine.setAbLoop(true, msToFrame(s), msToFrame(e))
            }
            state.copy(editorSettings = next)
        }
    }

    fun toggleAbLoop() {
        _uiState.update { state ->
            val nextEnabled = !state.editorSettings.abLoopEnabled
            val sMs = state.editorSettings.selectionStartMs
            val eMs = state.editorSettings.selectionEndMs
                .coerceAtLeast(sMs + 250L)
                .coerceAtMost(state.durationMs.coerceAtLeast(250L))
            val sFrame = msToFrame(sMs)
            val eFrame = msToFrame(eMs)
            engine.setAbLoop(nextEnabled, sFrame, eFrame)
            if (nextEnabled && (state.currentPositionMs < sMs || state.currentPositionMs > eMs)) {
                engine.seekToFrame(sFrame)
            }
            state.copy(
                editorSettings = state.editorSettings.copy(
                    abLoopEnabled = nextEnabled,
                    selectionStartMs = sMs,
                    selectionEndMs = eMs
                )
            )
        }
    }

    fun trimToSelection() {
        val sMs = _uiState.value.editorSettings.selectionStartMs
        val eMs = _uiState.value.editorSettings.selectionEndMs
        val sFrame = msToFrame(sMs)
        val eFrame = msToFrame(eMs)
        if (engine.trimRange(sFrame, eFrame)) {
            refreshAfterBufferEdit("Trimmed to selection")
        } else {
            _uiState.update { it.copy(snackbarMessage = "Selection is too short to trim") }
        }
    }

    fun cutSelection() {
        val sMs = _uiState.value.editorSettings.selectionStartMs
        val eMs = _uiState.value.editorSettings.selectionEndMs
        val sFrame = msToFrame(sMs)
        val eFrame = msToFrame(eMs)
        if (engine.cutRange(sFrame, eFrame)) {
            refreshAfterBufferEdit("Cut selected region")
        } else {
            _uiState.update { it.copy(snackbarMessage = "Cannot remove entire audio track") }
        }
    }

    fun undoEdit() {
        if (engine.undoEdit()) {
            refreshAfterBufferEdit("Undid last edit")
        }
    }

    private fun refreshAfterBufferEdit(message: String) {
        val sr = engine.getSampleRate().coerceAtLeast(8000)
        val newTotalFrames = engine.getTotalFrames()
        val newDurationMs = (newTotalFrames * 1000L) / sr
        val peaks = engine.computeWaveformPeaks(WAVEFORM_BUCKETS).toList()
        _uiState.update { state ->
            state.copy(
                durationMs = newDurationMs,
                currentPositionMs = frameToMs(engine.getCurrentFrame()),
                waveformPeaks = peaks,
                canUndoEdit = engine.canUndo(),
                editorSettings = state.editorSettings.copy(
                    abLoopEnabled = false,
                    selectionStartMs = 0L,
                    selectionEndMs = newDurationMs
                ),
                snackbarMessage = message
            )
        }
    }

    fun setFadeDurations(fadeInSec: Float, fadeOutSec: Float) {
        val inClamped = fadeInSec.coerceIn(0f, 15f)
        val outClamped = fadeOutSec.coerceIn(0f, 15f)
        engine.setFadeDurations(inClamped, outClamped)
        _uiState.update {
            it.copy(
                editorSettings = it.editorSettings.copy(
                    fadeInSec = inClamped,
                    fadeOutSec = outClamped
                )
            )
        }
    }

    fun setEqBand(bandIndex: Int, gainDb: Float) {
        if (bandIndex !in 0 until EqPreset.BAND_LABELS.size) return
        val clamped = gainDb.coerceIn(-12f, 12f)
        _uiState.update { state ->
            val updated = state.editorSettings.eqBandsDb.toMutableList()
            updated[bandIndex] = clamped
            engine.setEqBandGains(updated.toFloatArray())
            state.copy(
                editorSettings = state.editorSettings.copy(
                    eqBandsDb = updated,
                    eqPresetName = "Custom"
                )
            )
        }
    }

    fun selectEqPreset(preset: EqPreset) {
        engine.setEqBandGains(preset.bandsDb.toFloatArray())
        _uiState.update {
            it.copy(
                editorSettings = it.editorSettings.copy(
                    eqBandsDb = preset.bandsDb,
                    eqPresetName = preset.name
                )
            )
        }
    }

    fun resetEditorEffects() {
        val duration = _uiState.value.durationMs
        val defaults = AudioEditorSettings(
            selectionStartMs = 0L,
            selectionEndMs = duration
        )
        applySettingsToEngine(defaults, duration)
        _uiState.update {
            it.copy(
                editorSettings = defaults,
                snackbarMessage = "Studio effects reset"
            )
        }
    }

    fun exportAudio(fileNameBase: String, format: ExportFormat, selectionOnly: Boolean) {
        val exp = exporter ?: return
        if (exportJob?.isActive == true) return
        val state = _uiState.value
        val totalFrames = engine.getTotalFrames()
        if (totalFrames <= 0L) return

        val startFrame = if (selectionOnly) {
            msToFrame(state.editorSettings.selectionStartMs)
        } else 0L
        val endFrame = if (selectionOnly) {
            msToFrame(state.editorSettings.selectionEndMs).coerceAtLeast(startFrame + 64L)
        } else totalFrames

        exportJob = viewModelScope.launch {
            _uiState.update {
                it.copy(exportState = ExportState.Exporting(0f, "$fileNameBase.${format.extension}"))
            }
            runCatching {
                exp.export(
                    engine = engine,
                    fileNameBase = fileNameBase,
                    format = format,
                    startFrame = startFrame,
                    endFrame = endFrame,
                    onProgress = { p ->
                        _uiState.update {
                            it.copy(
                                exportState = ExportState.Exporting(
                                    p,
                                    "$fileNameBase.${format.extension}"
                                )
                            )
                        }
                    }
                )
            }.onSuccess { result ->
                _uiState.update {
                    it.copy(
                        exportState = ExportState.Completed(
                            uri = result.uri,
                            displayName = result.displayName,
                            format = result.format
                        )
                    )
                }
                refreshLibrary()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        exportState = ExportState.Error(err.message ?: "Export failed")
                    )
                }
            }
        }
    }

    fun dismissExportState() {
        _uiState.update { it.copy(exportState = ExportState.Idle) }
    }

    private fun applySettingsToEngine(settings: AudioEditorSettings, durationMs: Long) {
        engine.setSpeed(settings.speed)
        engine.setPitchSemitones(settings.pitchSemitones)
        engine.setVarispeed(settings.varispeed)
        engine.setVolume(settings.volume)
        engine.setReversed(settings.reversed)
        engine.setFadeDurations(settings.fadeInSec, settings.fadeOutSec)
        engine.setEqBandGains(settings.eqBandsDb.toFloatArray())
        engine.setAbLoop(
            settings.abLoopEnabled,
            msToFrame(settings.selectionStartMs),
            msToFrame(settings.selectionEndMs.coerceAtMost(durationMs))
        )
    }

    private fun startPositionTicker() {
        tickerJob?.cancel()
        tickerJob = viewModelScope.launch {
            while (isActive) {
                val playing = engine.isPlaying()
                val posMs = frameToMs(engine.getCurrentFrame())
                val ended = engine.hasReachedEnd()

                if (_uiState.value.isPlaying != playing || _uiState.value.currentPositionMs != posMs) {
                    _uiState.update {
                        it.copy(
                            isPlaying = playing,
                            currentPositionMs = posMs
                        )
                    }
                }

                if (ended) {
                    onPlaybackReachedEnd()
                }
                delay(if (playing) 32L else 120L)
            }
        }
    }

    private fun onPlaybackReachedEnd() {
        when (_uiState.value.repeatMode) {
            RepeatMode.ONE -> {
                seekToMs(0L)
                engine.play()
            }
            RepeatMode.ALL -> skipNext()
            RepeatMode.OFF -> {
                if (playNextQueue.isNotEmpty() || _uiState.value.shuffleEnabled) {
                    skipNext()
                } else {
                    _uiState.value.currentTrack?.let { updateServiceNotification(it, false) }
                }
            }
        }
    }

    private fun msToFrame(ms: Long): Long {
        val sr = engine.getSampleRate().coerceAtLeast(8000)
        return ((ms.toDouble() * sr) / 1000.0).roundToLong()
    }

    private fun frameToMs(frame: Long): Long {
        val sr = engine.getSampleRate().coerceAtLeast(8000)
        return (frame * 1000L) / sr
    }

    private fun updateServiceNotification(track: AudioTrack, isPlaying: Boolean) {
        val ctx = appContext ?: return
        AudioPlaybackService.updateNotification(ctx, track.title, track.artist, isPlaying)
    }

    override fun onCleared() {
        tickerJob?.cancel()
        loadJob?.cancel()
        exportJob?.cancel()
        appContext?.let { AudioPlaybackService.stop(it) }
        engine.release()
        super.onCleared()
    }

    companion object {
        const val WAVEFORM_BUCKETS = 140

        fun factory(context: Context): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val appCtx = context.applicationContext
                    val engine = NativeAudioEngine()
                    val decoder = MediaCodecAudioDecoder(appCtx)
                    val repo = AudioLibraryRepository(appCtx, decoder)
                    val exporter = AudioExporter(appCtx)
                    return AudioStudioViewModel(appCtx, engine, decoder, repo, exporter) as T
                }
            }
    }
}
