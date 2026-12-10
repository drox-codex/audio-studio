package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.EditorPillSurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WaveformActive
import com.example.ui.theme.WaveformInactive
import com.example.ui.theme.WaveformPlayhead
import kotlin.math.abs

private enum class DragTarget {
    NONE, HANDLE_A, HANDLE_B, PLAYHEAD
}

@Composable
fun InteractiveWaveform(
    peaks: List<Float>,
    durationMs: Long,
    currentPositionMs: Long,
    selectionStartMs: Long,
    selectionEndMs: Long,
    abLoopEnabled: Boolean,
    onSeekMs: (Long) -> Unit,
    onSelectionChange: (Long, Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    var zoomLevel by remember { mutableIntStateOf(1) } // 1x, 2x, 4x

    val windowSpanMs = (safeDuration / zoomLevel.toLong()).coerceAtLeast(1L)
    val windowStartMs = if (zoomLevel == 1) {
        0L
    } else {
        (currentPositionMs - windowSpanMs / 2L).coerceIn(0L, (safeDuration - windowSpanMs).coerceAtLeast(0L))
    }
    val windowEndMs = (windowStartMs + windowSpanMs).coerceAtMost(safeDuration)

    fun msToRatio(ms: Long): Float =
        ((ms - windowStartMs).toFloat() / (windowEndMs - windowStartMs).coerceAtLeast(1L).toFloat())

    fun ratioToMs(ratio: Float): Long =
        (windowStartMs + ratio.coerceIn(0f, 1f) * (windowEndMs - windowStartMs)).toLong()
            .coerceIn(0L, safeDuration)

    val startRatio = msToRatio(selectionStartMs)
    val endRatio = msToRatio(selectionEndMs)
    val playheadRatio = msToRatio(currentPositionMs).coerceIn(0f, 1f)

    val latestStartMs by rememberUpdatedState(selectionStartMs)
    val latestEndMs by rememberUpdatedState(selectionEndMs)
    val latestDuration by rememberUpdatedState(safeDuration)
    val latestWindowStart by rememberUpdatedState(windowStartMs)
    val latestWindowEnd by rememberUpdatedState(windowEndMs)
    val latestOnSeek by rememberUpdatedState(onSeekMs)
    val latestOnSelect by rememberUpdatedState(onSelectionChange)

    val handleHitRadiusPx = with(LocalDensity.current) { 24.dp.toPx() }
    var activeDrag by remember { mutableStateOf(DragTarget.NONE) }

    Column(modifier = modifier.fillMaxWidth()) {
        // Top-right Zoom control row matching reference screenshot
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (zoomLevel > 1) {
                Surface(
                    color = EditorPillSurface,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.padding(end = 6.dp)
                ) {
                    Text(
                        text = "${zoomLevel}x",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricBlueBright,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            IconButton(
                onClick = {
                    zoomLevel = when (zoomLevel) {
                        1 -> 2
                        2 -> 4
                        else -> 1
                    }
                },
                modifier = Modifier
                    .size(40.dp)
                    .testTag("waveform_zoom_button")
            ) {
                Icon(
                    imageVector = if (zoomLevel >= 4) Icons.Default.ZoomOut else Icons.Default.ZoomIn,
                    contentDescription = "Zoom waveform",
                    tint = if (zoomLevel > 1) ElectricBlueBright else TextSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .background(Color.Transparent)
                .testTag("interactive_waveform")
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        val ratio = (offset.x / width).coerceIn(0f, 1f)
                        val target = (latestWindowStart + ratio * (latestWindowEnd - latestWindowStart)).toLong()
                            .coerceIn(0L, latestDuration)
                        latestOnSeek(target)
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            val width = size.width.toFloat().coerceAtLeast(1f)
                            val span = (latestWindowEnd - latestWindowStart).coerceAtLeast(1L).toFloat()
                            val ax = ((latestStartMs - latestWindowStart).toFloat() / span) * width
                            val bx = ((latestEndMs - latestWindowStart).toFloat() / span) * width
                            val distA = abs(startOffset.x - ax)
                            val distB = abs(startOffset.x - bx)
                            activeDrag = when {
                                distA <= handleHitRadiusPx && distA <= distB -> DragTarget.HANDLE_A
                                distB <= handleHitRadiusPx -> DragTarget.HANDLE_B
                                else -> DragTarget.PLAYHEAD
                            }
                        },
                        onDragEnd = { activeDrag = DragTarget.NONE },
                        onDragCancel = { activeDrag = DragTarget.NONE },
                        onDrag = { change, _ ->
                            change.consume()
                            val width = size.width.toFloat().coerceAtLeast(1f)
                            val ratio = (change.position.x / width).coerceIn(0f, 1f)
                            val targetMs = (latestWindowStart + ratio * (latestWindowEnd - latestWindowStart))
                                .toLong()
                                .coerceIn(0L, latestDuration)
                            val minGap = 250L.coerceAtMost(latestDuration)

                            when (activeDrag) {
                                DragTarget.HANDLE_A -> {
                                    val clampedStart = targetMs.coerceIn(0L, (latestEndMs - minGap).coerceAtLeast(0L))
                                    latestOnSelect(clampedStart, latestEndMs)
                                }
                                DragTarget.HANDLE_B -> {
                                    val clampedEnd = targetMs.coerceIn(
                                        (latestStartMs + minGap).coerceAtMost(latestDuration),
                                        latestDuration
                                    )
                                    latestOnSelect(latestStartMs, clampedEnd)
                                }
                                DragTarget.PLAYHEAD -> {
                                    latestOnSeek(targetMs)
                                }
                                DragTarget.NONE -> Unit
                            }
                        }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val topPad = 8.dp.toPx()
                val bottomPad = 8.dp.toPx()
                val drawH = (h - topPad - bottomPad).coerceAtLeast(16f)
                val centerY = topPad + drawH / 2f

                val clampedStartX = (startRatio * w).coerceIn(0f, w)
                val clampedEndX = (endRatio * w).coerceIn(clampedStartX, w)
                val px = playheadRatio * w

                val hasCustomSelection = selectionStartMs > 150L || (safeDuration - selectionEndMs) > 150L
                if ((abLoopEnabled || hasCustomSelection) && clampedEndX > clampedStartX) {
                    drawRect(
                        color = if (abLoopEnabled) ElectricBlue.copy(alpha = 0.22f) else ElectricBlueMuted,
                        topLeft = Offset(clampedStartX, topPad),
                        size = Size((clampedEndX - clampedStartX).coerceAtLeast(1f), drawH)
                    )
                }

                // Slice waveform peaks according to zoom window
                val rawList = if (peaks.isNotEmpty()) peaks else List(100) { 0.25f }
                val totalPeaks = rawList.size
                val startIdx = ((windowStartMs.toFloat() / safeDuration.toFloat()) * totalPeaks)
                    .toInt()
                    .coerceIn(0, (totalPeaks - 1).coerceAtLeast(0))
                val endIdx = ((windowEndMs.toFloat() / safeDuration.toFloat()) * totalPeaks)
                    .toInt()
                    .coerceIn(startIdx + 1, totalPeaks)
                val visibleBars = rawList.subList(startIdx, endIdx)

                val n = visibleBars.size.coerceAtLeast(1)
                val slotW = w / n.toFloat()
                val barW = (slotW * 0.44f).coerceIn(1.2.dp.toPx(), 3.2.dp.toPx())
                val corner = CornerRadius(barW / 2f, barW / 2f)

                visibleBars.forEachIndexed { idx, amp ->
                    val barCenterX = (idx + 0.5f) * slotW
                    val isPlayedOrSelected = if (abLoopEnabled || hasCustomSelection) {
                        barCenterX in clampedStartX..clampedEndX
                    } else {
                        barCenterX <= px
                    }
                    val barH = (amp.coerceIn(0.04f, 1f) * drawH * 0.94f).coerceAtLeast(4.dp.toPx())
                    drawRoundRect(
                        color = if (isPlayedOrSelected) WaveformActive else WaveformInactive,
                        topLeft = Offset(barCenterX - barW / 2f, centerY - barH / 2f),
                        size = Size(barW, barH),
                        cornerRadius = corner
                    )
                }

                // Playhead line
                drawLine(
                    color = ElectricBlueBright,
                    start = Offset(px, topPad),
                    end = Offset(px, topPad + drawH),
                    strokeWidth = 2.dp.toPx()
                )

                // A and B selection handle markers (shown prominently when A-B loop or custom selection is active)
                if (abLoopEnabled || hasCustomSelection) {
                    val knobRadius = 5.dp.toPx()
                    if (startRatio in 0f..1f) {
                        drawLine(
                            color = WaveformPlayhead,
                            start = Offset(clampedStartX, topPad),
                            end = Offset(clampedStartX, topPad + drawH),
                            strokeWidth = 1.8.dp.toPx()
                        )
                        drawCircle(
                            color = WaveformPlayhead,
                            radius = knobRadius,
                            center = Offset(clampedStartX.coerceIn(knobRadius, w - knobRadius), topPad)
                        )
                    }
                    if (endRatio in 0f..1f) {
                        drawLine(
                            color = WaveformPlayhead,
                            start = Offset(clampedEndX, topPad),
                            end = Offset(clampedEndX, topPad + drawH),
                            strokeWidth = 1.8.dp.toPx()
                        )
                        drawCircle(
                            color = WaveformPlayhead,
                            radius = knobRadius,
                            center = Offset(clampedEndX.coerceIn(knobRadius, w - knobRadius), topPad)
                        )
                    }
                }
            }
        }
    }
}
