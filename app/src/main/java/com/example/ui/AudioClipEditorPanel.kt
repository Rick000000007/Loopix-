package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.arrangement.ArrangementEngine
import com.example.arrangement.TimelineClip
import com.example.ui.theme.LoopixTheme
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke

@Composable
fun AudioClipEditorPanel(clip: TimelineClip, engine: ArrangementEngine) {
    Column(modifier = Modifier.fillMaxSize().background(LoopixTheme.colors.surface)) {
        // Toolbar
        Row(
            modifier = Modifier.fillMaxWidth().background(LoopixTheme.colors.surfaceHeader).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(clip.name, color = LoopixTheme.colors.brand, style = LoopixTheme.typography.titleMedium)
            Spacer(modifier = Modifier.weight(1f))
            // Action buttons
            Button(onClick = { 
                updateClip(clip, engine) { it.copy(isMuted = !it.isMuted) } 
            }) { Text(if (clip.isMuted) "Unmute" else "Mute") }
            Spacer(Modifier.width(8.dp))
            Button(onClick = {
                updateClip(clip, engine) { it.copy(isReversed = !it.isReversed) }
            }) { Text("Reverse") }
            Spacer(Modifier.width(8.dp))
            Button(onClick = {
                updateClip(clip, engine) { it.copy(isNormalized = !it.isNormalized) }
            }) { Text("Normalize") }
        }

        Row(modifier = Modifier.fillMaxSize()) {
            // Left Controls
            Column(modifier = Modifier.width(200.dp).fillMaxHeight().padding(8.dp)) {
                Text("Volume", color = LoopixTheme.colors.textSecondary)
                Slider(value = clip.volume, onValueChange = { v -> updateClip(clip, engine) { it.copy(volume = v) } }, valueRange = 0f..2f)
                
                Text("Pan", color = LoopixTheme.colors.textSecondary)
                Slider(value = clip.pan, onValueChange = { v -> updateClip(clip, engine) { it.copy(pan = v) } }, valueRange = 0f..1f)
                
                Text("Pitch", color = LoopixTheme.colors.textSecondary)
                Slider(value = clip.pitchShift, onValueChange = { v -> updateClip(clip, engine) { it.copy(pitchShift = v) } }, valueRange = -12f..12f)
                
                Text("Speed (Stretch)", color = LoopixTheme.colors.textSecondary)
                Slider(value = clip.stretchRatio.toFloat(), onValueChange = { v -> updateClip(clip, engine) { it.copy(stretchRatio = v.toDouble()) } }, valueRange = 0.5f..2f)
            }

            // Waveform Editor
            Box(modifier = Modifier.weight(1f).fillMaxHeight().background(LoopixTheme.colors.background).padding(8.dp)) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val midY = h / 2f
                    // Draw a mockup waveform
                    drawLine(Color.DarkGray, Offset(0f, midY), Offset(w, midY), strokeWidth = 1f)
                    
                    var x = 0f
                    while (x < w) {
                        val amplitude = (Math.random() * h * 0.8).toFloat()
                        drawLine(
                            color = LoopixTheme.colors.accentLime.copy(alpha = 0.7f),
                            start = Offset(x, midY - amplitude / 2),
                            end = Offset(x, midY + amplitude / 2),
                            strokeWidth = 2f
                        )
                        x += 4f
                    }
                    
                    // Draw fades
                    if (clip.fadeInLengthBeats > 0) {
                        val fadeW = (clip.fadeInLengthBeats / clip.endBeat).toFloat() * w
                        drawLine(Color.White, Offset(0f, h), Offset(fadeW, 0f), strokeWidth = 2f)
                    }
                }
                
                Text("Audio File: ${clip.filePath ?: "Unlinked"}", color = Color.White, modifier = Modifier.align(Alignment.BottomStart).padding(8.dp))
            }
        }
    }
}

private fun updateClip(clip: TimelineClip, engine: ArrangementEngine, update: (TimelineClip) -> TimelineClip) {
    val newClip = update(clip)
    engine.updateClip(clip.id, newClip)
}
