package com.example

import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.audio.AudioEnginePort
import com.example.data.AudioLibraryRepository
import com.example.model.AudioTrack
import com.example.model.EqPreset
import com.example.model.LibraryTab
import com.example.model.RepeatMode
import com.example.ui.AudioStudioUiState
import com.example.ui.AudioStudioViewModel
import com.example.ui.components.ExpandedAudioEditorSheet
import com.example.ui.components.LibraryScreen
import com.example.ui.components.MiniPlayerBar
import com.example.ui.theme.AudioStudioTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs
import kotlin.math.sin

private class FakeAudioEngine : AudioEnginePort {
    private var sampleRate = 44100
    private var channels = 2
    private var pcm = ShortArray(0)
    private val undoStack = ArrayDeque<ShortArray>()
    private var currentFrame = 0L
    private var playing = false

    var currentSpeed = 1.0f
    var currentPitchSemitones = 0.0f
    var currentVarispeed = false
    var currentVolume = 1.0f
    var currentReversed = false
    var abLoopEnabled = false
    var loopStartFrame = 0L
    var loopEndFrame = 0L
    var currentRepeatOne = false
    var fadeInSec = 0f
    var fadeOutSec = 0f
    var eqGains = FloatArray(5)

    fun loadSineWave(durationSeconds: Int, rate: Int = 44100) {
        beginTrackLoad(rate, 2)
        val totalFrames = durationSeconds * rate
        val buf = ShortArray(totalFrames * 2)
        for (f in 0 until totalFrames) {
            val s = (sin(2.0 * Math.PI * 440.0 * f / rate) * 16000.0).toInt().toShort()
            buf[f * 2] = s
            buf[f * 2 + 1] = s
        }
        appendPcmChunk(buf, totalFrames)
        finishTrackLoad()
    }

    override fun beginTrackLoad(sampleRate: Int, channels: Int) {
        this.sampleRate = sampleRate
        this.channels = channels
        this.pcm = ShortArray(0)
        undoStack.clear()
    }

    override fun appendPcmChunk(pcm: ShortArray, numFrames: Int) {
        this.pcm = this.pcm + pcm.copyOf(numFrames * channels)
    }

    override fun finishTrackLoad() {
        currentFrame = 0L
    }

    override fun clearTrack() {
        pcm = ShortArray(0)
        currentFrame = 0L
    }

    override fun trimRange(startFrame: Long, endFrame: Long): Boolean {
        val total = getTotalFrames()
        val s = startFrame.coerceIn(0L, total - 1)
        val e = endFrame.coerceIn(s + 1, total)
        if (e - s < 64) return false
        undoStack.addLast(pcm.copyOf())
        pcm = pcm.copyOfRange((s * 2).toInt(), (e * 2).toInt())
        currentFrame = 0L
        abLoopEnabled = false
        return true
    }

    override fun cutRange(startFrame: Long, endFrame: Long): Boolean {
        val total = getTotalFrames()
        val s = startFrame.coerceIn(0L, total - 1)
        val e = endFrame.coerceIn(s + 1, total)
        val rem = total - (e - s)
        if (rem < 64) return false
        undoStack.addLast(pcm.copyOf())
        val left = pcm.copyOfRange(0, (s * 2).toInt())
        val right = pcm.copyOfRange((e * 2).toInt(), pcm.size)
        pcm = left + right
        currentFrame = s.coerceAtMost(getTotalFrames() - 1)
        abLoopEnabled = false
        return true
    }

    override fun undoEdit(): Boolean {
        if (undoStack.isEmpty()) return false
        pcm = undoStack.removeLast()
        currentFrame = 0L
        return true
    }

    override fun canUndo(): Boolean = undoStack.isNotEmpty()

    override fun computeWaveformPeaks(numBuckets: Int): FloatArray =
        FloatArray(numBuckets) { 0.5f }

    override fun play(): Boolean {
        playing = getTotalFrames() > 0
        return playing
    }

    override fun pause() {
        playing = false
    }

    override fun seekToFrame(frame: Long) {
        currentFrame = frame.coerceIn(0L, (getTotalFrames() - 1).coerceAtLeast(0L))
    }

    override fun isPlaying(): Boolean = playing
    override fun hasReachedEnd(): Boolean = false
    override fun getCurrentFrame(): Long = currentFrame
    override fun getTotalFrames(): Long = (pcm.size / 2).toLong()
    override fun getSampleRate(): Int = sampleRate

