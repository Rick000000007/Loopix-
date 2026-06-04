package com.example.plugins.synths.sampler.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.plugins.synths.sampler.SamplerStateMap
import com.example.plugins.synths.sampler.SamplerState
import com.example.ui.DawKnob
import com.example.ui.KnobSize
import com.example.ui.theme.LoopixTheme

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import androidx.compose.ui.platform.LocalContext

@Composable
fun SamplerUI(
    trackId: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val state = remember(trackId) { SamplerStateMap.getOrCreateSampler(trackId) }
    
    val undoManager = com.example.utils.LocalUndoManager.current
    var pendingSamplerState by remember { mutableStateOf<Map<String, Float>?>(null) }
    
    val undoController = remember(undoManager, state) {
        object : com.example.ui.DragUndoController {
            override fun onDragStart() {
                if (pendingSamplerState == null) {
                    pendingSamplerState = state.parameters.mapValues { it.value.value }
                }
            }
            override fun onDragEnd() {
                val oldState = pendingSamplerState
                if (oldState != null) {
                    val newState = state.parameters.mapValues { it.value.value }
                    undoManager?.execute(com.example.utils.ActionCommand(
                        redoAction = { 
                            newState.forEach { (k, v) -> state.setParameterValue(k, v) }
                        },
                        undoAction = { 
                            oldState.forEach { (k, v) -> state.setParameterValue(k, v) }
                        }
                    ))
                    pendingSamplerState = null
                }
            }
        }
    }

    var selectedPage by remember { mutableStateOf(0) }
    val pages = listOf("SAMPLE", "FILTER", "ENV", "LFO & MOD", "FX", "PERF")

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            try {
                val inputStream = context.contentResolver.openInputStream(uri)
                val tempFile = File(context.cacheDir, "imported_sample_${System.currentTimeMillis()}.wav")
                val outputStream = FileOutputStream(tempFile)
                inputStream?.copyTo(outputStream)
                inputStream?.close()
                outputStream.close()
                val absolutePath = tempFile.absolutePath
                
                // Keep it in persistent if we want to save projects, so move it to persistent dir
                val persistentFile = File(context.filesDir, tempFile.name)
                tempFile.copyTo(persistentFile, overwrite = true)
                
                state.loadSample(persistentFile.absolutePath, context)
                state.samplePath = persistentFile.absolutePath
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(com.example.ui.LocalDragUndoController provides undoController) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(LoopixTheme.colors.background)
        ) {
            val activeAccent = com.example.ui.theme.LocalTrackAccentColor.current

            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(LoopixTheme.colors.surfaceHeader)
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "SAMPLIX HD", 
                    color = activeAccent, 
                    fontSize = 16.sp, 
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp
                )
                
                Button(
                    onClick = { 
                        launcher.launch("audio/x-wav")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = activeAccent),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text("LOAD WAV", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().weight(1f)
            ) {
                // Left Navigation Sidebar
                Column(
                    modifier = Modifier
                        .width(56.dp)
                        .fillMaxHeight()
                        .background(LoopixTheme.colors.surfaceHeader)
                        .border(1.dp, LoopixTheme.colors.border)
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pages.forEachIndexed { idx, name ->
                            val active = selectedPage == idx
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .padding(horizontal = 4.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (active) activeAccent.copy(alpha = 0.15f) else Color.Transparent)
                                    .border(1.dp, if (active) activeAccent else Color.Transparent, RoundedCornerShape(4.dp))
                                    .clickable { selectedPage = idx },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(name, color = if (active) activeAccent else LoopixTheme.colors.textSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Active page box 
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(LoopixTheme.colors.surface)
                ) {
                    when (selectedPage) {
                        0 -> SamplePage(state, activeAccent)
                        1 -> FilterPage(state, activeAccent)
                        2 -> EnvelopesPage(state, activeAccent)
                        3 -> LfoModPage(state, activeAccent)
                        4 -> FxPage(state, activeAccent)
                        5 -> PerformancePage(state, activeAccent)
                    }
                }
            }
        }
    }
}

@Composable
fun SamplePage(state: SamplerState, accentColor: Color) {
    Column(
        modifier = Modifier.fillMaxSize().padding(8.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Waveform
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(LoopixTheme.colors.panelBackground)
                .border(1.dp, LoopixTheme.colors.border, RoundedCornerShape(8.dp))
        ) {
            val waveform = state.cachedWaveform
            if (waveform != null) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val width = size.width
                    val height = size.height
                    val centerY = height / 2f
                    
                    val points = waveform.size
                    for (i in 0 until points) {
                        val x = (i.toFloat() / points) * width
                        val peak = waveform[i] * centerY
                        drawLine(
                            color = accentColor,
                            start = Offset(x, centerY - peak),
                            end = Offset(x, centerY + peak),
                            strokeWidth = 2f
                        )
                    }
                }
            } else {
                Text("NO SAMPLE LOADED", color = Color.Gray, modifier = Modifier.align(Alignment.Center), fontSize = 12.sp)
            }
        }
        
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f).background(LoopixTheme.colors.panelBackground, RoundedCornerShape(8.dp)).border(1.dp, LoopixTheme.colors.border, RoundedCornerShape(8.dp)).padding(8.dp)
            ) {
                Text("PITCH & TUNE", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                    SamplixKnob(state, "root_key", "Root Key", isBipolar = true)
                    SamplixKnob(state, "tune", "Tune", isBipolar = true)
                    SamplixKnob(state, "fine_tune", "Fine", isBipolar = true)
                    SamplixKnob(state, "gain", "Gain")
                }
            }
            
            Column(
                modifier = Modifier.weight(1f).background(LoopixTheme.colors.panelBackground, RoundedCornerShape(8.dp)).border(1.dp, LoopixTheme.colors.border, RoundedCornerShape(8.dp)).padding(8.dp)
            ) {
                Text("MARKERS", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                    SamplixKnob(state, "start_pos", "Start")
                    SamplixKnob(state, "end_pos", "End")
                    SamplixKnob(state, "loop_start", "Loop Start")
                    SamplixKnob(state, "loop_end", "Loop End")
                }
            }
        }
    }
}

