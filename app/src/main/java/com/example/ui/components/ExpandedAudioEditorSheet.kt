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
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueMuted
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioCardBorder
import com.example.ui.theme.StudioDanger
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

private enum class EditorSubSheet {
    NONE, EQUALIZER, TRIM_CUT, FADE, EXPORT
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

    BackHandler {
        if (activeSubSheet != EditorSubSheet.NONE) {
            activeSubSheet = EditorSubSheet.NONE
        } else {
            onCollapse()
        }
    }

    Surface(
        color = StudioSurfaceElevated,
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
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Drag handle
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(StudioCardBorder)
                )
            }

            // 1. Track Info Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TrackArtwork(artUri = track.albumArtUri, size = 56.dp, cornerRadius = 12.dp)

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleLarge,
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
                            tint = ElectricBlue
                        )
                    }
                }

                IconButton(
                    onClick = onResetEffects,
                    modifier = Modifier.testTag("reset_effects_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.RestartAlt,
                        contentDescription = "Reset studio effects",
                        tint = TextSecondary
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
                    color = ElectricBlue,
                    trackColor = StudioCard,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // 2. Playback Progress Bar
            Column(modifier = Modifier.fillMaxWidth()) {
                val dur = uiState.durationMs.coerceAtLeast(1L)
                val pos = uiState.currentPositionMs.coerceIn(0L, dur)
                Slider(
                    value = pos.toFloat() / dur.toFloat(),
                    onValueChange = { ratio -> onSeekMs((ratio * dur).toLong()) },
                    colors = SliderDefaults.colors(
                        thumbColor = TextPrimary,
                        activeTrackColor = ElectricBlue,
                        inactiveTrackColor = StudioCardBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_progress_slider")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatTimeMs(pos),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                    Text(
                        text = formatTimeMs(dur),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                }
            }

            // 3. Music Transport Controls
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
                        tint = if (uiState.repeatMode != RepeatMode.OFF) ElectricBlue else TextSecondary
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
                        modifier = Modifier.size(30.dp)
                    )
                }

                IconButton(
                    onClick = { onSeekRelativeMs(-10_000L) },
                    modifier = Modifier.testTag("editor_rewind_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.FastRewind,
                        contentDescription = "Rewind 10 seconds",
                        tint = TextSecondary
                    )
                }

                Box(
                    modifier = Modifier
                        .size(62.dp)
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
                        tint = TextSecondary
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
                        modifier = Modifier.size(30.dp)
                    )
                }

                IconButton(
                    onClick = onToggleShuffle,
                    modifier = Modifier.testTag("editor_shuffle_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Shuffle,
                        contentDescription = stringResource(R.string.cd_shuffle),
                        tint = if (uiState.shuffleEnabled) ElectricBlue else TextSecondary
                    )
                }
            }

            // 4. Interactive Waveform with A/B Handles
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

            // 5. Speed, Pitch & Equalizer Cards
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Speed Card (0.25x - 4.00x)
                Surface(
                    color = StudioCard,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1.15f)
                        .border(1.dp, StudioCardBorder, RoundedCornerShape(16.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Speed,
                                contentDescription = null,
                                tint = ElectricBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Speed",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                        Text(
                            text = "%.2fx".format(settings.speed),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            modifier = Modifier
                                .clickable { onSpeedChange(1.0f) }
                                .testTag("speed_value_label")
                        )
                        Slider(
                            value = settings.speed,
                            onValueChange = { raw ->
                                val stepped = (raw * 20f).roundToInt() / 20f
                                onSpeedChange(stepped)
                            },
                            valueRange = 0.25f..4.0f,
                            colors = SliderDefaults.colors(
                                thumbColor = TextPrimary,
                                activeTrackColor = ElectricBlue,
                                inactiveTrackColor = StudioCardBorder
                            ),
                            modifier = Modifier
                                .height(28.dp)
                                .testTag("speed_slider")
                        )
                    }
                }

                // Pitch Card (-12..+12 st)
                Surface(
                    color = StudioCard,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1.15f)
                        .border(
                            1.dp,
                            if (settings.varispeed) ElectricBlue.copy(alpha = 0.6f) else StudioCardBorder,
                            RoundedCornerShape(16.dp)
                        )
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MusicNote,
                                contentDescription = null,
                                tint = ElectricBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (settings.varispeed) "Varispeed" else "Pitch",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                        val sign = if (settings.pitchSemitones > 0.05f) "+" else ""
                        Text(
                            text = "$sign%.1f st".format(settings.pitchSemitones),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            modifier = Modifier
                                .clickable { onPitchChange(0f) }
                                .testTag("pitch_value_label")
                        )
                        Slider(
                            value = settings.pitchSemitones,
                            onValueChange = { raw ->
                                val stepped = (raw * 2f).roundToInt() / 2f
                                onPitchChange(stepped)
                            },
                            valueRange = -12.0f..12.0f,
                            colors = SliderDefaults.colors(
                                thumbColor = TextPrimary,
                                activeTrackColor = ElectricBlue,
                                inactiveTrackColor = StudioCardBorder
                            ),
                            modifier = Modifier
                                .height(28.dp)
                                .testTag("pitch_slider")
                        )
                    }
                }

                // Equalizer Card
                Surface(
                    color = StudioCard,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(0.85f)
                        .height(104.dp)
                        .border(
                            1.dp,
                            if (settings.eqBandsDb.any { kotlin.math.abs(it) > 0.1f }) ElectricBlue else StudioCardBorder,
                            RoundedCornerShape(16.dp)
                        )
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { activeSubSheet = EditorSubSheet.EQUALIZER }
                        .testTag("equalizer_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = TextPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "EQ",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = settings.eqPresetName,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Varispeed, Reverse, Volume compact studio strip
            Surface(
                color = StudioCard,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, StudioCardBorder, RoundedCornerShape(14.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudioMiniToggle(
                        label = "Varispeed",
                        icon = Icons.Default.Link,
                        active = settings.varispeed,
                        onClick = onToggleVarispeed,
                        modifier = Modifier.testTag("varispeed_toggle")
                    )

                    StudioMiniToggle(
                        label = "Reverse",
                        icon = Icons.Default.Replay,
                        active = settings.reversed,
                        onClick = onToggleReversed,
                        modifier = Modifier.testTag("reverse_toggle")
                    )

                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Volume",
                            tint = ElectricBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Slider(
                            value = settings.volume,
                            onValueChange = onVolumeChange,
                            valueRange = 0f..1.5f,
                            colors = SliderDefaults.colors(
                                thumbColor = TextPrimary,
                                activeTrackColor = ElectricBlue,
                                inactiveTrackColor = StudioCardBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(28.dp)
                                .testTag("volume_slider")
                        )
                        Text(
                            text = "${(settings.volume * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
            }

            // 6. Bottom Action Buttons: Trim, Fade, A-B Loop, Export
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                EditorBottomAction(
                    label = stringResource(R.string.action_trim),
                    icon = Icons.Default.ContentCut,
                    active = false,
                    onClick = { activeSubSheet = EditorSubSheet.TRIM_CUT },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("action_trim")
                )
                EditorBottomAction(
                    label = stringResource(R.string.action_fade),
                    icon = Icons.Default.GraphicEq,
                    active = settings.fadeInSec > 0.05f || settings.fadeOutSec > 0.05f,
                    onClick = { activeSubSheet = EditorSubSheet.FADE },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("action_fade")
                )
                EditorBottomAction(
                    label = stringResource(R.string.action_ab_loop),
                    icon = Icons.Default.Repeat,
                    active = settings.abLoopEnabled,
                    onClick = onToggleAbLoop,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("action_ab_loop")
                )
                EditorBottomAction(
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
private fun StudioMiniToggle(
    label: String,
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (active) ElectricBlueMuted else StudioBackground,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
            .height(36.dp)
            .border(
                1.dp,
                if (active) ElectricBlue else StudioCardBorder,
                RoundedCornerShape(10.dp)
            )
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) ElectricBlue else TextSecondary,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) TextPrimary else TextSecondary
            )
        }
    }
}

@Composable
private fun EditorBottomAction(
    label: String,
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (active) ElectricBlueMuted else StudioCard
    val border = if (active) ElectricBlue else StudioCardBorder

    Surface(
        color = bg,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .height(66.dp)
            .border(1.dp, border, RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) ElectricBlue else TextPrimary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) ElectricBlue else TextSecondary,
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
                Text("Done", color = ElectricBlue)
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
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, tint = ElectricBlue)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Undo Last Trim / Cut", color = ElectricBlue)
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
                Text("Done", color = ElectricBlue)
            }
        }

        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Fade In", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text("%.1f s".format(fadeInSec), style = MaterialTheme.typography.labelMedium, color = ElectricBlue)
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
                Text("%.1f s".format(fadeOutSec), style = MaterialTheme.typography.labelMedium, color = ElectricBlue)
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