    override fun setSpeed(speed: Float) { this.currentSpeed = speed }
    override fun setPitchSemitones(semitones: Float) { this.currentPitchSemitones = semitones }
    override fun setVarispeed(enabled: Boolean) { this.currentVarispeed = enabled }
    override fun setVolume(volume: Float) { this.currentVolume = volume }
    override fun setReversed(reversed: Boolean) { this.currentReversed = reversed }
    override fun setAbLoop(enabled: Boolean, startFrame: Long, endFrame: Long) {
        this.abLoopEnabled = enabled
        this.loopStartFrame = startFrame
        this.loopEndFrame = endFrame
    }
    override fun setRepeatOne(repeatOne: Boolean) { this.currentRepeatOne = repeatOne }
    override fun setFadeDurations(fadeInSec: Float, fadeOutSec: Float) {
        this.fadeInSec = fadeInSec
        this.fadeOutSec = fadeOutSec
    }
    override fun setEqBandGains(gainsDb: FloatArray) { this.eqGains = gainsDb.copyOf() }

    private var exportRemaining = 0L
    override fun beginOfflineExport(startFrame: Long, endFrame: Long): Long {
        exportRemaining = ((endFrame - startFrame) / currentSpeed).toLong().coerceAtLeast(1L)
        return exportRemaining
    }

    override fun readOfflineExportChunk(outStereo: ShortArray, maxFrames: Int): Int {
        if (exportRemaining <= 0) return 0
        val count = minOf(exportRemaining, maxFrames.toLong()).toInt()
        exportRemaining -= count
        return count
    }

    override fun endOfflineExport() { exportRemaining = 0L }
    override fun release() {}
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-420dpi")
class AudioStudioTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `dsp speed pitch varispeed eq trim cut undo behave accurately`() {
        val engine = FakeAudioEngine().apply { loadSineWave(durationSeconds = 10) }
        val vm = AudioStudioViewModel(null, engine, null, null, null)
        val track = AudioTrack(
            id = 1L,
            title = "Studio Tone",
            artist = "Test Artist",
            album = "Test Album",
            albumId = 1L,
            durationMs = 10_000L,
            uri = Uri.parse("content://media/external/audio/media/1"),
            folderPath = "/Music",
            folderName = "Music"
        )
        vm.bindLoadedTrackForTest(track, List(140) { 0.5f })

        // Speed 0.25x .. 4.0x
        vm.setSpeed(1.5f)
        assertEquals(1.5f, engine.currentSpeed, 0.001f)
        vm.setSpeed(6.0f)
        assertEquals(4.0f, engine.currentSpeed, 0.001f)
        vm.setSpeed(0.1f)
        assertEquals(0.25f, engine.currentSpeed, 0.001f)

        // Independent Pitch
        vm.setPitchSemitones(5.0f)
        assertEquals(5.0f, engine.currentPitchSemitones, 0.001f)
        assertFalse(engine.currentVarispeed)

        // Varispeed links pitch to 12 * log2(speed)
        vm.setSpeed(2.0f)
        vm.toggleVarispeed()
        assertTrue(engine.currentVarispeed)
        assertTrue(abs(engine.currentPitchSemitones - 12.0f) < 0.05f)

        // Setting pitch directly disables varispeed
        vm.setPitchSemitones(-3.0f)
        assertFalse(engine.currentVarispeed)
        assertEquals(-3.0f, engine.currentPitchSemitones, 0.001f)

        // Equalizer preset + custom band
        vm.selectEqPreset(EqPreset.PRESETS[1]) // Bass Boost
        assertEquals(6.5f, engine.eqGains[0], 0.01f)
        vm.setEqBand(2, 4.0f)
        assertEquals(4.0f, engine.eqGains[2], 0.01f)

        // Reverse, Volume, Fade
        vm.toggleReversed()
        assertTrue(engine.currentReversed)
        vm.setVolume(1.25f)
        assertEquals(1.25f, engine.currentVolume, 0.001f)
        vm.setFadeDurations(1.5f, 2.0f)
        assertEquals(1.5f, engine.fadeInSec, 0.001f)
        assertEquals(2.0f, engine.fadeOutSec, 0.001f)

        // Selection & A-B Loop
        vm.updateSelection(2_000L, 6_000L)
        vm.toggleAbLoop()
        assertTrue(engine.abLoopEnabled)
        assertEquals(44100L * 2, engine.loopStartFrame)
        assertEquals(44100L * 6, engine.loopEndFrame)

        // Trim to [2s..6s] -> 4s duration, then Undo -> back to 10s
        vm.trimToSelection()
        assertEquals(4_000L, vm.uiState.value.durationMs)
        assertTrue(vm.uiState.value.canUndoEdit)

        vm.undoEdit()
        assertEquals(10_000L, vm.uiState.value.durationMs)
    }

    @Test
    fun `library grouping creates albums artists and folders correctly`() {
        val tracks = listOf(
            AudioTrack(1, "Track A", "Artist 1", "Album X", 10, 180_000, Uri.parse("file:///Music/Rock/a.mp3"), "/Music/Rock", "Rock"),
            AudioTrack(2, "Track B", "Artist 1", "Album X", 10, 200_000, Uri.parse("file:///Music/Rock/b.mp3"), "/Music/Rock", "Rock"),
            AudioTrack(3, "Track C", "Artist 2", "Album Y", 20, 150_000, Uri.parse("file:///Music/Jazz/c.mp3"), "/Music/Jazz", "Jazz")
        )

        val albums = AudioLibraryRepository.groupByAlbums(tracks)
        val artists = AudioLibraryRepository.groupByArtists(tracks)
        val folders = AudioLibraryRepository.groupByFolders(tracks)

        assertEquals(2, albums.size)
        assertEquals(2, artists.size)
        assertEquals(2, folders.size)
        assertEquals(2, albums.first { it.name == "Album X" }.trackCount)
    }