@Composable
fun FilterPage(state: SamplerState, accentColor: Color) {
    Column(
        modifier = Modifier.fillMaxSize().padding(8.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().background(LoopixTheme.colors.panelBackground, RoundedCornerShape(8.dp)).border(1.dp, LoopixTheme.colors.border, RoundedCornerShape(8.dp)).padding(8.dp)
        ) {
            Text("MAIN FILTER", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(16.dp))
            var fType by remember { mutableStateOf(state.getParameterValue("filter_type")) }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                listOf("LP", "HP", "BP", "NOTCH").forEachIndexed { i, type ->
                    val sel = fType == i.toFloat()
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (sel) accentColor.copy(alpha=0.3f) else Color.Transparent)
                            .border(1.dp, if (sel) accentColor else Color.DarkGray, RoundedCornerShape(4.dp))
                            .clickable { state.setParameterValue("filter_type", i.toFloat()); fType = i.toFloat() }
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Text(type, color = if (sel) Color.White else Color.Gray, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                SamplixKnob(state, "cutoff", "Cutoff", isHz = true)
                SamplixKnob(state, "resonance", "Res")
                SamplixKnob(state, "key_tk", "Key Trk")
                SamplixKnob(state, "vel_tk", "Vel Trk")
            }
        }
    }
}

@Composable
fun EnvelopesPage(state: SamplerState, accentColor: Color) {
    Row(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight().background(LoopixTheme.colors.panelBackground, RoundedCornerShape(8.dp)).border(1.dp, LoopixTheme.colors.border, RoundedCornerShape(8.dp)).padding(8.dp)
        ) {
            Text("FILTER ENVELOPE", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                SamplixKnob(state, "f_attack", "Attack")
                SamplixKnob(state, "f_decay", "Decay")
                SamplixKnob(state, "f_sustain", "Sustain")
                SamplixKnob(state, "f_release", "Release")
                SamplixKnob(state, "f_env_amt", "Amount", isBipolar = true)
            }
        }
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight().background(LoopixTheme.colors.panelBackground, RoundedCornerShape(8.dp)).border(1.dp, LoopixTheme.colors.border, RoundedCornerShape(8.dp)).padding(8.dp)
        ) {
            Text("PITCH ENVELOPE", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                SamplixKnob(state, "p_attack", "Attack")
                SamplixKnob(state, "p_decay", "Decay")
                SamplixKnob(state, "p_sustain", "Sustain")
                SamplixKnob(state, "p_release", "Release")
                SamplixKnob(state, "p_env_amt", "Amount", isBipolar = true)
            }
        }
    }
}

