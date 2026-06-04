package com.example.plugins.synths.novasynth.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.NativeAudioEngine
import com.example.plugins.synths.novasynth.NovaSynth
import com.example.ui.theme.LoopixTheme
import com.example.ui.theme.LocalTrackAccentColor

data class EnvStageConfig(
    var target: Float = 1f,
    var duration: Float = 0.5f,
    var curve: Int = 1,
    var tension: Float = 0.5f,
    var syncType: Int = 0
)

@Composable
fun AdvancedEnvelopeEditor(
    trackId: Int,
    envIndex: Int = 0,
    synth: NovaSynth,
    onHUDUpdate: (String) -> Unit
) {
    val activeAccent = LocalTrackAccentColor.current
    var mode by remember(envIndex) { mutableIntStateOf(0) } // 0=Legacy ADSR, 1=MSEG
    var loopMode by remember(envIndex) { mutableIntStateOf(0) }
    var triggerMode by remember(envIndex) { mutableIntStateOf(0) }
    
    val stages = remember(envIndex) { mutableStateListOf(
        EnvStageConfig(1f, 0.01f),
        EnvStageConfig(0.7f, 0.15f),
        EnvStageConfig(0.7f, 1.0f),
        EnvStageConfig(0f, 0.3f),
        EnvStageConfig(0f, 0.3f),
        EnvStageConfig(0f, 0.3f),
        EnvStageConfig(0f, 0.3f),
        EnvStageConfig(0f, 0.3f)
    ) }
    var sustainStage by remember(envIndex) { mutableIntStateOf(2) }
    var numStages by remember(envIndex) { mutableIntStateOf(4) }
    
    LaunchedEffect(mode, loopMode, triggerMode, sustainStage) {
        if (mode == 1) {
            NativeAudioEngine.setSynthMsegParam(trackId, envIndex, 0, 0, mode.toFloat())
            NativeAudioEngine.setSynthMsegParam(trackId, envIndex, 0, 1, loopMode.toFloat())
            NativeAudioEngine.setSynthMsegParam(trackId, envIndex, 0, 2, triggerMode.toFloat())
            NativeAudioEngine.setSynthMsegParam(trackId, envIndex, 0, 3, numStages.toFloat())
            NativeAudioEngine.setSynthMsegParam(trackId, envIndex, 0, 4, sustainStage.toFloat())
        } else {
            NativeAudioEngine.setSynthMsegParam(trackId, envIndex, 0, 0, 0f) // Back to legacy
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(if (envIndex == 0) "AMPLITUDE ENVELOPE" else if (envIndex == 1) "FILTER ENVELOPE" else "MOD ENVELOPE", color = activeAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { mode = if (mode == 0) 1 else 0 }, modifier = Modifier.height(24.dp), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp), colors = ButtonDefaults.buttonColors(containerColor = if (mode == 1) activeAccent.copy(alpha=0.2f) else Color.Transparent)) {
                    Text(if (mode == 0) "ADSR" else "MSEG", fontSize = 10.sp, color = if (mode == 1) activeAccent else LoopixTheme.colors.textSecondary)
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))

        if (mode == 0) {
            // Legacy interface (could just link back to the ADSR implementation or update stages via NativeAudioEngine classic calls)
            var a by remember(trackId, envIndex) { mutableStateOf(synth.getParameterValue(if(envIndex==0) "attack" else "filterAttack")) }
            var d by remember(trackId, envIndex) { mutableStateOf(synth.getParameterValue(if(envIndex==0) "decay" else "filterDecay")) }
            var s by remember(trackId, envIndex) { mutableStateOf(synth.getParameterValue(if(envIndex==0) "sustain" else "filterSustain")) }
            var r by remember(trackId, envIndex) { mutableStateOf(synth.getParameterValue(if(envIndex==0) "release" else "filterRelease")) }
            
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                RotaryKnob(value = a, onValueChange = { a = it; if(envIndex==0) NativeAudioEngine.setSynthAttack(trackId, it) }, valueRange = 0.005f..4f, label = "A", valueDisplay = String.format("%.2fs", a), accentColor = activeAccent, defaultValue = 0.01f, knobSize = 54.dp, onHUDUpdate = onHUDUpdate)
                RotaryKnob(value = d, onValueChange = { d = it; if(envIndex==0) NativeAudioEngine.setSynthDecay(trackId, it) }, valueRange = 0.01f..4f, label = "D", valueDisplay = String.format("%.2fs", d), accentColor = activeAccent, defaultValue = 0.15f, knobSize = 54.dp, onHUDUpdate = onHUDUpdate)
                RotaryKnob(value = s, onValueChange = { s = it; if(envIndex==0) NativeAudioEngine.setSynthSustain(trackId, it) }, valueRange = 0f..1f, label = "S", valueDisplay = String.format("%.2f", s), accentColor = activeAccent, defaultValue = 0.7f, knobSize = 54.dp, onHUDUpdate = onHUDUpdate)
                RotaryKnob(value = r, onValueChange = { r = it; if(envIndex==0) NativeAudioEngine.setSynthRelease(trackId, it) }, valueRange = 0.01f..5f, label = "R", valueDisplay = String.format("%.2fs", r), accentColor = activeAccent, defaultValue = 0.3f, knobSize = 54.dp, onHUDUpdate = onHUDUpdate)
            }
        } else {
            // MSEG Editor
            var selectedPoint by remember { mutableIntStateOf(-1) }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(100.dp)
                    .border(1.dp, LoopixTheme.colors.border, RoundedCornerShape(6.dp))
                    .background(LoopixTheme.colors.background, RoundedCornerShape(6.dp))
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                val h = size.height.toFloat()
                                val w = size.width.toFloat()
                                var currX = 4f
                                var closestDist = Float.MAX_VALUE
                                var closestIdx = -1
                                
                                stages.take(numStages).forEachIndexed { i, stage ->
                                    val dx = (stage.duration / 3f) * w * 0.25f
                                    val dy = h - 4f - (stage.target * (h - 8f))
                                    currX += dx.coerceIn(0f, w)
                                    val dist = (Offset(currX.coerceIn(4f, w - 4f), dy) - offset).getDistance()
                                    if (dist < 40f && dist < closestDist) {
                                        closestDist = dist
                                        closestIdx = i
                                    }
                                }
                                selectedPoint = closestIdx
                            },
                            onDrag = { change, dragAmount -> 
                                if (selectedPoint >= 0 && selectedPoint < numStages) {
                                    val h = size.height.toFloat()
                                    val w = size.width.toFloat()
                                    val st = stages[selectedPoint]
                                    st.target = (st.target - dragAmount.y / h).coerceIn(0f, 1f)
                                    st.duration = (st.duration + dragAmount.x / w * 2f).coerceIn(0.01f, 5f)
                                    stages[selectedPoint] = st.copy() // Trigger recomposition
                                    NativeAudioEngine.setSynthMsegParam(trackId, envIndex, selectedPoint, 8, st.target)
                                    NativeAudioEngine.setSynthMsegParam(trackId, envIndex, selectedPoint, 9, st.duration)
                                }
                            }
                        )
                    }
            ) {
                val h = size.height
                val w = size.width
                val path = Path()
                
                var currX = 4f
                var currY = h - 4f
                path.moveTo(currX, currY)
                
                stages.take(numStages).forEachIndexed { i, stage ->
                    val dx = (stage.duration / 3f) * w * 0.25f // Scaling somewhat
                    val dy = h - 4f - (stage.target * (h - 8f))
                    currX += dx.coerceIn(0f, w)
                    currY = dy
                    path.lineTo(currX.coerceIn(4f, w - 4f), currY)
                    
                    drawCircle(if (i == selectedPoint) activeAccent else activeAccent.copy(alpha=0.5f), radius=6.dp.toPx(), center=Offset(currX.coerceIn(4f, w-4f), currY))
                }
                drawPath(path, color = activeAccent, style = Stroke(width = 2.dp.toPx()))
            }
            
            Spacer(modifier = Modifier.height(10.dp))
            
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Button(onClick = { loopMode = (loopMode + 1) % 3 }, modifier = Modifier.height(24.dp), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp), colors = ButtonDefaults.buttonColors(containerColor = if (loopMode > 0) activeAccent.copy(alpha=0.2f) else Color.Transparent)) {
                    Text(when(loopMode) { 0 -> "No Loop"; 1 -> "Fwd Loop"; else -> "PingPong" }, fontSize = 10.sp, color = activeAccent)
                }
                Button(onClick = { if (numStages < 8) { 
                    numStages++
                    NativeAudioEngine.setSynthMsegParam(trackId, envIndex, 0, 3, numStages.toFloat()) 
                } }, modifier = Modifier.height(24.dp), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp), colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent)) {
                    Text("+ Point", fontSize = 10.sp, color = activeAccent)
                }
            }
        }
    }
}