    @Test
    fun `ui displays home library tabs and expands mini player into audio studio editor`() {
        val sampleTrack = AudioTrack(
            id = 42L,
            title = "Dream Bigger",
            artist = "Studio Artist",
            album = "Sessions",
            albumId = 5L,
            durationMs = 225_000L,
            uri = Uri.parse("content://media/external/audio/media/42"),
            folderPath = "/Music",
            folderName = "Music"
        )
        var expanded = false

        composeRule.setContent {
            AudioStudioTheme {
                androidx.compose.foundation.layout.Box(
                    modifier = androidx.compose.ui.Modifier.fillMaxSize()
                ) {
                    LibraryScreen(
                        uiState = AudioStudioUiState(
                            hasAudioPermission = true,
                            allTracks = listOf(sampleTrack),
                            selectedTab = LibraryTab.SONGS
                        ),
                        onRequestPermission = {},
                        onOpenAudioFile = {},
                        onSelectTab = {},
                        onOpenAlbum = {},
                        onOpenArtist = {},
                        onOpenFolder = {},
                        onNavigateBackGroup = { false },
                        onToggleSearch = {},
                        onSearchQueryChange = {},
                        onRescanLibrary = {},
                        onPlayTrack = {},
                        onEditTrack = {},
                        onPlayNext = {},
                        onShowTrackInfo = {},
                        bottomContentPadding = 88.dp
                    )
                    MiniPlayerBar(
                        track = sampleTrack,
                        isPlaying = true,
                        currentPositionMs = 45_000L,
                        durationMs = 225_000L,
                        onTogglePlayPause = {},
                        onSkipNext = {},
                        onExpandEditor = { expanded = true },
                        modifier = androidx.compose.ui.Modifier.align(
                            androidx.compose.ui.Alignment.BottomCenter
                        )
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_songs").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_albums").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_artists").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_folders").assertIsDisplayed()
        composeRule.onNodeWithTag("song_card_42").assertIsDisplayed()
        composeRule.onNodeWithTag("mini_player").assertIsDisplayed().performClick()
        assertTrue(expanded)
    }

    @Test
    fun `expanded audio editor renders waveform speed pitch eq and action dock`() {
        val sampleTrack = AudioTrack(
            id = 7L,
            title = "Night Vibes",
            artist = "Audio Lab",
            album = "Midnight",
            albumId = 9L,
            durationMs = 252_000L,
            uri = Uri.parse("content://media/external/audio/media/7"),
            folderPath = "/Music",
            folderName = "Music"
        )

        composeRule.setContent {
            AudioStudioTheme {
                ExpandedAudioEditorSheet(
                    uiState = AudioStudioUiState(
                        currentTrack = sampleTrack,
                        isPlaying = false,
                        currentPositionMs = 45_000L,
                        durationMs = 252_000L,
                        waveformPeaks = List(100) { 0.6f },
                        isEditorExpanded = true,
                        repeatMode = RepeatMode.OFF
                    ),
                    onCollapse = {},
                    onTogglePlayPause = {},
                    onSeekMs = {},
                    onSeekRelativeMs = {},
                    onSkipPrevious = {},
                    onSkipNext = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onSelectionChange = { _, _ -> },
                    onSpeedChange = {},
                    onPitchChange = {},
                    onToggleVarispeed = {},
                    onVolumeChange = {},
                    onToggleReversed = {},
                    onToggleAbLoop = {},
                    onTrimSelection = {},
                    onCutSelection = {},
                    onUndoEdit = {},
                    onFadeChange = { _, _ -> },
                    onEqBandChange = { _, _ -> },
                    onSelectEqPreset = {},
                    onResetEffects = {},
                    onExportAudio = { _, _, _ -> },
                    onDismissExport = {},
                    onShareExportedUri = { _, _ -> }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("expanded_audio_editor").assertIsDisplayed()
        composeRule.onNodeWithTag("interactive_waveform").assertIsDisplayed()
        composeRule.onNodeWithTag("speed_value_label").assertIsDisplayed()
        composeRule.onNodeWithTag("pitch_value_label").assertIsDisplayed()
        composeRule.onNodeWithTag("equalizer_card").assertIsDisplayed()
        composeRule.onNodeWithTag("action_trim").assertIsDisplayed()
        composeRule.onNodeWithTag("action_fade").assertIsDisplayed()
        composeRule.onNodeWithTag("action_ab_loop").assertIsDisplayed()
        composeRule.onNodeWithTag("action_export").assertIsDisplayed()
    }
}