@Composable
fun LfoModPage(state: SamplerState, accentColor: Color) {
    Row(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight().background(LoopixTheme.colors.panelBackground, RoundedCornerShape(8.dp)).border(1.dp, LoopixTheme.colors.border, RoundedCornerShape(8.dp)).padding(8.dp)
        ) {
            Text("LFO 1", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                SamplixKnob(state, "lfo_rate", "Rate", isHz = true)
                SamplixKnob(state, "lfo_depth", "Depth")
                SamplixKnob(state, "lfo_fade", "Fade")
                SamplixKnob(state, "lfo_phase", "Phase")
            }
        }
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight().background(LoopixTheme.colors.panelBackground, RoundedCornerShape(8.dp)).border(1.dp, LoopixTheme.colors.border, RoundedCornerShape(8.dp)).padding(8.dp)
        ) {
            Text("MOD MATRIX", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            Text("Routing implemented in backend natively.", color = Color.Gray, fontSize = 12.sp)
        }
    }
}

@Composable
fun FxPage(state: SamplerState, accentColor: Color) {
    Column(
        modifier = Modifier.fillMaxSize().padding(8.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FxBox("DISTORTION", Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth().padding(top=16.dp)) {
                    SamplixKnob(state, "fx_dist_mix", "Mix")
                    SamplixKnob(state, "fx_dist_drive", "Drive")
                }
            }
            FxBox("DELAY", Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth().padding(top=16.dp)) {
                    SamplixKnob(state, "fx_delay_mix", "Mix")
                    SamplixKnob(state, "fx_delay_time", "Time")
                    SamplixKnob(state, "fx_delay_fback", "Feedback")
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FxBox("FILTER FX", Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth().padding(top=16.dp)) {
                    SamplixKnob(state, "fx_filter_mix", "Mix")
                }
            }
            FxBox("REVERB", Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth().padding(top=16.dp)) {
                    SamplixKnob(state, "fx_reverb_mix", "Mix")
                    SamplixKnob(state, "fx_reverb_size", "Size")
                }
            }
        }
    }
}

@Composable
fun FxBox(name: String, modifier: Modifier, content: @Composable () -> Unit) {
    Column(
        modifier = modifier.background(LoopixTheme.colors.panelBackground, RoundedCornerShape(8.dp)).border(1.dp, LoopixTheme.colors.border, RoundedCornerShape(8.dp)).padding(8.dp)
    ) {
        Text(name, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable
fun PerformancePage(state: SamplerState, accentColor: Color) {
    Column(
        modifier = Modifier.fillMaxSize().padding(8.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().background(LoopixTheme.colors.panelBackground, RoundedCornerShape(8.dp)).border(1.dp, LoopixTheme.colors.border, RoundedCornerShape(8.dp)).padding(8.dp)
        ) {
            Text("GLOBAL SETTINGS", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                SamplixKnob(state, "polyphony", "Polyphony")
                SamplixKnob(state, "mono", "Mono")
                SamplixKnob(state, "legato", "Legato")
                SamplixKnob(state, "portamento", "Portamento")
                SamplixKnob(state, "glide_time", "Glide")
                SamplixKnob(state, "vel_curve", "Vel Curve")
            }
        }
    }
}

@Composable
fun SamplixKnob(
    state: SamplerState,
    paramId: String,
    label: String,
    isHz: Boolean = false,
    isBipolar: Boolean = false
) {
    val param = state.parameters[paramId] ?: return
    var currentValue by remember { mutableStateOf(param.value) }
    
    val displayValue = if (param.isInt) {
        currentValue.toInt().toString()
    } else if (isHz) {
        String.format("%.1f Hz", currentValue)
    } else {
        String.format("%.2f", currentValue)
    }

    DawKnob(
        value = currentValue,
        onValueChange = { 
            currentValue = it
            state.setParameterValue(paramId, it) 
        },
        valueRange = param.minVal..param.maxVal,
        label = label,
        valueDisplay = displayValue,
        knobSize = KnobSize.Medium,
        accentColor = com.example.ui.theme.LocalTrackAccentColor.current,
        defaultValue = param.defaultVal,
        isBipolar = isBipolar
    )
}
