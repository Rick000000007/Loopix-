package com.example.performance

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.arrangement.ArrangementEngine
import com.example.arrangement.ArrangementTrack
import com.example.ui.theme.LoopixTheme

@Composable
fun PerformanceWorkspace(
    modifier: Modifier = Modifier,
    engine: PerformanceEngine,
    arrangementEngine: ArrangementEngine
) {
    val scenes by engine.scenes.collectAsState()
    val activeClips by engine.activeClips.collectAsState()
    val queuedClips by engine.queuedClips.collectAsState()
    val project by arrangementEngine.project.collectAsState()
    val playhead by arrangementEngine.playheadPosition.collectAsState()
    
    // Periodically update playhead for testing quantization sync visually
    LaunchedEffect(playhead) {
        engine.updatePlayhead(playhead)
    }

    Row(modifier = modifier.fillMaxSize().background(LoopixTheme.colors.background)) {
        // Left side: Session view (Scenes / Tracks grid)
        Column(modifier = Modifier.weight(0.7f).fillMaxHeight().padding(8.dp)) {
            // Track Headers
            Row(modifier = Modifier.fillMaxWidth().height(40.dp)) {
                // Scene Master column spacer
                Spacer(modifier = Modifier.width(60.dp))
                project.tracks.forEach { track ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(horizontal = 4.dp)
                            .background(LoopixTheme.colors.surfaceHeader, RoundedCornerShape(4.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = track.name,
                            color = LoopixTheme.colors.textPrimary,
                            style = LoopixTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(8.dp))
            
            // Grid
            LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                items(scenes) { scene ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(60.dp)
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Scene Launch Button
                        Box(
                            modifier = Modifier
                                .width(60.dp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(4.dp))
                                .background(LoopixTheme.colors.surface)
                                .border(1.dp, LoopixTheme.colors.borderLight, RoundedCornerShape(4.dp))
                                .clickable { engine.launchScene(scene.id) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("▶", color = LoopixTheme.colors.active)
                        }
                        
                        // Clip slots
                        project.tracks.forEach { track ->
                            val clip = scene.clips[track.id]
                            val isActive = activeClips[track.id] == clip?.id && clip != null
                            val isQueued = queuedClips[track.id] == clip?.id && clip != null
                            
                            Box(modifier = Modifier.weight(1f).fillMaxHeight().padding(horizontal = 4.dp)) {
                                if (clip != null) {
                                    val bg = if (isActive) LoopixTheme.colors.brand
                                             else if (isQueued) LoopixTheme.colors.active
                                             else clip.color.copy(alpha = 0.5f)
                                             
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(bg)
                                            .border(1.dp, if (isActive || isQueued) Color.White else Color.Transparent, RoundedCornerShape(4.dp))
                                            .clickable { engine.launchClip(track.id, clip.id) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(clip.name, color = Color.White, style = LoopixTheme.typography.labelSmall)
                                    }
                                } else {
                                    // Empty slot - stopping clip slot
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(LoopixTheme.colors.surfaceHeader.copy(alpha = 0.5f))
                                            .clickable { engine.stopTrack(track.id) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("▪", color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
                
                // Track stop buttons
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Spacer(modifier = Modifier.width(60.dp))
                        project.tracks.forEach { track ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .padding(horizontal = 4.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(LoopixTheme.colors.surface)
                                    .clickable { engine.stopTrack(track.id) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Stop", color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                
                // Mini-mixer
                item {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("LIVE MIXER", color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelSmall, modifier = Modifier.padding(start = 60.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Spacer(modifier = Modifier.width(60.dp))
                        project.tracks.forEach { track ->
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .padding(horizontal = 4.dp)
                                    .background(LoopixTheme.colors.surface, RoundedCornerShape(4.dp)),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Bottom
                            ) {
                                // Simple fader visualization
                                Box(modifier = Modifier.weight(1f).width(20.dp).padding(vertical = 8.dp)) {
                                    Box(modifier = Modifier.fillMaxHeight().width(4.dp).background(LoopixTheme.colors.borderLight).align(Alignment.Center))
                                    val faderYPercent = 1f - (track.volume / 1.5f).coerceIn(0f, 1f)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .width(20.dp)
                                            .pointerInput(track.id) {
                                                detectDragGestures { change, dragAmount ->
                                                    change.consume()
                                                    if (size.height > 0) {
                                                        val newVol = ((1f - (change.position.y / size.height)) * 1.5f).coerceIn(0f, 1.5f)
                                                        arrangementEngine.setTrackVolume(track.id, newVol)
                                                    }
                                                }
                                            }
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopCenter)
                                                .offset(y = (faderYPercent * 104).dp)
                                                .size(20.dp, 10.dp)
                                                .background(LoopixTheme.colors.active, RoundedCornerShape(2.dp))
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        
        // Right side: Performance FX / XY Pad
        Column(
            modifier = Modifier
                .weight(0.3f)
                .fillMaxHeight()
                .background(LoopixTheme.colors.surfaceHeader)
                .padding(8.dp)
        ) {
            Text("PERFORMANCE FX", color = LoopixTheme.colors.brand, style = LoopixTheme.typography.titleMedium)
            
            Spacer(modifier = Modifier.height(16.dp))
            
            Text("CUTOFF / RESONANCE", color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelSmall)
            
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(LoopixTheme.colors.surface)
                    .border(2.dp, LoopixTheme.colors.borderLight, RoundedCornerShape(8.dp))
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            if (size.width > 0 && size.height > 0) {
                                val x = (change.position.x / size.width)
                                val y = 1f - (change.position.y / size.height)
                                engine.updateXYPad(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
                            }
                        }
                    }
            ) {
                // Draw grid lines
                androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    for (i in 1..3) {
                        drawLine(LoopixTheme.colors.borderLight.copy(alpha = 0.3f), Offset(w * i / 4, 0f), Offset(w * i / 4, h))
                        drawLine(LoopixTheme.colors.borderLight.copy(alpha = 0.3f), Offset(0f, h * i / 4), Offset(w, h * i / 4))
                    }
                }
                
                val cx by engine.filterCutoff.collectAsState()
                val cy by engine.filterResonance.collectAsState()
                
                // Draw dot
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp)
                ) {
                    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                        val pos = Offset(cx * size.width, (1f - cy) * size.height)
                        drawCircle(color = LoopixTheme.colors.brand, radius = 16.dp.toPx(), center = pos)
                        drawCircle(color = Color.White, radius = 4.dp.toPx(), center = pos)
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(24.dp))
            
            Text("QUANTIZATION", color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelSmall)
            Spacer(modifier = Modifier.height(8.dp))
            val quant by engine.quantizationMode.collectAsState()
            
            LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                items(QuantizationMode.values()) { mode ->
                    val isActive = quant == mode
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (isActive) LoopixTheme.colors.brand else LoopixTheme.colors.surface)
                            .clickable { engine.setQuantizationMode(mode) }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text(mode.label, color = if (isActive) Color.White else LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelSmall)
                    }
                }
            }
            
            Spacer(modifier = Modifier.weight(1f))
            
            // BPM & Record Section
            val bpm by engine.bpm.collectAsState()
            val isRecording by engine.isRecording.collectAsState()
            
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 4.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(LoopixTheme.colors.surface)
                        .border(1.dp, LoopixTheme.colors.borderLight, RoundedCornerShape(8.dp))
                        .clickable { engine.setBpm(if (bpm == 120.0f) 140.0f else 120.0f) }
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("BPM: ${bpm.toInt()}", color = LoopixTheme.colors.textPrimary, style = LoopixTheme.typography.labelSmall)
                }
                
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 4.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isRecording) Color.Red else LoopixTheme.colors.surface)
                        .border(1.dp, if (isRecording) Color.Red else LoopixTheme.colors.borderLight, RoundedCornerShape(8.dp))
                        .clickable { engine.toggleRecording() }
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("REC LIVE", color = if (isRecording) Color.White else LoopixTheme.colors.textPrimary, style = LoopixTheme.typography.labelSmall)
                }
            }
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFFE53935))
                    .clickable { engine.stopAllClips() },
                contentAlignment = Alignment.Center
            ) {
                Text("STOP ALL CLIPS", color = Color.White, style = LoopixTheme.typography.titleMedium)
            }
        }
    }
}
