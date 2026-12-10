package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueMuted
import com.example.ui.theme.StudioCard
import com.example.ui.theme.TextPrimary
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
    val startRatio = (selectionStartMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val endRatio = (selectionEndMs.toFloat() / safeDuration.toFloat()).coerceIn(startRatio, 1f)
    val playheadRatio = (currentPositionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    val latestStartMs by rememberUpdatedState(selectionStartMs)
    val latestEndMs by rememberUpdatedState(selectionEndMs)
    val latestDuration by rememberUpdatedState(safeDuration)
    val latestOnSeek by rememberUpdatedState(onSeekMs)
    val latestOnSelect by rememberUpdatedState(onSelectionChange)

    val handleHitRadiusPx = with(LocalDensity.current) { 26.dp.toPx() }
    var activeDrag by remember { mutableStateOf(DragTarget.NONE) }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(104.dp)
                .background(Color.Transparent)
                .testTag("interactive_waveform")
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        val ratio = (offset.x / width).coerceIn(0f, 1f)
                        latestOnSeek((ratio * latestDuration).toLong())
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            val width = size.width.toFloat().coerceAtLeast(1f)
                            val ax = (latestStartMs.toFloat() / latestDuration.toFloat()) * width
                            val bx = (latestEndMs.toFloat() / latestDuration.toFloat()) * width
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
                            val targetMs = (ratio * latestDuration).toLong()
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
                val topPad = 10.dp.toPx()
                val bottomPad = 10.dp.toPx()
                val drawH = (h - topPad - bottomPad).coerceAtLeast(8f)
                val centerY = topPad + drawH / 2f

                val ax = startRatio * w
                val bx = endRatio * w
                val px = playheadRatio * w

                // Highlighted selection region background
                if (bx > ax) {
                    drawRect(
                        color = if (abLoopEnabled) ElectricBlue.copy(alpha = 0.28f) else ElectricBlueMuted,
                        topLeft = Offset(ax, topPad),
                        size = Size((bx - ax).coerceAtLeast(1f), drawH)
                    )
                }

                // Waveform vertical bars
                val barList = if (peaks.isNotEmpty()) peaks else List(80) { 0.12f }
                val n = barList.size
                val slotW = w / n.toFloat()
                val barW = (slotW * 0.56f).coerceAtLeast(1.5.dp.toPx())
                val corner = CornerRadius(barW / 2f, barW / 2f)

                barList.forEachIndexed { idx, amp ->
                    val barCenterX = (idx + 0.5f) * slotW
                    val inSelection = barCenterX in ax..bx
                    val barH = (amp.coerceIn(0.05f, 1f) * drawH * 0.92f).coerceAtLeast(4.dp.toPx())
                    drawRoundRect(
                        color = if (inSelection) WaveformActive else WaveformInactive,
                        topLeft = Offset(barCenterX - barW / 2f, centerY - barH / 2f),
                        size = Size(barW, barH),
                        cornerRadius = corner
                    )
                }

                // Playhead line
                drawLine(
                    color = WaveformPlayhead.copy(alpha = 0.85f),
                    start = Offset(px, topPad),
                    end = Offset(px, topPad + drawH),
                    strokeWidth = 1.75.dp.toPx()
                )

                // Handle A & Handle B vertical markers + circular top knobs
                val handleStroke = 2.dp.toPx()
                val knobRadius = 5.5.dp.toPx()

                drawLine(
                    color = WaveformPlayhead,
                    start = Offset(ax, topPad),
                    end = Offset(ax, topPad + drawH),
                    strokeWidth = handleStroke
                )
                drawCircle(
                    color = WaveformPlayhead,
                    radius = knobRadius,
                    center = Offset(ax.coerceIn(knobRadius, w - knobRadius), topPad)
                )

                drawLine(
                    color = WaveformPlayhead,
                    start = Offset(bx, topPad),
                    end = Offset(bx, topPad + drawH),
                    strokeWidth = handleStroke
                )
                drawCircle(
                    color = WaveformPlayhead,
                    radius = knobRadius,
                    center = Offset(bx.coerceIn(knobRadius, w - knobRadius), topPad)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TimecodePill(text = formatTimeMs(selectionStartMs), highlighted = false)
            TimecodePill(
                text = formatTimeMs((selectionEndMs - selectionStartMs).coerceAtLeast(0L)),
                highlighted = true
            )
            TimecodePill(text = formatTimeMs(selectionEndMs), highlighted = false)
        }
    }
}

@Composable
private fun TimecodePill(text: String, highlighted: Boolean) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (highlighted) ElectricBlue.copy(alpha = 0.18f) else StudioCard
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = if (highlighted) TextPrimary else TextSecondary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
