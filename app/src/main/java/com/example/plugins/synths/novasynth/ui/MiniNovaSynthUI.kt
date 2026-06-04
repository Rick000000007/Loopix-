package com.example.plugins.synths.novasynth.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.SynthStateMap
import com.example.plugins.synths.novasynth.NovaSynth
import com.example.plugins.synths.novasynth.presets.SynthPreset

@Composable
fun MiniNovaSynthUI(
    trackId: Int,
    onDoubleTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val synth = remember(trackId) { SynthStateMap.getOrCreateSynth(trackId).apply { this.trackId = trackId } }
    
    // Listen to synth state changes
    var presetName by remember(trackId) { mutableStateOf(synth.activePresetName) }
    var cutoff by remember(trackId) { mutableStateOf(synth.getParameterValue("cutoff")) }
    var resonance by remember(trackId) { mutableStateOf(synth.getParameterValue("resonance")) }
    var volA by remember(trackId) { mutableStateOf(synth.getParameterValue("osc_a_vol")) }
    var volB by remember(trackId) { mutableStateOf(synth.getParameterValue("osc_b_vol")) }
    var attack by remember(trackId) { mutableStateOf(synth.getParameterValue("attack")) }
    var decay by remember(trackId) { mutableStateOf(synth.getParameterValue("decay")) }
    var sustain by remember(trackId) { mutableStateOf(synth.getParameterValue("sustain")) }
    var release by remember(trackId) { mutableStateOf(synth.getParameterValue("release")) }
    var oscAWave by remember(trackId) { mutableStateOf(synth.getParameterValue("osc_a_wave").toInt()) }

    // Synchronize function for preset apply
    val syncState = {
        cutoff = synth.getParameterValue("cutoff")
        resonance = synth.getParameterValue("resonance")
        volA = synth.getParameterValue("osc_a_vol")
        volB = synth.getParameterValue("osc_b_vol")
        attack = synth.getParameterValue("attack")
        decay = synth.getParameterValue("decay")
        sustain = synth.getParameterValue("sustain")
        release = synth.getParameterValue("release")
        oscAWave = synth.getParameterValue("osc_a_wave").toInt()
    }

    val activeAccent = com.example.ui.theme.LocalTrackAccentColor.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(com.example.ui.theme.LoopixTheme.colors.panelBackground)
            .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(8.dp))
            .padding(10.dp)
    ) {
        // Preset selector bar & double tap hint banner
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Preset cycler
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(com.example.ui.theme.LoopixTheme.colors.surfaceHeader)
                        .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(4.dp))
                        .clickable {
                            val presets = synth.presetManager.presets
                            val currentIdx = presets.indexOfFirst { it.name == presetName }
                            if (currentIdx > 0) {
                                val nextPreset = presets[currentIdx - 1]
                                synth.loadPreset(nextPreset)
                                com.example.audio.NativeAudioEngine.syncSynthToNative(trackId, synth)
                                presetName = nextPreset.name
                                syncState()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("<", color = com.example.ui.theme.LoopixTheme.colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                Box(
                    modifier = Modifier
                        .background(com.example.ui.theme.LoopixTheme.colors.surfaceHeader, RoundedCornerShape(4.dp))
                        .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                        .widthIn(min = 100.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        presetName,
                        color = activeAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(com.example.ui.theme.LoopixTheme.colors.surfaceHeader)
                        .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(4.dp))
                        .clickable {
                            val presets = synth.presetManager.presets
                            val currentIdx = presets.indexOfFirst { it.name == presetName }
                            if (currentIdx >= 0 && currentIdx < presets.size - 1) {
                                val nextPreset = presets[currentIdx + 1]
                                synth.loadPreset(nextPreset)
                                com.example.audio.NativeAudioEngine.syncSynthToNative(trackId, synth)
                                presetName = nextPreset.name
                                syncState()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(">", color = com.example.ui.theme.LoopixTheme.colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Clickable Edit Button as secondary option, but visually clear
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(activeAccent)
                    .clickable { onDoubleTap() }
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    "EDIT FULL PANEL",
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Main Rack row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Waveform Canvas Visual & Volume Sliders
            Column(
                modifier = Modifier.weight(1.1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("WAVEFORM & MIX", color = com.example.ui.theme.LoopixTheme.colors.textSecondary, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                
                // Small waveform display
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(com.example.ui.theme.LoopixTheme.colors.background)
                        .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(6.dp))
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val path = Path()
                        val w = size.width
                        val h = size.height
                        val midY = h / 2f
                        
                        path.moveTo(0f, midY)
                        
                        when (oscAWave) {
                            0 -> { // Sine Web
                                for (x in 0..w.toInt() step 2) {
                                    val t = x / w
                                    val y = midY + kotlin.math.sin(t * kotlin.math.PI * 4f).toFloat() * (midY * 0.7f)
                                    path.lineTo(x.toFloat(), y)
                                }
                            }
                            1 -> { // Saw
                                for (x in 0..w.toInt() step 2) {
                                    val t = x / w
                                    val cycle = (t * 2f) % 1.0f
                                    val y = midY + (cycle - 0.5f) * 2f * (midY * 0.7f)
                                    path.lineTo(x.toFloat(), y)
                                }
                            }
                            2 -> { // Square
                                var lastY = midY - (midY * 0.7f)
                                path.moveTo(0f, lastY)
                                for (x in 0..w.toInt() step 2) {
                                    val t = x / w
                                    val activeCycle = (t * 2f) % 1.0f < 0.5f
                                    val nextY = if (activeCycle) midY - (midY * 0.7f) else midY + (midY * 0.7f)
                                    if (nextY != lastY) {
                                        path.lineTo(x.toFloat(), lastY)
                                    }
                                    path.lineTo(x.toFloat(), nextY)
                                    lastY = nextY
                                }
                            }
                            3 -> { // Triangle
                                for (x in 0..w.toInt() step 2) {
                                    val t = x / w
                                    val cycle = (t * 2f) % 1.0f
                                    val amp = if (cycle < 0.5f) cycle * 4f - 1f else (1f - (cycle - 0.5f) * 4f)
                                    val y = midY + amp * (midY * 0.7f)
                                    path.lineTo(x.toFloat(), y)
                                }
                            }
                            else -> { // Unison/Detuned (multiple overlayed waves)
                                for (x in 0..w.toInt() step 2) {
                                    val t = x / w
                                    val y1 = kotlin.math.sin(t * kotlin.math.PI * 4f).toFloat()
                                    val y2 = kotlin.math.sin(t * kotlin.math.PI * 8f).toFloat() * 0.3f
                                    val y = midY + (y1 + y2) * (midY * 0.5f)
                                    path.lineTo(x.toFloat(), y)
                                }
                            }
                        }
                        
                        drawPath(
                            path = path,
                            color = activeAccent,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }
                    
                    Text(
                        text = when(oscAWave) {
                            0 -> "SINE"
                            1 -> "SAW"
                            2 -> "SQUARE"
                            3 -> "TRI"
                            else -> "UNISON"
                        },
                        color = com.example.ui.theme.LoopixTheme.colors.textSecondary.copy(alpha = 0.6f),
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                    )
                }

                // Volume
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    com.example.ui.DawKnob(
                        value = volA,
                        onValueChange = {
                            volA = it
                            synth.parameters["osc_a_vol"]?.value = it
                            com.example.audio.NativeAudioEngine.setSynthWavetablePos(trackId, it)
                        },
                        valueRange = 0f..1f,
                        label = "VOL",
                        valueDisplay = "${(volA * 100).toInt()}%",
                        knobSize = com.example.ui.KnobSize.Small,
                        accentColor = activeAccent
                    )
                }
            }

            // Cutoff & Resonance Knobs
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                com.example.ui.DawKnob(
                    value = cutoff,
                    onValueChange = {
                        cutoff = it
                        synth.parameters["cutoff"]?.value = it
                        com.example.audio.NativeAudioEngine.setSynthCutoff(trackId, it)
                    },
                    valueRange = 100f..12000f,
                    label = "CUTOFF",
                    valueDisplay = "${cutoff.toInt()}Hz",
                    knobSize = com.example.ui.KnobSize.Medium,
                    accentColor = activeAccent
                )

                com.example.ui.DawKnob(
                    value = resonance,
                    onValueChange = {
                        resonance = it
                        synth.parameters["resonance"]?.value = it
                        com.example.audio.NativeAudioEngine.setSynthResonance(trackId, it)
                    },
                    valueRange = 0f..0.95f,
                    label = "RES",
                    valueDisplay = String.format("%.2f", resonance),
                    knobSize = com.example.ui.KnobSize.Medium,
                    accentColor = activeAccent
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // ADSR Quick controls
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text("QUICK ADSR", color = com.example.ui.theme.LoopixTheme.colors.textSecondary, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
            
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                com.example.ui.DawKnob(
                    value = attack,
                    onValueChange = {
                        attack = it
                        synth.parameters["attack"]?.value = it
                        com.example.audio.NativeAudioEngine.setSynthAttack(trackId, it)
                    },
                    valueRange = 0.005f..4f,
                    label = "A",
                    valueDisplay = String.format("%.2f", attack),
                    knobSize = com.example.ui.KnobSize.Small,
                    accentColor = activeAccent
                )
                com.example.ui.DawKnob(
                    value = decay,
                    onValueChange = {
                        decay = it
                        synth.parameters["decay"]?.value = it
                        com.example.audio.NativeAudioEngine.setSynthDecay(trackId, it)
                    },
                    valueRange = 0.01f..4f,
                    label = "D",
                    valueDisplay = String.format("%.2f", decay),
                    knobSize = com.example.ui.KnobSize.Small,
                    accentColor = activeAccent
                )
                com.example.ui.DawKnob(
                    value = sustain,
                    onValueChange = {
                        sustain = it
                        synth.parameters["sustain"]?.value = it
                        com.example.audio.NativeAudioEngine.setSynthSustain(trackId, it)
                    },
                    valueRange = 0f..1f,
                    label = "S",
                    valueDisplay = String.format("%.2f", sustain),
                    knobSize = com.example.ui.KnobSize.Small,
                    accentColor = activeAccent
                )
                com.example.ui.DawKnob(
                    value = release,
                    onValueChange = {
                        release = it
                        synth.parameters["release"]?.value = it
                        com.example.audio.NativeAudioEngine.setSynthRelease(trackId, it)
                    },
                    valueRange = 0.01f..5f,
                    label = "R",
                    valueDisplay = String.format("%.2f", release),
                    knobSize = com.example.ui.KnobSize.Small,
                    accentColor = activeAccent
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        
        // Tactile double-tap cue
        Text(
            "⚡ DOUBLE TAP HEADER TO EXTEND FULL SYNTH WORKSPACE",
            color = activeAccent.copy(alpha = 0.8f),
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp)
        )
    }
}
