package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.arrangement.ArrangementEngine
import com.example.sequencer.DrumSample
import com.example.sequencer.StepSequencerEngine
import com.example.ui.theme.LoopixTheme
import androidx.compose.material.icons.filled.Close
import kotlinx.coroutines.flow.MutableStateFlow

@Composable
fun DrumSequencerUI(
    modifier: Modifier = Modifier,
    engine: ArrangementEngine,
    sequencerEngine: StepSequencerEngine,
    onClose: () -> Unit = {}
) {
    val samples by sequencerEngine.samples.collectAsState()
    val activeClip by (sequencerEngine.activeClip ?: MutableStateFlow(null)).collectAsState(initial = null)

    val playheadBeat by engine.playheadPosition.collectAsState()
    val project by engine.project.collectAsState()

    var activeBarIndex by remember { mutableStateOf(0) }
    val timeSig = project.timeSignature
    val barLengthBeats = timeSig.numerator * (4.0 / timeSig.denominator)
    val totalBars = activeClip?.let { ((it.endBeat - it.startBeat) / barLengthBeats).toInt().coerceAtLeast(1) } ?: 1

    Column(modifier = modifier.fillMaxSize().background(LoopixTheme.colors.background)) {
        // Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(LoopixTheme.colors.surfaceHeader)
                .height(48.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = LoopixTheme.colors.textPrimary)
                }
                Text("Drum Editor", style = LoopixTheme.typography.titleMedium, color = LoopixTheme.colors.textPrimary)
                Spacer(Modifier.width(16.dp))
                if (activeClip != null) {
                    Text(activeClip!!.name, style = LoopixTheme.typography.bodyMedium, color = LoopixTheme.colors.accentCyan)
                }
            }

            // Bar Navigation
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { if (activeBarIndex > 0) activeBarIndex-- },
                    enabled = activeBarIndex > 0
                ) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Prev Bar", tint = if (activeBarIndex > 0) LoopixTheme.colors.textPrimary else LoopixTheme.colors.textSecondary)
                }
                
                Text(
                    "Bar ${activeBarIndex + 1} / $totalBars",
                    style = LoopixTheme.typography.bodyMedium,
                    color = LoopixTheme.colors.textPrimary,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                IconButton(
                    onClick = { if (activeBarIndex < totalBars - 1) activeBarIndex++ },
                    enabled = activeBarIndex < totalBars - 1
                ) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next Bar", tint = if (activeBarIndex < totalBars - 1) LoopixTheme.colors.textPrimary else LoopixTheme.colors.textSecondary)
                }
            }
        }

        HorizontalDivider(color = LoopixTheme.colors.border)

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(samples, key = { it.id }) { sample ->
                    DrumSequencerRowClip(
                        sample = sample,
                        clip = activeClip,
                        barIndex = activeBarIndex,
                        barLengthBeats = barLengthBeats,
                        playheadBeat = playheadBeat,
                        engine = engine,
                        onToggleStep = { beat, lengthBeats ->
                            activeClip?.let { clip ->
                                sequencerEngine.toggleStep(clip.id, sample.midiPitch, beat, lengthBeats)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun DrumSequencerRowClip(
    sample: DrumSample,
    clip: com.example.arrangement.TimelineClip?,
    barIndex: Int,
    barLengthBeats: Double,
    playheadBeat: Double,
    onToggleStep: (Double, Double) -> Unit,
    engine: ArrangementEngine
) {
    val snapMode by engine.snapState.snapMode.collectAsState()
    val isSnapEnabled by engine.snapState.snapEnabled.collectAsState()
    
    val stepsPerBar = if (isSnapEnabled && engine.snapState.getActiveSnapInterval() > 0.0) {
        val beatsPerStep = engine.snapState.getActiveSnapInterval()
        (barLengthBeats / beatsPerStep).toInt().coerceIn(1, 128)
    } else {
        16
    }
    
    val stepLength = barLengthBeats / stepsPerBar
    val startBeat = barIndex * barLengthBeats

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(LoopixTheme.colors.panelBackground)
            .border(0.5.dp, LoopixTheme.colors.borderLight),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Sample Header Track
        Row(
            modifier = Modifier
                .width(120.dp)
                .fillMaxHeight()
                .background(LoopixTheme.colors.surface)
                .clickable { /* Sample properties */ }
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.width(4.dp).fillMaxHeight(0.6f).background(sample.color, RoundedCornerShape(2.dp)))
            Spacer(Modifier.width(8.dp))
            Text(
                text = sample.name,
                style = LoopixTheme.typography.bodySmall,
                color = LoopixTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.Medium
            )
        }

        // Steps Grid
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(LoopixTheme.colors.background)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(clip?.id ?: "") {
                        detectTapGestures(
                            onTap = { offset ->
                                val stepW = size.width / stepsPerBar
                                val stepIndex = (offset.x / stepW).toInt().coerceIn(0, stepsPerBar - 1)
                                val beat = startBeat + (stepIndex * stepLength)
                                onToggleStep(beat, stepLength)
                            }
                        )
                    }
                    .pointerInput(clip?.id ?: "") {
                        // Drag to "paint" steps
                        var lastToggledStep = -1
                        detectDragGestures(
                            onDrag = { change, _ ->
                                val stepW = size.width / stepsPerBar
                                val stepIndex = (change.position.x / stepW).toInt().coerceIn(0, stepsPerBar - 1)
                                if (stepIndex != lastToggledStep) {
                                    val beat = startBeat + (stepIndex * stepLength)
                                    onToggleStep(beat, stepLength)
                                    lastToggledStep = stepIndex
                                }
                            },
                            onDragEnd = { lastToggledStep = -1 },
                            onDragCancel = { lastToggledStep = -1 }
                        )
                    }
            ) {
                val stepW = size.width / stepsPerBar
                val stepH = size.height
                val padding = 2.dp.toPx()

                // Draw background grid
                for (i in 0 until stepsPerBar) {
                    val x = i * stepW
                    val isBeat = i % 4 == 0
                    
                    val bgAlpha = if (isBeat) 0.15f else 0.05f
                    drawRoundRect(
                        color = LoopixTheme.colors.surfaceHeader.copy(alpha = bgAlpha),
                        topLeft = Offset(x + padding, padding + size.height * 0.15f),
                        size = Size(stepW - (padding * 2), stepH * 0.7f),
                        cornerRadius = CornerRadius(4.dp.toPx())
                    )
                }

                // Draw active steps
                clip?.notes?.filter { it.pitch == sample.midiPitch && it.startBeat >= startBeat && it.startBeat < startBeat + barLengthBeats }?.forEach { step ->
                    val stepIndex = ((step.startBeat - startBeat) / stepLength).toInt()
                    if (stepIndex in 0 until stepsPerBar) {
                        val x = stepIndex * stepW
                        drawRoundRect(
                            color = sample.color,
                            topLeft = Offset(x + padding, padding + size.height * 0.1f),
                            size = Size(stepW - (padding * 2), stepH * 0.8f),
                            cornerRadius = CornerRadius(4.dp.toPx())
                        )
                    }
                }

                // Draw Playhead
                if (clip != null) {
                    val clipStartGlobal = clip.startBeat
                    if (playheadBeat >= clipStartGlobal + startBeat && playheadBeat < clipStartGlobal + startBeat + barLengthBeats) {
                        val localPlayhead = playheadBeat - clipStartGlobal
                        val playheadX = ((localPlayhead - startBeat) / barLengthBeats).toFloat() * size.width
                        drawLine(
                            color = Color.White.copy(alpha = 0.5f),
                            start = Offset(playheadX, 0f),
                            end = Offset(playheadX, size.height),
                            strokeWidth = 3f
                        )
                    }
                }
            }
        }
    }
}
