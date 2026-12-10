package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AudioTrack
import com.example.model.EqPreset
import com.example.model.ExportFormat
import com.example.model.ExportState
import com.example.model.RepeatMode
import com.example.ui.AudioStudioUiState
import com.example.ui.theme.EditorIconBox
import com.example.ui.theme.EditorMidnightBg
import com.example.ui.theme.EditorPillBorder
import com.example.ui.theme.EditorPillSurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueMuted
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioCardBorder
import com.example.ui.theme.StudioDanger
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class EditorSubSheet {
    NONE, EQUALIZER, TRIM_CUT, FADE, EXPORT
}

private enum class HeroSliderMode {
    RATE, PITCH, VOLUME
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpandedAudioEditorSheet(
    uiState: AudioStudioUiState,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekMs: (Long) -> Unit,
    onSeekRelativeMs: (Long) -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSelectionChange: (Long, Long) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit,
    onToggleVarispeed: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleReversed: () -> Unit,
    onToggleAbLoop: () -> Unit,
    onTrimSelection: () -> Unit,
    onCutSelection: () -> Unit,
    onUndoEdit: () -> Unit,
    onFadeChange: (Float, Float) -> Unit,
    onEqBandChange: (Int, Float) -> Unit,
    onSelectEqPreset: (EqPreset) -> Unit,
    onResetEffects: () -> Unit,
    onExportAudio: (String, ExportFormat, Boolean) -> Unit,
    onDismissExport: () -> Unit,
    onShareExportedUri: (android.net.Uri, ExportFormat) -> Unit,
    modifier: Modifier = Modifier
) {
    val track = uiState.currentTrack ?: return
    val settings = uiState.editorSettings
    var activeSubSheet by remember { mutableStateOf(EditorSubSheet.NONE) }
    var sliderMode by remember { mutableStateOf(HeroSliderMode.RATE) }

    BackHandler {
        if (activeSubSheet != EditorSubSheet.NONE) {
            activeSubSheet = EditorSubSheet.NONE
        } else {
            onCollapse()
        }
    }

    Surface(
        color = EditorMidnightBg,
        modifier = modifier
            .fillMaxSize()
            .testTag("expanded_audio_editor")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Top Track Info Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (track.albumArtUri != null) {
                    TrackArtwork(artUri = track.albumArtUri, size = 48.dp, cornerRadius = 14.dp)
                } else {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(EditorIconBox)
                            .border(1.dp, EditorPillBorder, RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = stringResource(R.string.cd_album_art),
                            tint = ElectricBlueBright,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${track.artist} • ${formatTimeMs(uiState.durationMs)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (uiState.canUndoEdit) {
                    IconButton(
                        onClick = onUndoEdit,
                        modifier = Modifier.testTag("undo_edit_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Undo,
                            contentDescription = "Undo edit",
                            tint = ElectricBlueBright
                        )
                    }
                }

                IconButton(
                    onClick = onResetEffects,
                    modifier = Modifier.testTag("reset_effects_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Sync,
                        contentDescription = "Reset studio effects",
                        tint = TextPrimary
                    )
                }

                IconButton(
                    onClick = onCollapse,
                    modifier = Modifier.testTag("collapse_editor_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.cd_collapse_editor),
                        tint = TextPrimary
                    )
                }
            }

            if (uiState.isLoadingTrack) {
                LinearProgressIndicator(
                    color = ElectricBlueBright,
                    trackColor = EditorPillSurface,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // 2. Hero Rate / Pitch / Volume Control Section (matching screenshot)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val activeLabel = when (sliderMode) {
                    HeroSliderMode.RATE -> if (settings.varispeed) "Varispeed" else "Rate"
                    HeroSliderMode.PITCH -> "Pitch"
                    HeroSliderMode.VOLUME -> "Volume"
                }
                val activeValueText = when (sliderMode) {
                    HeroSliderMode.RATE -> "${(settings.speed * 100f).roundToInt()}%"
                    HeroSliderMode.PITCH -> {
                        val sign = if (settings.pitchSemitones > 0.05f) "+" else ""
                        "$sign%.1f st".format(settings.pitchSemitones)
                    }
                    HeroSliderMode.VOLUME -> "${(settings.volume * 100f).roundToInt()}%"
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = activeLabel,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )

                    Text(
                        text = activeValueText,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = ElectricBlueBright
                    )

                    IconButton(
                        onClick = {
                            when (sliderMode) {
                                HeroSliderMode.RATE -> onSpeedChange(1.0f)
                                HeroSliderMode.PITCH -> onPitchChange(0.0f)
                                HeroSliderMode.VOLUME -> onVolumeChange(1.0f)
                            }
                        },
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("hero_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Replay,
                            contentDescription = "Reset $activeLabel",
                            tint = TextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                when (sliderMode) {
                    HeroSliderMode.RATE -> {
                        Slider(
                            value = settings.speed,
                            onValueChange = { raw ->
                                val stepped = (raw * 20f).roundToInt() / 20f
                                onSpeedChange(stepped)
                            },
                            valueRange = 0.25f..4.0f,
                            colors = SliderDefaults.colors(
                                thumbColor = ElectricBlueBright,
                                activeTrackColor = ElectricBlue,
                                inactiveTrackColor = EditorPillBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("speed_slider")
                        )
                    }

                    HeroSliderMode.PITCH -> {
                        Slider(
                            value = settings.pitchSemitones,
                            onValueChange = { raw ->
                                val stepped = (raw * 2f).roundToInt() / 2f
                                onPitchChange(stepped)
                            },
                            valueRange = -12.0f..12.0f,
                            colors = SliderDefaults.colors(
                                thumbColor = ElectricBlueBright,
                                activeTrackColor = ElectricBlue,
                                inactiveTrackColor = EditorPillBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pitch_slider")
                        )
                    }

                    HeroSliderMode.VOLUME -> {
                        Slider(
                            value = settings.volume,
                            onValueChange = onVolumeChange,
                            valueRange = 0f..1.5f,
                            colors = SliderDefaults.colors(
                                thumbColor = ElectricBlueBright,
                                activeTrackColor = ElectricBlue,
                                inactiveTrackColor = EditorPillBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("volume_slider")
                        )
                    }
                }

                // Compact DSP Mode & Toggle Strip (keeps Speed, Pitch, Varispeed, Volume, Reverse accessible)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HeroModeChip(
                        label = "Rate ${(settings.speed * 100f).roundToInt()}%",
                        selected = sliderMode == HeroSliderMode.RATE,
                        onClick = { sliderMode = HeroSliderMode.RATE },
                        modifier = Modifier.testTag("speed_value_label")
                    )
                    val pitchSign = if (settings.pitchSemitones > 0.05f) "+" else ""
                    HeroModeChip(
                        label = "Pitch $pitchSign%.1fst".format(settings.pitchSemitones),
                        selected = sliderMode == HeroSliderMode.PITCH,
                        onClick = { sliderMode = HeroSliderMode.PITCH },
                        modifier = Modifier.testTag("pitch_value_label")
                    )
                    HeroModeChip(
                        label = "Vol ${(settings.volume * 100f).roundToInt()}%",
                        selected = sliderMode == HeroSliderMode.VOLUME,
                        onClick = { sliderMode = HeroSliderMode.VOLUME },
                        modifier = Modifier.testTag("volume_mode_chip")
                    )
                    HeroModeChip(
                        label = "Varispeed",
                        selected = settings.varispeed,
                        onClick = onToggleVarispeed,
                        modifier = Modifier.testTag("varispeed_toggle")
                    )
                    HeroModeChip(
                        label = "Reverse",
                        selected = settings.reversed,
                        onClick = onToggleReversed,
                        modifier = Modifier.testTag("reverse_toggle")
                    )
                }
            }

            // 3. Loop Pill Bar (Loop  [A]  [B]  X)
            val dur = uiState.durationMs.coerceAtLeast(1L)
            val hasCustomSelection = settings.selectionStartMs > 150L || (dur - settings.selectionEndMs) > 150L
            Surface(
                color = EditorPillSurface,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .border(
                        width = 1.dp,
                        color = if (settings.abLoopEnabled) ElectricBlue else EditorPillBorder,
                        shape = RoundedCornerShape(18.dp)
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Loop",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        if (settings.abLoopEnabled || hasCustomSelection) {
                            Text(
                                text = "${formatTimeMs(settings.selectionStartMs)}–${formatTimeMs(settings.selectionEndMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricBlueBright
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LoopMarkerButton(
                            label = "A",
                            active = settings.selectionStartMs > 150L || settings.abLoopEnabled,
                            onClick = {
                                val pos = uiState.currentPositionMs.coerceIn(0L, (dur - 300L).coerceAtLeast(0L))
                                val end = settings.selectionEndMs.coerceAtLeast(pos + 300L).coerceAtMost(dur)
                                onSelectionChange(pos, end)
                            },
                            modifier = Modifier.testTag("loop_marker_a")
                        )
                        LoopMarkerButton(
                            label = "B",
                            active = (dur - settings.selectionEndMs) > 150L || settings.abLoopEnabled,
                            onClick = {
                                val start = settings.selectionStartMs.coerceIn(0L, (dur - 300L).coerceAtLeast(0L))
                                val pos = uiState.currentPositionMs.coerceIn(start + 300L, dur)
                                onSelectionChange(start, pos)
                                if (!settings.abLoopEnabled) onToggleAbLoop()
                            },
                            modifier = Modifier.testTag("loop_marker_b")
                        )
                    }

                    IconButton(
                        onClick = {
                            if (settings.abLoopEnabled) onToggleAbLoop()
                            onSelectionChange(0L, dur)
                        },
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("loop_clear_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Clear A-B Loop",
                            tint = TextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // 4. Tall Prominent Waveform with Zoom Toggle
            InteractiveWaveform(
                peaks = uiState.waveformPeaks,
                durationMs = uiState.durationMs,
                currentPositionMs = uiState.currentPositionMs,
                selectionStartMs = settings.selectionStartMs,
                selectionEndMs = settings.selectionEndMs,
                abLoopEnabled = settings.abLoopEnabled,
                onSeekMs = onSeekMs,
                onSelectionChange = onSelectionChange
            )

            // 5. Playback Progress Scrubber
            Column(modifier = Modifier.fillMaxWidth()) {
                val pos = uiState.currentPositionMs.coerceIn(0L, dur)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = formatTimeMs(pos),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                    Slider(
                        value = pos.toFloat() / dur.toFloat(),
                        onValueChange = { ratio -> onSeekMs((ratio * dur).toLong()) },
                        colors = SliderDefaults.colors(
                            thumbColor = ElectricBlueBright,
                            activeTrackColor = ElectricBlue,
                            inactiveTrackColor = EditorPillBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("editor_progress_slider")
                    )
                    Text(
                        text = formatTimeMs(dur),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                }
            }

            // 6. Transport Controls Row (7 controls with prominent blue Play/Pause circle)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onCycleRepeat,
                    modifier = Modifier.testTag("editor_repeat_button")
                ) {
                    Icon(
                        imageVector = if (uiState.repeatMode == RepeatMode.ONE) {
                            Icons.Default.RepeatOne
                        } else {
                            Icons.Default.Repeat
                        },
                        contentDescription = stringResource(R.string.cd_repeat),
                        tint = if (uiState.repeatMode != RepeatMode.OFF) ElectricBlueBright else TextPrimary
                    )
                }

                IconButton(
                    onClick = onSkipPrevious,
                    modifier = Modifier.testTag("editor_prev_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipPrevious,
                        contentDescription = stringResource(R.string.cd_previous),
                        tint = TextPrimary,
                        modifier = Modifier.size(28.dp)
                    )
                }

                IconButton(
                    onClick = { onSeekRelativeMs(-10_000L) },
                    modifier = Modifier.testTag("editor_rewind_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.FastRewind,
                        contentDescription = "Rewind 10 seconds",
                        tint = TextPrimary,
                        modifier = Modifier.size(26.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(66.dp)
                        .shadow(14.dp, CircleShape, ambientColor = ElectricBlue, spotColor = ElectricBlue)
                        .clip(CircleShape)
                        .background(ElectricBlue)
                        .clickable(onClick = onTogglePlayPause)
                        .testTag("editor_play_pause_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (uiState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = stringResource(R.string.cd_play_pause),
                        tint = TextPrimary,
                        modifier = Modifier.size(34.dp)
                    )
                }

                IconButton(
                    onClick = { onSeekRelativeMs(10_000L) },
                    modifier = Modifier.testTag("editor_forward_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.FastForward,
                        contentDescription = "Forward 10 seconds",
                        tint = TextPrimary,
                        modifier = Modifier.size(26.dp)
                    )
                }

                IconButton(
                    onClick = onSkipNext,
                    modifier = Modifier.testTag("editor_next_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = stringResource(R.string.cd_next),
                        tint = TextPrimary,
                        modifier = Modifier.size(28.dp)
                    )
                }

                IconButton(
                    onClick = onToggleShuffle,
                    modifier = Modifier.testTag("editor_shuffle_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Shuffle,
                        contentDescription = stringResource(R.string.cd_shuffle),
                        tint = if (uiState.shuffleEnabled) ElectricBlueBright else TextPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            // 7. Floating Bottom 5-Action Pill Dock (Trim | Fade | A-B Loop | EQ | Export)
            val eqActive = settings.eqBandsDb.any { abs(it) > 0.1f }
            val fadeActive = settings.fadeInSec > 0.05f || settings.fadeOutSec > 0.05f
            Surface(
                color = EditorPillSurface,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(70.dp)
                    .border(1.dp, EditorPillBorder, RoundedCornerShape(22.dp))
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DockActionItem(
                        label = stringResource(R.string.action_trim),
                        icon = Icons.Default.ContentCut,
                        active = false,
                        onClick = { activeSubSheet = EditorSubSheet.TRIM_CUT },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("action_trim")
                    )
                    VerticalDivider(modifier = Modifier.fillMaxHeight(0.55f), color = EditorPillBorder)
                    DockActionItem(
                        label = stringResource(R.string.action_fade),
                        icon = Icons.Default.GraphicEq,
                        active = fadeActive,
                        onClick = { activeSubSheet = EditorSubSheet.FADE },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("action_fade")
                    )
                    VerticalDivider(modifier = Modifier.fillMaxHeight(0.55f), color = EditorPillBorder)
                    DockActionItem(
                        label = stringResource(R.string.action_ab_loop),
                        icon = Icons.Default.Repeat,
                        active = settings.abLoopEnabled,
                        onClick = onToggleAbLoop,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("action_ab_loop")
                    )
                    VerticalDivider(modifier = Modifier.fillMaxHeight(0.55f), color = EditorPillBorder)
                    DockActionItem(
                        label = "EQ",
                        icon = Icons.Default.Tune,
                        active = eqActive,
                        onClick = { activeSubSheet = EditorSubSheet.EQUALIZER },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("equalizer_card")
                    )
                    VerticalDivider(modifier = Modifier.fillMaxHeight(0.55f), color = EditorPillBorder)
                    DockActionItem(
                        label = stringResource(R.string.action_export),
                        icon = Icons.Default.IosShare,
                        active = false,
                        onClick = { activeSubSheet = EditorSubSheet.EXPORT },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("action_export")
                    )
                }
            }
        }
    }

    // Sub-sheets for Equalizer, Trim/Cut, Fade, and Export
    when (activeSubSheet) {
        EditorSubSheet.EQUALIZER -> {
            ModalBottomSheet(
                onDismissRequest = { activeSubSheet = EditorSubSheet.NONE },
                containerColor = StudioSurfaceElevated
            ) {
                EqualizerBottomSheetContent(
                    bandsDb = settings.eqBandsDb,
                    activePreset = settings.eqPresetName,
                    onBandChange = onEqBandChange,
                    onSelectPreset = onSelectEqPreset,
                    onClose = { activeSubSheet = EditorSubSheet.NONE }
                )
            }
        }

        EditorSubSheet.TRIM_CUT -> {
            ModalBottomSheet(
                onDismissRequest = { activeSubSheet = EditorSubSheet.NONE },
                containerColor = StudioSurfaceElevated
            ) {
                TrimCutBottomSheetContent(
                    selectionStartMs = settings.selectionStartMs,
                    selectionEndMs = settings.selectionEndMs,
                    canUndo = uiState.canUndoEdit,
                    onTrim = {
                        onTrimSelection()
                        activeSubSheet = EditorSubSheet.NONE
                    },
                    onCut = {
                        onCutSelection()
                        activeSubSheet = EditorSubSheet.NONE
                    },
                    onUndo = {
                        onUndoEdit()
                        activeSubSheet = EditorSubSheet.NONE
                    }
                )
            }
        }

        EditorSubSheet.FADE -> {
            ModalBottomSheet(
                onDismissRequest = { activeSubSheet = EditorSubSheet.NONE },
                containerColor = StudioSurfaceElevated
            ) {
                FadeBottomSheetContent(
                    fadeInSec = settings.fadeInSec,
                    fadeOutSec = settings.fadeOutSec,
                    onFadeChange = onFadeChange,
                    onClose = { activeSubSheet = EditorSubSheet.NONE }
                )
            }
        }

        EditorSubSheet.EXPORT -> {
            ExportAudioDialog(
                track = track,
                selectionStartMs = settings.selectionStartMs,
                selectionEndMs = settings.selectionEndMs,
                durationMs = uiState.durationMs,
                exportState = uiState.exportState,
                onExport = onExportAudio,
                onDismiss = {
                    onDismissExport()
                    activeSubSheet = EditorSubSheet.NONE
                },
                onShare = onShareExportedUri
            )
        }

        EditorSubSheet.NONE -> Unit
    }
}

@Composable
private fun HeroModeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) ElectricBlueMuted else EditorPillSurface,
        shape = RoundedCornerShape(50),
        modifier = modifier
            .height(32.dp)
            .border(
                width = 1.dp,
                color = if (selected) ElectricBlueBright else EditorPillBorder,
                shape = RoundedCornerShape(50)
            )
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) TextPrimary else TextSecondary
            )
        }
    }
}

@Composable
private fun LoopMarkerButton(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (active) ElectricBlueMuted else EditorIconBox,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
            .width(48.dp)
            .height(32.dp)
            .border(
                width = 1.dp,
                color = if (active) ElectricBlueBright else EditorPillBorder,
                shape = RoundedCornerShape(10.dp)
            )
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = if (active) TextPrimary else TextSecondary
            )
        }
    }
}

@Composable
private fun DockActionItem(
    label: String,
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) ElectricBlueBright else TextPrimary,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) ElectricBlueBright else TextSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun EqualizerBottomSheetContent(
    bandsDb: List<Float>,
    activePreset: String,
    onBandChange: (Int, Float) -> Unit,
    onSelectPreset: (EqPreset) -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "5-Band Studio Equalizer",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
            TextButton(onClick = onClose) {
                Text("Done", color = ElectricBlueBright)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EqPreset.PRESETS.forEach { preset ->
                val selected = activePreset == preset.name
                FilterChip(
                    selected = selected,
                    onClick = { onSelectPreset(preset) },
                    label = { Text(preset.name) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricBlue,
                        selectedLabelColor = TextPrimary,
                        containerColor = StudioCard,
                        labelColor = TextSecondary
                    )
                )
            }
        }

        EqPreset.BAND_LABELS.forEachIndexed { idx, label ->
            val gain = bandsDb.getOrElse(idx) { 0f }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                    modifier = Modifier.width(52.dp)
                )
                Slider(
                    value = gain,
                    onValueChange = { onBandChange(idx, it) },
                    valueRange = -12f..12f,
                    colors = SliderDefaults.colors(
                        thumbColor = TextPrimary,
                        activeTrackColor = ElectricBlue,
                        inactiveTrackColor = StudioCardBorder
                    ),
                    modifier = Modifier.weight(1f)
                )
                val sign = if (gain > 0.05f) "+" else ""
                Text(
                    text = "$sign%.1f dB".format(gain),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextPrimary,
                    modifier = Modifier.width(58.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun TrimCutBottomSheetContent(
    selectionStartMs: Long,
    selectionEndMs: Long,
    canUndo: Boolean,
    onTrim: () -> Unit,
    onCut: () -> Unit,
    onUndo: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Trim & Cut Selection",
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary
        )
        Text(
            text = "Selected range: ${formatTimeMs(selectionStartMs)} – ${formatTimeMs(selectionEndMs)} " +
                "(${formatTimeMs((selectionEndMs - selectionStartMs).coerceAtLeast(0L))})",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )

        Button(
            onClick = onTrim,
            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = TextPrimary),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("confirm_trim_button")
        ) {
            Icon(Icons.Default.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Trim (Keep Only Selection)")
        }

        OutlinedButton(
            onClick = onCut,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("confirm_cut_button")
        ) {
            Text("Cut (Remove Selection)", color = StudioDanger)
        }

        if (canUndo) {
            TextButton(
                onClick = onUndo,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, tint = ElectricBlueBright)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Undo Last Trim / Cut", color = ElectricBlueBright)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun FadeBottomSheetContent(
    fadeInSec: Float,
    fadeOutSec: Float,
    onFadeChange: (Float, Float) -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Fade In & Fade Out",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
            TextButton(onClick = onClose) {
                Text("Done", color = ElectricBlueBright)
            }
        }

        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Fade In", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text("%.1f s".format(fadeInSec), style = MaterialTheme.typography.labelMedium, color = ElectricBlueBright)
            }
            Slider(
                value = fadeInSec,
                onValueChange = { raw ->
                    val stepped = (raw * 10f).roundToInt() / 10f
                    onFadeChange(stepped, fadeOutSec)
                },
                valueRange = 0f..10f,
                colors = SliderDefaults.colors(
                    thumbColor = TextPrimary,
                    activeTrackColor = ElectricBlue,
                    inactiveTrackColor = StudioCardBorder
                )
            )
        }

        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Fade Out", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text("%.1f s".format(fadeOutSec), style = MaterialTheme.typography.labelMedium, color = ElectricBlueBright)
            }
            Slider(
                value = fadeOutSec,
                onValueChange = { raw ->
                    val stepped = (raw * 10f).roundToInt() / 10f
                    onFadeChange(fadeInSec, stepped)
                },
                valueRange = 0f..10f,
                colors = SliderDefaults.colors(
                    thumbColor = TextPrimary,
                    activeTrackColor = ElectricBlue,
                    inactiveTrackColor = StudioCardBorder
                )
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun ExportAudioDialog(
    track: AudioTrack,
    selectionStartMs: Long,
    selectionEndMs: Long,
    durationMs: Long,
    exportState: ExportState,
    onExport: (String, ExportFormat, Boolean) -> Unit,
    onDismiss: () -> Unit,
    onShare: (android.net.Uri, ExportFormat) -> Unit
) {
    var fileName by remember(track.id) { mutableStateOf("${track.title}_AudioStudio") }
    var format by remember { mutableStateOf(ExportFormat.M4A) }
    var selectionOnly by remember {
        mutableStateOf(selectionStartMs > 200L || (durationMs - selectionEndMs) > 200L)
    }

    AlertDialog(
        onDismissRequest = { if (exportState !is ExportState.Exporting) onDismiss() },
        containerColor = StudioSurfaceElevated,
        title = {
            Text(
                text = "Export Processed Audio",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (exportState) {
                    is ExportState.Idle -> {
                        OutlinedTextField(
                            value = fileName,
                            onValueChange = { fileName = it },
                            label = { Text("File name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Text("Format", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExportFormat.entries.forEach { fmt ->
                                FilterChip(
                                    selected = format == fmt,
                                    onClick = { format = fmt },
                                    label = { Text(fmt.name) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ElectricBlue,
                                        selectedLabelColor = TextPrimary,
                                        containerColor = StudioCard,
                                        labelColor = TextSecondary
                                    )
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Export selection only",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "${formatTimeMs(selectionStartMs)} – ${formatTimeMs(selectionEndMs)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            Switch(
                                checked = selectionOnly,
                                onCheckedChange = { selectionOnly = it },
                                colors = SwitchDefaults.colors(checkedTrackColor = ElectricBlue)
                            )
                        }
                    }

                    is ExportState.Exporting -> {
                        Text(
                            text = "Rendering ${exportState.fileName}…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        LinearProgressIndicator(
                            progress = { exportState.progress },
                            color = ElectricBlue,
                            trackColor = StudioCardBorder,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "${(exportState.progress * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary
                        )
                    }

                    is ExportState.Completed -> {
                        Text(
                            text = "Saved to Music/AudioStudio/${exportState.displayName}",
                            style = MaterialTheme.typography.bodyLarge,
                            color = StudioSuccess
                        )
                    }

                    is ExportState.Error -> {
                        Text(
                            text = exportState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = StudioDanger
                        )
                    }
                }
            }
        },
        confirmButton = {
            when (exportState) {
                is ExportState.Idle -> {
                    Button(
                        onClick = { onExport(fileName, format, selectionOnly) },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)
                    ) {
                        Text("Export", color = TextPrimary)
                    }
                }

                is ExportState.Completed -> {
                    Button(
                        onClick = { onShare(exportState.uri, exportState.format) },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)
                    ) {
                        Text("Share", color = TextPrimary)
                    }
                }

                is ExportState.Error -> {
                    Button(onClick = onDismiss) {
                        Text("Close")
                    }
                }

                is ExportState.Exporting -> Unit
            }
        },
        dismissButton = {
            if (exportState !is ExportState.Exporting) {
                TextButton(onClick = onDismiss) {
                    Text(
                        text = if (exportState is ExportState.Completed) "Done" else "Cancel",
                        color = TextSecondary
                    )
                }
            }
        }
    )
}
