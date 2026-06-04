package com.example.plugins.synths.novasynth.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.SynthStateMap
import com.example.plugins.synths.novasynth.NovaSynth
import com.example.plugins.synths.novasynth.presets.SynthPreset
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun getRealtimeModulationForDest(synth: NovaSynth, visualState: FloatArray?, destId: Int): Float {
    if (visualState == null || visualState.size < 9) return 0f
    
    var offset = 0f
    
    val lfo1Amount = synth.modMatrix.getAmountFor(com.example.plugins.synths.novasynth.modulation.ModMatrix.SRC_LFO, destId)
    if (lfo1Amount != 0f) {
        offset += lfo1Amount * visualState[7]
    }
    
    val lfo2Amount = synth.modMatrix.getAmountFor(com.example.plugins.synths.novasynth.modulation.ModMatrix.SRC_LFO2, destId)
    if (lfo2Amount != 0f) {
        offset += lfo2Amount * visualState[8]
    }
    
    val lfo3Amount = synth.modMatrix.getAmountFor(com.example.plugins.synths.novasynth.modulation.ModMatrix.SRC_LFO3, destId)
    if (lfo3Amount != 0f && visualState.size > 9) {
        offset += lfo3Amount * visualState[9]
    }
    
    val lfo4Amount = synth.modMatrix.getAmountFor(com.example.plugins.synths.novasynth.modulation.ModMatrix.SRC_LFO4, destId)
    if (lfo4Amount != 0f && visualState.size > 10) {
        offset += lfo4Amount * visualState[10]
    }
    
    return offset
}

@Composable
fun NovaSynthUI(
    trackId: Int,
    modifier: Modifier = Modifier,
    onToggleKeyboard: (() -> Unit)? = null,
    isKeyboardVisible: Boolean = false
) {
    val synth = remember(trackId) { SynthStateMap.getOrCreateSynth(trackId).apply { this.trackId = trackId } }
    val undoManager = com.example.utils.LocalUndoManager.current
    var pendingSynthState by remember { mutableStateOf<Map<String, Float>?>(null) }
    
    val undoController = remember(undoManager, synth) {
        object : com.example.ui.DragUndoController {
            override fun onDragStart() {
                if (pendingSynthState == null) {
                    pendingSynthState = synth.parameters.mapValues { it.value.value }
                }
            }
            override fun onDragEnd() {
                val oldState = pendingSynthState
                if (oldState != null) {
                    val newState = synth.parameters.mapValues { it.value.value }
                    undoManager?.execute(com.example.utils.ActionCommand(
                        redoAction = { 
                            newState.forEach { (k, v) -> synth.parameters[k]?.value = v }
                            com.example.audio.NativeAudioEngine.syncSynthToNative(trackId, synth)
                        },
                        undoAction = { 
                            oldState.forEach { (k, v) -> synth.parameters[k]?.value = v }
                            com.example.audio.NativeAudioEngine.syncSynthToNative(trackId, synth)
                        }
                    ))
                    pendingSynthState = null
                }
            }
        }
    }

    var selectedPage by remember { mutableStateOf(0) }
    val pages = listOf("OSCILLATORS", "FILTER", "ENV & LFO", "STUDIO FX", "MOD MATRIX", "MACROS", "PRESETS")

    var activeParamHUD by remember { mutableStateOf<String?>(null) }
    var visualState by remember { mutableStateOf<FloatArray?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            val state = com.example.audio.NativeAudioEngine.getSynthVisualState(trackId)
            if (state != null) {
                visualState = state
            }
            kotlinx.coroutines.delay(66) // ~15fps
        }
    }

    LaunchedEffect(activeParamHUD) {
        if (activeParamHUD != null) {
            kotlinx.coroutines.delay(1500)
            activeParamHUD = null
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(com.example.ui.LocalDragUndoController provides undoController) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(com.example.ui.theme.LoopixTheme.colors.background)
        ) {
            val activeAccent = com.example.ui.theme.LocalTrackAccentColor.current

        // OLED parameter value HUD panel
        if (activeParamHUD != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
                    .background(com.example.ui.theme.LoopixTheme.colors.surfaceHeader)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = activeParamHUD ?: "",
                        color = activeAccent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.5.sp
                    )
                    Text(
                        text = "LIVE",
                        color = activeAccent,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    )
                }
            }
        }

        // Professional Visualization System - Fixed at top
        val currentVis = visualState
        if (currentVis != null) {
            MasterVisualizerUI(visualState = currentVis, accentColor = activeAccent)
            Spacer(modifier = Modifier.height(2.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            // Left Navigation Sidebar
            Column(
                modifier = Modifier
                    .width(48.dp)
                    .fillMaxHeight()
                    .background(com.example.ui.theme.LoopixTheme.colors.surfaceHeader)
                    .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border)
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Make icons or rotative text for the pages
                    val shortNames = listOf("OSC", "FLT", "ENV", "FX", "MOD", "MAC", "PRE")
                    pages.forEachIndexed { idx, name ->
                        val active = selectedPage == idx
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .padding(horizontal = 4.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    if (active) activeAccent.copy(alpha = 0.15f)
                                    else Color.Transparent
                                )
                                .border(
                                    1.dp,
                                    if (active) activeAccent else Color.Transparent,
                                    RoundedCornerShape(4.dp)
                                )
                                .clickable { selectedPage = idx },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = shortNames.getOrElse(idx) { name.take(3) },
                                color = if (active) activeAccent else com.example.ui.theme.LoopixTheme.colors.textSecondary,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp
                            )
                        }
                    }
                }
                
                // Keyboard Button
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .padding(horizontal = 4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (isKeyboardVisible) activeAccent.copy(alpha = 0.2f) else Color.Transparent)
                        .clickable { onToggleKeyboard?.invoke() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("KEY", color = if (isKeyboardVisible) activeAccent else com.example.ui.theme.LoopixTheme.colors.textPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Active page box 
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(com.example.ui.theme.LoopixTheme.colors.surface)
            ) {
                val hudCallback: (String) -> Unit = { activeParamHUD = it }
                when (selectedPage) {
                    0 -> OscillatorsPage(trackId, synth, visualState, onHUDUpdate = hudCallback)
                    1 -> FilterPage(trackId, synth, visualState, onHUDUpdate = hudCallback)
                    2 -> EnvLfoPage(trackId, synth, visualState, onHUDUpdate = hudCallback)
                    3 -> StudioFxPage(trackId, synth, visualState, onHUDUpdate = hudCallback)
                    4 -> ModMatrixPage(trackId, synth, visualState)
                    5 -> MacrosPage(trackId, synth, visualState, onHUDUpdate = hudCallback)
                    6 -> PresetsPage(trackId, synth, onHUDUpdate = hudCallback)
                }
            }
        }
    }
    }
}

@Composable
fun RotaryKnob(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    label: String,
    valueDisplay: String,
    modifier: Modifier = Modifier,
    accentColor: Color = Color(0xFF6C5CE7),
    defaultValue: Float = valueRange.start,
    isBipolar: Boolean = false,
    modulationValue: Float = 0f,
    realtimeModOffset: Float = 0f,
    modulationColor: Color = Color(0xFF528D2B),
    knobSize: androidx.compose.ui.unit.Dp = 44.dp,
    onHUDUpdate: ((String) -> Unit)? = null
) {
    val resolvedAccent = if (accentColor == Color(0xFF6C5CE7)) {
        com.example.ui.theme.LocalTrackAccentColor.current
    } else {
        com.example.ui.theme.TrackAccentManager.harmonizeTrackColor(accentColor)
    }

    val standardSize = if (knobSize >= 60.dp) {
        com.example.ui.KnobSize.Large
    } else if (knobSize >= 44.dp) {
        com.example.ui.KnobSize.Medium
    } else {
        com.example.ui.KnobSize.Small
    }

    com.example.ui.DawKnob(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        label = label,
        valueDisplay = valueDisplay,
        knobSize = standardSize,
        accentColor = resolvedAccent,
        defaultValue = defaultValue,
        isBipolar = isBipolar,
        modulationValue = modulationValue,
        realtimeModOffset = realtimeModOffset,
        modulationColor = modulationColor,
        onHUDUpdate = onHUDUpdate
        // DO NOT pass modifier here so DawKnob establishes its optimal constraints
    )
}

@Composable
fun WaveformSelector(
    selected: Int,
    accentColor: Color,
    onSelect: (Int) -> Unit
) {
    val waveforms = listOf("SINE", "SAW", "SQUARE", "TRI", "NOISE", "WT", "UNI")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(32.dp)
            .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(6.dp))
            .background(com.example.ui.theme.LoopixTheme.colors.surfaceHeader, RoundedCornerShape(6.dp))
            .clip(RoundedCornerShape(6.dp))
    ) {
        waveforms.forEachIndexed { idx, name ->
            val isSel = selected == idx
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(if (isSel) com.example.ui.theme.LocalTrackAccentColor.current.copy(alpha = 0.2f) else Color.Transparent)
                    .clickable { onSelect(idx) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Canvas(modifier = Modifier.size(20.dp, 10.dp)) {
                    val w = size.width
                    val h = size.height
                    val midY = h / 2f
                    val path = Path()
                    path.moveTo(0f, midY)

                    when (idx) {
                        0 -> {
                            for (x in 0..w.toInt()) {
                                val t = x.toFloat() / w
                                val y = midY + kotlin.math.sin(t * kotlin.math.PI * 2f).toFloat() * (midY * 0.7f)
                                path.lineTo(x.toFloat(), y)
                            }
                        }
                        1 -> {
                            path.moveTo(0f, h)
                            path.lineTo(w, 0f)
                        }
                        2 -> {
                            path.moveTo(0f, 0f)
                            path.lineTo(w / 2f, 0f)
                            path.lineTo(w / 2f, h)
                            path.lineTo(w, h)
                        }
                        3 -> {
                            path.moveTo(0f, midY)
                            path.lineTo(w * 0.25f, 0f)
                            path.lineTo(w * 0.75f, h)
                            path.lineTo(w, midY)
                        }
                        4 -> {
                            for (x in 0..w.toInt() step 2) {
                                val y = midY + (Math.random() * h - midY).toFloat() * 0.7f
                                path.lineTo(x.toFloat(), y)
                            }
                        }
                    }

                    drawPath(path, color = if (isSel) accentColor else Color.White.copy(alpha = 0.4f), style = Stroke(width = 1.5.dp.toPx()))
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(name, color = if (isSel) Color.White else Color.Gray, fontSize = 7.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun OscillatorsPage(
    trackId: Int, 
    synth: NovaSynth,
    visualState: FloatArray?,
    onHUDUpdate: (String) -> Unit
) {
    val activeAccent = com.example.ui.theme.LocalTrackAccentColor.current
    var oscAWave = synth.getParameterValue("osc_a_wave")
    var oscBWave = synth.getParameterValue("osc_b_wave")
    var oscAVol = synth.getParameterValue("osc_a_vol")
    var oscBVol = synth.getParameterValue("osc_b_vol")
    var oscADetune = synth.getParameterValue("osc_a_detune")
    var oscBDetune = synth.getParameterValue("osc_b_detune")

    var oscAWtIdx = synth.getParameterValue("osc_a_wt_idx")
    var oscAWtPos = synth.getParameterValue("osc_a_wt_pos")
    var oscAWtMorph = synth.getParameterValue("osc_a_wt_morph")
    var oscAWarpType = synth.getParameterValue("osc_a_warp_type")
    var oscAWarp = synth.getParameterValue("osc_a_warp")

    var oscBWtIdx = synth.getParameterValue("osc_b_wt_idx")
    var oscBWtPos = synth.getParameterValue("osc_b_wt_pos")
    var oscBWtMorph = synth.getParameterValue("osc_b_wt_morph")
    var oscBWarpType = synth.getParameterValue("osc_b_warp_type")
    var oscBWarp = synth.getParameterValue("osc_b_warp")

    var subMix = synth.getParameterValue("sub_mix")
    var subWave = synth.getParameterValue("sub_wave")
    var subOctave = synth.getParameterValue("sub_octave")

    var noiseMix = synth.getParameterValue("noise_mix")
    var noiseType = synth.getParameterValue("noise_type")
    var noiseTone = synth.getParameterValue("noise_tone")
    var noiseStereo = synth.getParameterValue("noise_stereo")

    val oscAModVol = getRealtimeModulationForDest(synth, visualState, com.example.plugins.synths.novasynth.modulation.ModMatrix.DST_OSC_A_LEVEL)
    val oscBModVol = getRealtimeModulationForDest(synth, visualState, com.example.plugins.synths.novasynth.modulation.ModMatrix.DST_OSC_B_LEVEL)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth > 650.dp
        
        if (isWide) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // OSC A Box
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .background(com.example.ui.theme.LoopixTheme.colors.panelBackground, RoundedCornerShape(8.dp))
                            .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(8.dp))
                            .padding(6.dp)
                    ) {
                        val onOscAWaveChange = { it: Int ->
                            oscAWave = it.toFloat()
                            synth.parameters["osc_a_wave"]?.value = it.toFloat()
                            com.example.audio.NativeAudioEngine.setSynthWaveform(trackId, it)
                            val waves = listOf("SINE", "SAW", "SQUARE", "TRI", "NOISE", "WT", "UNI")
                            onHUDUpdate("OSC A WAVEFORM: ${waves.getOrNull(it) ?: ""}")
                        }
                        if (oscAWave == 5f) {
                            WavetableModule(
                                title = "OSCILLATOR A (WAVETABLE)", waveSelected = oscAWave.toInt(),
                                accentColor = activeAccent, onWaveChange = onOscAWaveChange,
                                volValue = oscAVol, onVolChange = { oscAVol = it; synth.parameters["osc_a_vol"]?.value = it; com.example.audio.NativeAudioEngine.setSynthOscAMix(trackId, it) },
                                detuneValue = oscADetune, onDetuneChange = { oscADetune = it; synth.parameters["osc_a_detune"]?.value = it; com.example.audio.NativeAudioEngine.setSynthOscADetune(trackId, it) },
                                detuneLabel = "DETUNE", bipolarDetune = true, defaultDetune = 0f,
                                volModValue = oscAModVol,
                                wtIndex = oscAWtIdx.toInt(),
                                onWtIndexChange = { oscAWtIdx = it.toFloat(); synth.parameters["osc_a_wt_idx"]?.value = it.toFloat(); com.example.audio.NativeAudioEngine.setSynthOscAWavetable(trackId, it) },
                                wtPos = oscAWtPos,
                                onWtPosChange = { oscAWtPos = it; synth.parameters["osc_a_wt_pos"]?.value = it; com.example.audio.NativeAudioEngine.setSynthOscAWtPos(trackId, it) },
                                wtPosMod = 0f,
                                wtMorph = oscAWtMorph,
                                onWtMorphChange = { oscAWtMorph = it; synth.parameters["osc_a_wt_morph"]?.value = it; com.example.audio.NativeAudioEngine.setSynthOscAWtMorph(trackId, it) },
                                wtMorphMod = 0f,
                                wtWarpType = oscAWarpType.toInt(),
                                onWtWarpTypeChange = { oscAWarpType = it.toFloat(); synth.parameters["osc_a_warp_type"]?.value = it.toFloat(); com.example.audio.NativeAudioEngine.setSynthOscAWarpType(trackId, it) },
                                wtWarpAmt = oscAWarp,
                                onWtWarpAmtChange = { oscAWarp = it; synth.parameters["osc_a_warp"]?.value = it; com.example.audio.NativeAudioEngine.setSynthOscAWarp(trackId, it) },
                                wtWarpMod = 0f,
                                onHUDUpdate = onHUDUpdate
                            )
                        } else {
                            OscillatorModule(
                                title = "OSCILLATOR A (PRIMARY)",
                                waveSelected = oscAWave.toInt(),
                                accentColor = activeAccent,
                                onWaveChange = onOscAWaveChange,
                                volValue = oscAVol,
                                onVolChange = {
                                    oscAVol = it
                                    synth.parameters["osc_a_vol"]?.value = it
                                    com.example.audio.NativeAudioEngine.setSynthOscAMix(trackId, it)
                                },
                                detuneValue = oscADetune,
                                onDetuneChange = {
                                    oscADetune = it
                                    synth.parameters["osc_a_detune"]?.value = it
                                    com.example.audio.NativeAudioEngine.setSynthOscADetune(trackId, it)
                                },
                                detuneLabel = "DETUNE",
                                bipolarDetune = true,
                                defaultDetune = 0f,
                                onHUDUpdate = onHUDUpdate
                            )
                        }
                    }

                    // OSC B Box
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .background(com.example.ui.theme.LoopixTheme.colors.panelBackground, RoundedCornerShape(8.dp))
                            .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(8.dp))
                            .padding(6.dp)
                    ) {
                        val onOscBWaveChange = { it: Int ->
                            oscBWave = it.toFloat()
                            synth.parameters["osc_b_wave"]?.value = it.toFloat()
                            com.example.audio.NativeAudioEngine.setSynthOscBWaveform(trackId, it)
                            val waves = listOf("SINE", "SAW", "SQUARE", "TRI", "NOISE", "WT", "UNI")
                            onHUDUpdate("OSC B WAVEFORM: ${waves.getOrNull(it) ?: ""}")
                        }
                        if (oscBWave == 5f) {
                            WavetableModule(
                                title = "OSCILLATOR B (WAVETABLE)", waveSelected = oscBWave.toInt(),
                                accentColor = activeAccent, onWaveChange = onOscBWaveChange,
                                volValue = oscBVol, onVolChange = { oscBVol = it; synth.parameters["osc_b_vol"]?.value = it; com.example.audio.NativeAudioEngine.setSynthOscBMix(trackId, it) },
                                detuneValue = oscBDetune, onDetuneChange = { oscBDetune = it; synth.parameters["osc_b_detune"]?.value = it; com.example.audio.NativeAudioEngine.setSynthOscBDetune(trackId, it) },
                                detuneLabel = "DETUNE", bipolarDetune = true, defaultDetune = 0f,
                                volModValue = oscBModVol,
                                wtIndex = oscBWtIdx.toInt(),
                                onWtIndexChange = { oscBWtIdx = it.toFloat(); synth.parameters["osc_b_wt_idx"]?.value = it.toFloat(); com.example.audio.NativeAudioEngine.setSynthOscBWavetable(trackId, it) },
                                wtPos = oscBWtPos,
                                onWtPosChange = { oscBWtPos = it; synth.parameters["osc_b_wt_pos"]?.value = it; com.example.audio.NativeAudioEngine.setSynthOscBWtPos(trackId, it) },
                                wtPosMod = 0f,
                                wtMorph = oscBWtMorph,
                                onWtMorphChange = { oscBWtMorph = it; synth.parameters["osc_b_wt_morph"]?.value = it; com.example.audio.NativeAudioEngine.setSynthOscBWtMorph(trackId, it) },
                                wtMorphMod = 0f,
                                wtWarpType = oscBWarpType.toInt(),
                                onWtWarpTypeChange = { oscBWarpType = it.toFloat(); synth.parameters["osc_b_warp_type"]?.value = it.toFloat(); com.example.audio.NativeAudioEngine.setSynthOscBWarpType(trackId, it) },
                                wtWarpAmt = oscBWarp,
                                onWtWarpAmtChange = { oscBWarp = it; synth.parameters["osc_b_warp"]?.value = it; com.example.audio.NativeAudioEngine.setSynthOscBWarp(trackId, it) },
                                wtWarpMod = 0f,
                                onHUDUpdate = onHUDUpdate
                            )
                        } else {
                            OscillatorModule(
                                title = "OSCILLATOR B (HARMONIC)",
                                waveSelected = oscBWave.toInt(),
                                accentColor = activeAccent,
                                onWaveChange = onOscBWaveChange,
                                volValue = oscBVol,
                                onVolChange = {
                                    oscBVol = it
                                    synth.parameters["osc_b_vol"]?.value = it
                                    com.example.audio.NativeAudioEngine.setSynthOscBMix(trackId, it)
                                },
                                detuneValue = oscBDetune,
                                onDetuneChange = {
                                    oscBDetune = it
                                    synth.parameters["osc_b_detune"]?.value = it
                                    com.example.audio.NativeAudioEngine.setSynthOscBDetune(trackId, it)
                                },
                                detuneLabel = "DETUNE",
                                bipolarDetune = true,
                                defaultDetune = 0f,
                                onHUDUpdate = onHUDUpdate
                            )
                        }
                    }
                }
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // SUB Box
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .background(com.example.ui.theme.LoopixTheme.colors.panelBackground, RoundedCornerShape(8.dp))
                            .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(8.dp))
                            .padding(6.dp)
                    ) {
                        SubOscillatorModule(
                            title = "SUB OSCILLATOR",
                            waveSelected = subWave.toInt(),
                            accentColor = activeAccent,
                            onWaveChange = {
                                subWave = it.toFloat()
                                synth.parameters["sub_wave"]?.value = it.toFloat()
                                com.example.audio.NativeAudioEngine.setSynthSubWaveform(trackId, it)
                                val waves = listOf("SINE", "TRI", "SQUARE", "PULSE")
                                onHUDUpdate("SUB WAVEFORM: ${waves.getOrNull(it) ?: ""}")
                            },
                            volValue = subMix,
                            onVolChange = {
                                subMix = it
                                synth.parameters["sub_mix"]?.value = it
                                com.example.audio.NativeAudioEngine.setSynthSubMix(trackId, it)
                            },
                            octaveValue = subOctave.toInt(),
                            onOctaveChange = {
                                subOctave = it.toFloat()
                                synth.parameters["sub_octave"]?.value = it.toFloat()
                                com.example.audio.NativeAudioEngine.setSynthSubOctave(trackId, it)
                                onHUDUpdate("SUB OCTAVE: -$it")
                            },
                            onHUDUpdate = onHUDUpdate
                        )
                    }

                    // NOISE Box
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .background(com.example.ui.theme.LoopixTheme.colors.panelBackground, RoundedCornerShape(8.dp))
                            .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(8.dp))
                            .padding(6.dp)
                    ) {
                        NoiseOscillatorModule(
                            title = "NOISE OSCILLATOR",
                            typeSelected = noiseType.toInt(),
                            accentColor = activeAccent,
                            onTypeChange = {
                                noiseType = it.toFloat()
                                synth.parameters["noise_type"]?.value = it.toFloat()
                                com.example.audio.NativeAudioEngine.setSynthNoiseType(trackId, it)
                                val types = listOf("WHITE", "PINK", "BROWN")
                                onHUDUpdate("NOISE TYPE: ${types.getOrNull(it) ?: ""}")
                            },
                            volValue = noiseMix,
                            onVolChange = {
                                noiseMix = it
                                synth.parameters["noise_mix"]?.value = it
                                com.example.audio.NativeAudioEngine.setSynthNoiseMix(trackId, it)
                            },
                            toneValue = noiseTone,
                            onToneChange = {
                                noiseTone = it
                                synth.parameters["noise_tone"]?.value = it
                                com.example.audio.NativeAudioEngine.setSynthNoiseTone(trackId, it)
                            },
                            stereoValue = noiseStereo,
                            onStereoChange = {
                                noiseStereo = it
                                synth.parameters["noise_stereo"]?.value = it
                                com.example.audio.NativeAudioEngine.setSynthNoiseStereo(trackId, it)
                            },
                            onHUDUpdate = onHUDUpdate
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // OSC A Box
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(com.example.ui.theme.LoopixTheme.colors.panelBackground, RoundedCornerShape(8.dp))
                        .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(8.dp))
                        .padding(6.dp)
                ) {
                    val onOscAWaveChange = { it: Int ->
                        oscAWave = it.toFloat()
                        synth.parameters["osc_a_wave"]?.value = it.toFloat()
                        com.example.audio.NativeAudioEngine.setSynthWaveform(trackId, it)
                        val waves = listOf("SINE", "SAW", "SQUARE", "TRI", "NOISE", "WT", "UNI")
                        onHUDUpdate("OSC A WAVEFORM: ${waves.getOrNull(it) ?: ""}")
                    }
                    if (oscAWave == 5f) {
                        WavetableModule(
                            title = "OSCILLATOR A (WAVETABLE)", waveSelected = oscAWave.toInt(),
                            accentColor = activeAccent, onWaveChange = onOscAWaveChange,
                            volValue = oscAVol, onVolChange = { oscAVol = it; synth.parameters["osc_a_vol"]?.value = it; com.example.audio.NativeAudioEngine.setSynthOscAMix(trackId, it) },
                            detuneValue = oscADetune, onDetuneChange = { oscADetune = it; synth.parameters["osc_a_detune"]?.value = it; com.example.audio.NativeAudioEngine.setSynthOscADetune(trackId, it) },
                            detuneLabel = "DETUNE", bipolarDetune = true, defaultDetune = 0f,
                            volModValue = oscAModVol,
                            wtIndex = oscAWtIdx.toInt(),
                            onWtIndexChange = { oscAWtIdx = it.toFloat(); synth.parameters["osc_a_wt_idx"]?.value = it.toFloat(); com.example.audio.NativeAudioEngine.setSynthOscAWavetable(trackId, it) },
                            wtPos = oscAWtPos,
                            onWtPosChange = { oscAWtPos = it; synth.parameters["osc_a_wt_pos"]?.value = it; com.example.audio.NativeAudioEngine.setSynthOscAWtPos(trackId, it) },
                            wtPosMod = 0f,
                            wtMorph = oscAWtMorph,
                            onWtMorphChange = { oscAWtMorph = it; synth.parameters["osc_a_wt_morph"]?.value = it; com.example.audio.NativeAudioEngine.setSynthOscAWtMorph(trackId, it) },
                            wtMorphMod = 0f,
                            wtWarpType = oscAWarpType.toInt(),
                            onWtWarpTypeChange = { oscAWarpType = it.toFloat(); synth.parameters["osc_a_warp_type"]?.value = it.toFloat(); com.example.audio.NativeAudioEngine.setSynthOscAWarpType(trackId, it) },
                            wtWarpAmt = oscAWarp,
                            onWtWarpAmtChange = { oscAWarp = it; synth.parameters["osc_a_warp"]?.value = it; com.example.audio.NativeAudioEngine.setSynthOscAWarp(trackId, it) },
                            wtWarpMod = 0f,
                            onHUDUpdate = onHUDUpdate
                        )
                    } else {
                        OscillatorModule(
                            title = "OSCILLATOR A (PRIMARY)",
                            waveSelected = oscAWave.toInt(),
                            accentColor = activeAccent,
                            onWaveChange = onOscAWaveChange,
                            volValue = oscAVol,
                            onVolChange = {
                                oscAVol = it
                                synth.parameters["osc_a_vol"]?.value = it
                                com.example.audio.NativeAudioEngine.setSynthOscAMix(trackId, it)
                            },
                            detuneValue = oscADetune,
                            onDetuneChange = {
                                oscADetune = it
                                synth.parameters["osc_a_detune"]?.value = it
                                com.example.audio.NativeAudioEngine.setSynthOscADetune(trackId, it)
                            },
                            detuneLabel = "DETUNE",
                            bipolarDetune = true,
                            defaultDetune = 0f,
                            volModValue = oscAModVol,
                            onHUDUpdate = onHUDUpdate
                        )
                    }
                }

                // OSC B Box
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(com.example.ui.theme.LoopixTheme.colors.panelBackground, RoundedCornerShape(8.dp))
                        .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(8.dp))
                        .padding(6.dp)
                ) {
                    val onOscBWaveChange = { it: Int ->
                        oscBWave = it.toFloat()
                        synth.parameters["osc_b_wave"]?.value = it.toFloat()
                        com.example.audio.NativeAudioEngine.setSynthOscBWaveform(trackId, it)
                        val waves = listOf("SINE", "SAW", "SQUARE", "TRI", "NOISE", "WT", "UNI")
                        onHUDUpdate("OSC B WAVEFORM: ${waves.getOrNull(it) ?: ""}")
                    }
                    if (oscBWave == 5f) {
                        WavetableModule(
                            title = "OSCILLATOR B (WAVETABLE)", waveSelected = oscBWave.toInt(),
                            accentColor = activeAccent, onWaveChange = onOscBWaveChange,
                            volValue = oscBVol, onVolChange = { oscBVol = it; synth.parameters["osc_b_vol"]?.value = it; com.example.audio.NativeAudioEngine.setSynthOscBMix(trackId, it) },
                            detuneValue = oscBDetune, onDetuneChange = { oscBDetune = it; synth.parameters["osc_b_detune"]?.value = it; com.example.audio.NativeAudioEngine.setSynthOscBDetune(trackId, it) },
                            detuneLabel = "DETUNE", bipolarDetune = true, defaultDetune = 0f,
                            volModValue = oscBModVol,
                            wtIndex = oscBWtIdx.toInt(),
                            onWtIndexChange = { oscBWtIdx = it.toFloat(); synth.parameters["osc_b_wt_idx"]?.value = it.toFloat(); com.example.audio.NativeAudioEngine.setSynthOscBWavetable(trackId, it) },
                            wtPos = oscBWtPos,
                            onWtPosChange = { oscBWtPos = it; synth.parameters["osc_b_wt_pos"]?.value = it; com.example.audio.NativeAudioEngine.setSynthOscBWtPos(trackId, it) },
                            wtPosMod = 0f,
                            wtMorph = oscBWtMorph,
                            onWtMorphChange = { oscBWtMorph = it; synth.parameters["osc_b_wt_morph"]?.value = it; com.example.audio.NativeAudioEngine.setSynthOscBWtMorph(trackId, it) },
                            wtMorphMod = 0f,
                            wtWarpType = oscBWarpType.toInt(),
                            onWtWarpTypeChange = { oscBWarpType = it.toFloat(); synth.parameters["osc_b_warp_type"]?.value = it.toFloat(); com.example.audio.NativeAudioEngine.setSynthOscBWarpType(trackId, it) },
                            wtWarpAmt = oscBWarp,
                            onWtWarpAmtChange = { oscBWarp = it; synth.parameters["osc_b_warp"]?.value = it; com.example.audio.NativeAudioEngine.setSynthOscBWarp(trackId, it) },
                            wtWarpMod = 0f,
                            onHUDUpdate = onHUDUpdate
                        )
                    } else {
                        OscillatorModule(
                            title = "OSCILLATOR B (HARMONIC)",
                            waveSelected = oscBWave.toInt(),
                            accentColor = activeAccent,
                            onWaveChange = onOscBWaveChange,
                            volValue = oscBVol,
                            onVolChange = {
                                oscBVol = it
                                synth.parameters["osc_b_vol"]?.value = it
                                com.example.audio.NativeAudioEngine.setSynthOscBMix(trackId, it)
                            },
                            detuneValue = oscBDetune,
                            onDetuneChange = {
                                oscBDetune = it
                                synth.parameters["osc_b_detune"]?.value = it
                                com.example.audio.NativeAudioEngine.setSynthOscBDetune(trackId, it)
                            },
                            detuneLabel = "DETUNE",
                            bipolarDetune = true,
                            defaultDetune = 5f,
                            volModValue = oscBModVol,
                            onHUDUpdate = onHUDUpdate
                        )
                    }
                }

                // SUB Box
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(com.example.ui.theme.LoopixTheme.colors.panelBackground, RoundedCornerShape(8.dp))
                        .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(8.dp))
                        .padding(6.dp)
                ) {
                    SubOscillatorModule(
                        title = "SUB OSCILLATOR",
                        waveSelected = subWave.toInt(),
                        accentColor = activeAccent,
                        onWaveChange = {
                            subWave = it.toFloat()
                            synth.parameters["sub_wave"]?.value = it.toFloat()
                            com.example.audio.NativeAudioEngine.setSynthSubWaveform(trackId, it)
                            val waves = listOf("SINE", "TRI", "SQUARE", "PULSE")
                            onHUDUpdate("SUB WAVEFORM: ${waves.getOrNull(it) ?: ""}")
                        },
                        volValue = subMix,
                        onVolChange = {
                            subMix = it
                            synth.parameters["sub_mix"]?.value = it
                            com.example.audio.NativeAudioEngine.setSynthSubMix(trackId, it)
                        },
                        octaveValue = subOctave.toInt(),
                        onOctaveChange = {
                            subOctave = it.toFloat()
                            synth.parameters["sub_octave"]?.value = it.toFloat()
                            com.example.audio.NativeAudioEngine.setSynthSubOctave(trackId, it)
                            onHUDUpdate("SUB OCTAVE: -$it")
                        },
                        onHUDUpdate = onHUDUpdate
                    )
                }

                // NOISE Box
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(com.example.ui.theme.LoopixTheme.colors.panelBackground, RoundedCornerShape(8.dp))
                        .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(8.dp))
                        .padding(6.dp)
                ) {
                    NoiseOscillatorModule(
                        title = "NOISE OSCILLATOR",
                        typeSelected = noiseType.toInt(),
                        accentColor = activeAccent,
                        onTypeChange = {
                            noiseType = it.toFloat()
                            synth.parameters["noise_type"]?.value = it.toFloat()
                            com.example.audio.NativeAudioEngine.setSynthNoiseType(trackId, it)
                            val types = listOf("WHITE", "PINK", "BROWN")
                            onHUDUpdate("NOISE TYPE: ${types.getOrNull(it) ?: ""}")
                        },
                        volValue = noiseMix,
                        onVolChange = {
                            noiseMix = it
                            synth.parameters["noise_mix"]?.value = it
                            com.example.audio.NativeAudioEngine.setSynthNoiseMix(trackId, it)
                        },
                        toneValue = noiseTone,
                        onToneChange = {
                            noiseTone = it
                            synth.parameters["noise_tone"]?.value = it
                            com.example.audio.NativeAudioEngine.setSynthNoiseTone(trackId, it)
                        },
                        stereoValue = noiseStereo,
                        onStereoChange = {
                            noiseStereo = it
                            synth.parameters["noise_stereo"]?.value = it
                            com.example.audio.NativeAudioEngine.setSynthNoiseStereo(trackId, it)
                        },
                        onHUDUpdate = onHUDUpdate
                    )
                }
            }
        }
    }
}

@Composable
fun SubWaveformSelector(
    selected: Int,
    accentColor: Color,
    onSelect: (Int) -> Unit
) {
    val waveforms = listOf("SINE", "TRI", "SQUARE", "PULSE")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(6.dp))
            .background(com.example.ui.theme.LoopixTheme.colors.surfaceHeader, RoundedCornerShape(6.dp))
            .clip(RoundedCornerShape(6.dp))
    ) {
        waveforms.forEachIndexed { idx, name ->
            val isSel = selected == idx
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(if (isSel) accentColor.copy(alpha = 0.2f) else Color.Transparent)
                    .clickable { onSelect(idx) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(name, color = if (isSel) accentColor else com.example.ui.theme.LoopixTheme.colors.textSecondary, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun NoiseTypeSelector(
    selected: Int,
    accentColor: Color,
    onSelect: (Int) -> Unit
) {
    val types = listOf("WHITE", "PINK", "BROWN")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(6.dp))
            .background(com.example.ui.theme.LoopixTheme.colors.surfaceHeader, RoundedCornerShape(6.dp))
            .clip(RoundedCornerShape(6.dp))
    ) {
        types.forEachIndexed { idx, name ->
            val isSel = selected == idx
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(if (isSel) accentColor.copy(alpha = 0.2f) else Color.Transparent)
                    .clickable { onSelect(idx) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(name, color = if (isSel) accentColor else com.example.ui.theme.LoopixTheme.colors.textSecondary, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun SubOscillatorModule(
    title: String,
    waveSelected: Int,
    accentColor: Color,
    onWaveChange: (Int) -> Unit,
    volValue: Float,
    onVolChange: (Float) -> Unit,
    octaveValue: Int,
    onOctaveChange: (Int) -> Unit,
    onHUDUpdate: (String) -> Unit
) {
    Text(
        text = title, 
        color = accentColor, 
        fontSize = 11.sp, 
        fontWeight = FontWeight.Bold, 
        modifier = Modifier.padding(bottom = 2.dp)
    )
    SubWaveformSelector(selected = waveSelected, accentColor = accentColor, onSelect = onWaveChange)
    Spacer(modifier = Modifier.height(4.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RotaryKnob(
            value = volValue,
            onValueChange = onVolChange,
            valueRange = 0f..1f,
            label = "GAIN / MIX",
            valueDisplay = "${(volValue * 100).toInt()}%",
            accentColor = accentColor,
            defaultValue = 0.5f,
            modifier = Modifier.size(46.dp),
            onHUDUpdate = onHUDUpdate
        )
        RotaryKnob(
            value = octaveValue.toFloat(),
            onValueChange = { onOctaveChange(kotlin.math.round(it).toInt()) },
            valueRange = 0f..2f,
            label = "OCTAVE",
            valueDisplay = if (octaveValue == 0) "0" else "-$octaveValue",
            accentColor = accentColor,
            defaultValue = 1f,
            modifier = Modifier.size(46.dp),
            onHUDUpdate = onHUDUpdate
        )
    }
}

@Composable
fun NoiseOscillatorModule(
    title: String,
    typeSelected: Int,
    accentColor: Color,
    onTypeChange: (Int) -> Unit,
    volValue: Float,
    onVolChange: (Float) -> Unit,
    toneValue: Float,
    onToneChange: (Float) -> Unit,
    stereoValue: Float,
    onStereoChange: (Float) -> Unit,
    onHUDUpdate: (String) -> Unit
) {
    Text(
        text = title, 
        color = accentColor, 
        fontSize = 11.sp, 
        fontWeight = FontWeight.Bold, 
        modifier = Modifier.padding(bottom = 2.dp)
    )
    NoiseTypeSelector(selected = typeSelected, accentColor = accentColor, onSelect = onTypeChange)
    Spacer(modifier = Modifier.height(4.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RotaryKnob(
            value = volValue,
            onValueChange = onVolChange,
            valueRange = 0f..1f,
            label = "GAIN / MIX",
            valueDisplay = "${(volValue * 100).toInt()}%",
            accentColor = accentColor,
            defaultValue = 0.5f,
            modifier = Modifier.size(46.dp),
            onHUDUpdate = onHUDUpdate
        )
        RotaryKnob(
            value = toneValue,
            onValueChange = onToneChange,
            valueRange = 0f..1f,
            label = "TONE",
            valueDisplay = "${(toneValue * 100).toInt()}",
            accentColor = accentColor,
            defaultValue = 0.5f,
            modifier = Modifier.size(46.dp),
            onHUDUpdate = onHUDUpdate
        )
        RotaryKnob(
            value = stereoValue,
            onValueChange = onStereoChange,
            valueRange = 0f..1f,
            label = "STEREO",
            valueDisplay = "${(stereoValue * 100).toInt()}%",
            accentColor = accentColor,
            defaultValue = 0.5f,
            modifier = Modifier.size(46.dp),
            onHUDUpdate = onHUDUpdate
        )
    }
}

@Composable
fun OscillatorModule(
    title: String,
    waveSelected: Int,
    accentColor: Color,
    onWaveChange: (Int) -> Unit,
    volValue: Float,
    onVolChange: (Float) -> Unit,
    detuneValue: Float,
    onDetuneChange: (Float) -> Unit,
    detuneLabel: String,
    bipolarDetune: Boolean,
    defaultDetune: Float,
    volModValue: Float = 0f,
    detuneModValue: Float = 0f,
    onHUDUpdate: (String) -> Unit
) {
    Text(
        text = title, 
        color = accentColor, 
        fontSize = 11.sp, 
        fontWeight = FontWeight.Bold, 
        modifier = Modifier.padding(bottom = 2.dp)
    )
    WaveformSelector(selected = waveSelected, accentColor = accentColor, onSelect = onWaveChange)
    Spacer(modifier = Modifier.height(4.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RotaryKnob(
            value = volValue,
            onValueChange = onVolChange,
            valueRange = 0f..1f,
            label = "GAIN / MIX",
            valueDisplay = "${(volValue * 100).toInt()}%",
            accentColor = accentColor,
            defaultValue = 0.5f,
            realtimeModOffset = volModValue,
            modifier = Modifier.size(46.dp),
            onHUDUpdate = onHUDUpdate
        )
        RotaryKnob(
            value = detuneValue,
            onValueChange = onDetuneChange,
            valueRange = -100f..100f,
            label = detuneLabel,
            valueDisplay = "${detuneValue.toInt()} cent",
            accentColor = accentColor,
            defaultValue = defaultDetune,
            isBipolar = bipolarDetune,
            realtimeModOffset = detuneModValue,
            modifier = Modifier.size(46.dp),
            onHUDUpdate = onHUDUpdate
        )
        Column(modifier = Modifier.weight(1f).padding(start = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("WT POSITION SCAN", color = com.example.ui.theme.LoopixTheme.colors.textSecondary, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                Text("${(volValue * 100).toInt()}%", color = accentColor, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(2.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(4.dp))
                    .background(com.example.ui.theme.LoopixTheme.colors.background, RoundedCornerShape(4.dp))
            ) {
                val w = size.width
                val h = size.height
                val midY = h / 2f
                val path = Path()
                
                for (x in 0..100) {
                    val px = (x.toFloat() / 100f) * w
                    val phase = (x.toFloat() / 100f) * 2f * kotlin.math.PI
                    
                    val sine = kotlin.math.sin(phase).toFloat()
                    val saw = (1f - 2f * (x.toFloat() / 100f))
                    val square = if (phase < kotlin.math.PI) 0.8f else -0.8f
                    val tri = if (phase < kotlin.math.PI) {
                        (phase / kotlin.math.PI).toFloat() * 2f - 1f
                    } else {
                        3f - (phase / kotlin.math.PI).toFloat() * 2f
                    }
                    val noise = if (x % 2 == 0) (Math.random().toFloat() * 2f - 1f) * 0.7f else 0f

                    val baseWaveVal = when (waveSelected) {
                        0 -> sine
                        1 -> saw
                        2 -> square
                        3 -> tri
                        4 -> noise
                        else -> sine
                    }

                    val morphedVal = if (volValue > 0f) {
                        val morphSource = kotlin.math.sin(phase * (1f + volValue * 2f)).toFloat() * 0.5f + baseWaveVal * (1f - volValue * 0.5f)
                        morphSource.coerceIn(-1f, 1f)
                    } else {
                        baseWaveVal
                    }

                    val py = midY + morphedVal * (midY * 0.72f)
                    if (x == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                
                drawPath(path, color = accentColor, style = Stroke(width = 1.5.dp.toPx()))
                
                val scanHeadX = volValue * w
                drawLine(
                    color = com.example.ui.theme.LoopixTheme.colors.textPrimary.copy(alpha = 0.3f),
                    start = Offset(scanHeadX, 0f),
                    end = Offset(scanHeadX, h),
                    strokeWidth = 1.25.dp.toPx()
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Slider(
                value = volValue,
                onValueChange = {
                    onVolChange(it)
                    onHUDUpdate("WT MORPH POSITION: ${(it * 100).toInt()}%")
                },
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(activeTrackColor = accentColor, thumbColor = accentColor),
                modifier = Modifier.height(20.dp)
            )
        }
    }
}

@Composable
fun WavetableModule(
    title: String,
    waveSelected: Int,
    accentColor: Color,
    onWaveChange: (Int) -> Unit,
    volValue: Float,
    onVolChange: (Float) -> Unit,
    detuneValue: Float,
    onDetuneChange: (Float) -> Unit,
    detuneLabel: String,
    bipolarDetune: Boolean,
    defaultDetune: Float,
    wtIndex: Int,
    onWtIndexChange: (Int) -> Unit,
    wtPos: Float,
    onWtPosChange: (Float) -> Unit,
    wtPosMod: Float,
    wtMorph: Float,
    onWtMorphChange: (Float) -> Unit,
    wtMorphMod: Float,
    wtWarpType: Int,
    onWtWarpTypeChange: (Int) -> Unit,
    wtWarpAmt: Float,
    onWtWarpAmtChange: (Float) -> Unit,
    wtWarpMod: Float,
    volModValue: Float = 0f,
    detuneModValue: Float = 0f,
    onHUDUpdate: (String) -> Unit
) {
    Text(
        text = title, 
        color = accentColor, 
        fontSize = 11.sp, 
        fontWeight = FontWeight.Bold, 
        modifier = Modifier.padding(bottom = 2.dp)
    )
    WaveformSelector(selected = waveSelected, accentColor = accentColor, onSelect = onWaveChange)
    Spacer(modifier = Modifier.height(4.dp))
    
    // Wavetable selection dropdown/buttons
    val wtNames = listOf("BASIC ANALOG", "MODERN DIGITAL", "HARMONIC", "VOCAL", "METALLIC", "EXPERIMENTAL")
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        wtNames.forEachIndexed { idx, name ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (wtIndex == idx) accentColor.copy(alpha=0.3f) else com.example.ui.theme.LoopixTheme.colors.surfaceHeader)
                    .clickable { onWtIndexChange(idx); onHUDUpdate("TABLE: $name") }
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(text = name, color = if (wtIndex == idx) accentColor else com.example.ui.theme.LoopixTheme.colors.textMuted, fontSize = 7.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RotaryKnob(
            value = volValue, onValueChange = onVolChange, valueRange = 0f..1f,
            label = "GAIN / MIX", valueDisplay = "${(volValue * 100).toInt()}%",
            accentColor = accentColor, defaultValue = 0.5f,
            realtimeModOffset = volModValue,
            modifier = Modifier.size(42.dp), onHUDUpdate = onHUDUpdate
        )
        RotaryKnob(
            value = detuneValue, onValueChange = onDetuneChange, valueRange = -100f..100f,
            label = detuneLabel, valueDisplay = "${detuneValue.toInt()} ct",
            accentColor = accentColor, defaultValue = defaultDetune, isBipolar = bipolarDetune,
            realtimeModOffset = detuneModValue,
            modifier = Modifier.size(42.dp), onHUDUpdate = onHUDUpdate
        )
        RotaryKnob(
            value = wtPos, onValueChange = onWtPosChange, valueRange = 0f..1f,
            label = "WT POS", valueDisplay = "${(wtPos * 100).toInt()}%",
            accentColor = accentColor, defaultValue = 0f, 
            modulationValue = wtPosMod, modifier = Modifier.size(42.dp), onHUDUpdate = onHUDUpdate
        )
        RotaryKnob(
            value = wtMorph, onValueChange = onWtMorphChange, valueRange = 0f..1f,
            label = "MORPH", valueDisplay = "${(wtMorph * 100).toInt()}%",
            accentColor = accentColor, defaultValue = 1f, 
            modulationValue = wtMorphMod, modifier = Modifier.size(42.dp), onHUDUpdate = onHUDUpdate
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(48.dp)) {
            RotaryKnob(
                value = wtWarpAmt, onValueChange = onWtWarpAmtChange, valueRange = 0f..1f,
                label = "WARP AMT", valueDisplay = "${(wtWarpAmt * 100).toInt()}%",
                accentColor = accentColor, defaultValue = 0f, 
                modulationValue = wtWarpMod, modifier = Modifier.size(42.dp), onHUDUpdate = onHUDUpdate
            )
            Spacer(modifier=Modifier.height(4.dp))
            val types = listOf("None", "Bend", "Mirror", "Fold", "Sync")
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(com.example.ui.theme.LoopixTheme.colors.surfaceHeader)
                    .clickable { 
                        var nt = wtWarpType + 1
                        if (nt > 4) nt = 0
                        onWtWarpTypeChange(nt)
                        onHUDUpdate("WARP TYPE: ${types[nt]}")
                    }
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(text = types[wtWarpType], fontSize = 7.sp, color = accentColor, fontWeight = FontWeight.Bold)
            }
        }
        
        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            Text("WAVETABLE ANALYSIS", color = com.example.ui.theme.LoopixTheme.colors.textSecondary, fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 2.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(4.dp))
                    .background(com.example.ui.theme.LoopixTheme.colors.background, RoundedCornerShape(4.dp))
            ) {
                val w = size.width
                val h = size.height
                val midY = h / 2f
                val path = Path()
                
                val resolution = 120
                val actualMorph = (wtPos + wtPosMod).coerceIn(0f, 1f)
                val morphVal = (wtMorph + wtMorphMod).coerceIn(0f, 1f)
                val warpVal = (wtWarpAmt + wtWarpMod).coerceIn(0f, 1f)
                
                for (i in 0..resolution) {
                    val px = (i.toFloat() / resolution) * w
                    
                    var t = (i.toFloat() / resolution)
                    val phase = t * 2f * kotlin.math.PI
                    
                    // Simple Warp visualization (similar to C++ logic)
                    if (warpVal > 0f) {
                        when(wtWarpType) {
                            1 -> t = Math.pow(t.toDouble(), (1f + warpVal * 3f).toDouble()).toFloat()
                            2 -> if (t > 0.5f) t = 1f - (t - 0.5f) * (1f - warpVal)
                            3 -> {
                                t = (t * (1f + warpVal * 4f)) % 1f
                                if (t > 0.5f) t = 1f - t
                                t *= 2f
                            }
                            4 -> t = (t * (1f + warpVal * 4f)) % 1f
                        }
                    }
                    val warpedPhase = t * 2f * kotlin.math.PI
                    
                    var baseWave = 0f
                    if (wtIndex == 0) { // Analog
                        if (actualMorph < 0.33f) {
                            val m = actualMorph / 0.33f
                            baseWave = kotlin.math.sin(warpedPhase).toFloat() * (1f - m * morphVal) + (4f * kotlin.math.abs(t - 0.5f) - 1f) * (m * morphVal)
                        } else if (actualMorph < 0.66f) {
                            val m = (actualMorph - 0.33f) / 0.33f
                            baseWave = (4f * kotlin.math.abs(t - 0.5f) - 1f) * (1f - m * morphVal) + (2f * t - 1f) * (m * morphVal)
                        } else {
                            val m = (actualMorph - 0.66f) / 0.34f
                            baseWave = (2f * t - 1f) * (1f - m * morphVal) + (if (t < 0.5f) 1f else -1f) * (m * morphVal)
                        }
                    } else if (wtIndex == 3) { // Vocal approx
                        val f1 = 2f + actualMorph * 2f
                        val f2 = 5f - actualMorph * 2f
                        baseWave = (kotlin.math.sin(warpedPhase).toFloat() + 0.6f * kotlin.math.sin(warpedPhase * f1).toFloat() + 0.3f * kotlin.math.sin(warpedPhase * f2).toFloat()) * 0.7f
                    } else if (wtIndex == 4) { // Metallic
                        val modPhase = kotlin.math.sin(warpedPhase * (2f + actualMorph * 4f))
                        baseWave = kotlin.math.sin(warpedPhase + modPhase * (1f + actualMorph * 3f)).toFloat()
                    } else { // Generic interpolation view
                        baseWave = kotlin.math.sin(warpedPhase + actualMorph * 5f).toFloat() * morphVal + kotlin.math.sin(warpedPhase * (2f + accentColor.alpha)).toFloat() * (1f-morphVal)
                    }
                    
                    val py = midY + baseWave * (midY * 0.8f)
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                
                drawPath(path, color = accentColor, style = Stroke(width = 1.8.dp.toPx()))
                
                // Draw scan lines representing frames
                val frameCount = 8
                val startX = (wtPos * w)
                drawLine(
                    color = com.example.ui.theme.LoopixTheme.colors.textPrimary.copy(alpha = 0.5f),
                    start = Offset(startX, 0f),
                    end = Offset(startX, h),
                    strokeWidth = 2.dp.toPx()
                )
            }
        }
    }
}

@Composable
fun FilterPage(
    trackId: Int, 
    synth: NovaSynth,
    visualState: FloatArray?,
    onHUDUpdate: (String) -> Unit
) {
    var cutoff = synth.getParameterValue("cutoff")
    var resonance = synth.getParameterValue("resonance")
    var filterMode = synth.getParameterValue("filter_mode")
    var drive = synth.getParameterValue("drive")

    var filter2On = synth.getParameterValue("filter2_on") > 0.5f
    var cutoff2 = synth.getParameterValue("filter2_cutoff")
    var resonance2 = synth.getParameterValue("filter2_res")
    var filterMode2 = synth.getParameterValue("filter2_mode")
    var drive2 = synth.getParameterValue("filter2_drive")

    var routing by remember(trackId) { mutableStateOf(synth.getParameterValue("filter_routing").toInt()) }
    var blend = synth.getParameterValue("filter_blend")
    
    var activeTab by remember(trackId) { mutableStateOf(0) }

    Column(modifier = Modifier.fillMaxSize()) {
        val activeAccent = com.example.ui.theme.LocalTrackAccentColor.current
        
        Row(
            modifier = Modifier.fillMaxWidth().height(28.dp).background(com.example.ui.theme.LoopixTheme.colors.surfaceHeader, RoundedCornerShape(8.dp)).clip(RoundedCornerShape(8.dp)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f).fillMaxHeight().background(if (activeTab == 0) activeAccent.copy(alpha=0.3f) else Color.Transparent).clickable { activeTab = 0 }, contentAlignment = Alignment.Center) {
                Text("FILTER 1", color = if (activeTab == 0) activeAccent else com.example.ui.theme.LoopixTheme.colors.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            Box(modifier = Modifier.weight(1f).fillMaxHeight().background(if (activeTab == 1) activeAccent.copy(alpha=0.3f) else Color.Transparent).clickable { activeTab = 1 }, contentAlignment = Alignment.Center) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("FILTER 2", color = if (activeTab == 1) activeAccent else com.example.ui.theme.LoopixTheme.colors.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    if (filter2On) {
                        Box(modifier = Modifier.size(6.dp).background(Color.Green, CircleShape))
                    }
                }
            }
            Box(modifier = Modifier.weight(1f).fillMaxHeight().background(if (activeTab == 2) activeAccent.copy(alpha=0.3f) else Color.Transparent).clickable { activeTab = 2 }, contentAlignment = Alignment.Center) {
                Text("ROUTING", color = if (activeTab == 2) activeAccent else com.example.ui.theme.LoopixTheme.colors.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
        
        Spacer(modifier = Modifier.height(6.dp))
        
        BoxWithConstraints(modifier = Modifier.weight(1f)) {
            val isWide = maxWidth > 620.dp
            
            if (activeTab == 0 || activeTab == 1) {
                val isF1 = activeTab == 0
                val cCutoff = if (isF1) cutoff else cutoff2
                val cRes = if (isF1) resonance else resonance2
                val cMode = if (isF1) filterMode else filterMode2
                val cDrive = if (isF1) drive else drive2
                val cCutMod = if (isF1) getRealtimeModulationForDest(synth, visualState, com.example.plugins.synths.novasynth.modulation.ModMatrix.DST_CUTOFF) else 0f
                val cResMod = if (isF1) getRealtimeModulationForDest(synth, visualState, com.example.plugins.synths.novasynth.modulation.ModMatrix.DST_RESONANCE) else 0f
                
                val onCut = { it: Float -> if(isF1) { cutoff = it; com.example.audio.NativeAudioEngine.setSynthCutoff(trackId, it) } else { cutoff2 = it; com.example.audio.NativeAudioEngine.setSynthFilter2Cutoff(trackId, it) } }
                val onRes = { it: Float -> if(isF1) { resonance = it; com.example.audio.NativeAudioEngine.setSynthResonance(trackId, it) } else { resonance2 = it; com.example.audio.NativeAudioEngine.setSynthFilter2Resonance(trackId, it) } }
                val onMode = { it: Float -> if(isF1) { filterMode = it; synth.parameters["filter_mode"]?.value = it; com.example.audio.NativeAudioEngine.setSynthFilterMode(trackId, it.toInt()) } else { filterMode2 = it; synth.parameters["filter2_mode"]?.value = it; com.example.audio.NativeAudioEngine.setSynthFilter2Mode(trackId, it.toInt()) } }
                val onDrive = { it: Float -> if(isF1) { drive = it; synth.parameters["drive"]?.value = it; com.example.audio.NativeAudioEngine.setSynthDrive(trackId, (it-1f)/4f) } else { drive2 = it; synth.parameters["filter2_drive"]?.value = it; com.example.audio.NativeAudioEngine.setSynthFilter2Drive(trackId, (it-1f)/4f) } }

                if (isWide) {
                    Row(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Column(modifier = Modifier.weight(1.2f)) {
                            if (!isF1) {
                                Row(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("ENABLE FILTER 2", color = com.example.ui.theme.LoopixTheme.colors.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Switch(checked = filter2On, onCheckedChange = { filter2On = it; synth.parameters["filter2_on"]?.value = if(it) 1f else 0f; com.example.audio.NativeAudioEngine.setSynthFilter2Enable(trackId, it) })
                                }
                            }
                            FilterControls(trackId = trackId, synth = synth, title = if(isF1) "FILTER 1 (PRIMARY)" else "FILTER 2 (SECONDARY)", cutoff = cCutoff, onCutoffChange = onCut, resonance = cRes, onResonanceChange = onRes, filterMode = cMode, onFilterModeChange = onMode, drive = cDrive, onDriveChange = onDrive, cutoffModOffset = cCutMod, resonanceModOffset = cResMod, onHUDUpdate = onHUDUpdate)
                        }
                        Box(modifier = Modifier.weight(0.8f).height(120.dp)) {
                            FilterGraphCard(cutoff = cCutoff, resonance = cRes, filterMode = cMode, onCutoffChange = onCut, onResonanceChange = onRes, onHUDUpdate = onHUDUpdate)
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (!isF1) {
                            Row(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("ENABLE FILTER 2", color = com.example.ui.theme.LoopixTheme.colors.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Switch(checked = filter2On, onCheckedChange = { filter2On = it; synth.parameters["filter2_on"]?.value = if(it) 1f else 0f; com.example.audio.NativeAudioEngine.setSynthFilter2Enable(trackId, it) })
                            }
                        }
                        FilterControls(trackId = trackId, synth = synth, title = if(isF1) "FILTER 1 (PRIMARY)" else "FILTER 2 (SECONDARY)", cutoff = cCutoff, onCutoffChange = onCut, resonance = cRes, onResonanceChange = onRes, filterMode = cMode, onFilterModeChange = onMode, drive = cDrive, onDriveChange = onDrive, cutoffModOffset = cCutMod, resonanceModOffset = cResMod, onHUDUpdate = onHUDUpdate)
                        Box(modifier = Modifier.fillMaxWidth().height(100.dp)) {
                            FilterGraphCard(cutoff = cCutoff, resonance = cRes, filterMode = cMode, onCutoffChange = onCut, onResonanceChange = onRes, onHUDUpdate = onHUDUpdate)
                        }
                    }
                }
            } else if (activeTab == 2) {
                Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    Text("FILTER ROUTING", color = activeAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(6.dp))
                    
                    Row(
                        modifier = Modifier.fillMaxWidth().height(28.dp)
                            .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(6.dp))
                            .background(com.example.ui.theme.LoopixTheme.colors.surfaceHeader, RoundedCornerShape(6.dp)).clip(RoundedCornerShape(6.dp))
                    ) {
                        listOf("SERIAL ->", "PARALLEL ==").forEachIndexed { index, modeStr ->
                            Box(
                                modifier = Modifier.weight(1f).fillMaxHeight()
                                    .background(if (routing == index) activeAccent else Color.Transparent)
                                    .clickable { routing = index; synth.parameters["filter_routing"]?.value = index.toFloat(); com.example.audio.NativeAudioEngine.setSynthFilterRouting(trackId, index) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(modeStr, color = if (routing == index) Color.White else com.example.ui.theme.LoopixTheme.colors.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    Text("FILTER BLEND (0% = F1, 100% = F2)", color = activeAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Slider(
                        value = blend,
                        onValueChange = { blend = it; synth.parameters["filter_blend"]?.value = it; com.example.audio.NativeAudioEngine.setSynthFilterBlend(trackId, it); onHUDUpdate("BLEND: ${(it*100).toInt()}%") },
                        valueRange = 0f..1f,
                        modifier = Modifier.fillMaxWidth(),
                        colors = SliderDefaults.colors(thumbColor = activeAccent, activeTrackColor = activeAccent, inactiveTrackColor = com.example.ui.theme.LoopixTheme.colors.border)
                    )
                }
            }
        }
    }
}

@Composable
fun FilterControls(
    trackId: Int,
    synth: NovaSynth,
    title: String = "MULTIMODE RESONANT FILTER",
    cutoff: Float,
    onCutoffChange: (Float) -> Unit,
    resonance: Float,
    onResonanceChange: (Float) -> Unit,
    filterMode: Float,
    onFilterModeChange: (Float) -> Unit,
    drive: Float,
    onDriveChange: (Float) -> Unit,
    cutoffModOffset: Float = 0f,
    resonanceModOffset: Float = 0f,
    onHUDUpdate: (String) -> Unit
) {
    val activeAccent = com.example.ui.theme.LocalTrackAccentColor.current
    Text(title.uppercase(), color = com.example.ui.theme.LocalTrackAccentColor.current, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    Spacer(modifier = Modifier.height(6.dp))

    val modes = listOf("LOWPASS (LP)", "HIGHPASS (HP)", "BANDPASS (BP)", "NOTCH")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(6.dp))
            .background(com.example.ui.theme.LoopixTheme.colors.surfaceHeader, RoundedCornerShape(6.dp))
            .clip(RoundedCornerShape(6.dp))
    ) {
        modes.forEachIndexed { idx, title ->
            val isSel = filterMode.toInt() == idx
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(if (isSel) com.example.ui.theme.LocalTrackAccentColor.current else Color.Transparent)
                    .clickable {
                        onFilterModeChange(idx.toFloat())
                        onHUDUpdate("FILTER MODE: ${title}")
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(title, color = if (isSel) Color.White else com.example.ui.theme.LoopixTheme.colors.textSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    Spacer(modifier = Modifier.height(6.dp))

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        RotaryKnob(
            value = cutoff,
            onValueChange = onCutoffChange,
            valueRange = 100f..12000f,
            label = "CUTOFF",
            valueDisplay = "${cutoff.toInt()} Hz",
            accentColor = activeAccent,
            defaultValue = 2000f,
            realtimeModOffset = cutoffModOffset,
            knobSize = 52.dp,
            onHUDUpdate = onHUDUpdate
        )
        RotaryKnob(
            value = resonance,
            onValueChange = onResonanceChange,
            valueRange = 0f..0.95f,
            label = "RESO",
            valueDisplay = String.format("%.2f", resonance),
            accentColor = activeAccent,
            defaultValue = 0.2f,
            realtimeModOffset = resonanceModOffset,
            knobSize = 52.dp,
            onHUDUpdate = onHUDUpdate
        )
        RotaryKnob(
            value = drive,
            onValueChange = onDriveChange,
            valueRange = 1f..5f,
            label = "DRIVE",
            valueDisplay = String.format("%.2f x", drive),
            accentColor = activeAccent,
            defaultValue = 1f,
            knobSize = 52.dp,
            onHUDUpdate = onHUDUpdate
        )
    }
}

@Composable
fun FilterGraphCard(
    cutoff: Float, 
    resonance: Float, 
    filterMode: Float,
    onCutoffChange: ((Float) -> Unit)? = null,
    onResonanceChange: ((Float) -> Unit)? = null,
    onHUDUpdate: ((String) -> Unit)? = null
) {
    val activeAccent = com.example.ui.theme.LocalTrackAccentColor.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(8.dp))
            .background(com.example.ui.theme.LoopixTheme.colors.panelBackground, RoundedCornerShape(8.dp))
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("SPECTRUM CURVE VIEW", color = com.example.ui.theme.LoopixTheme.colors.textSecondary, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            Text("DRAG XY", color = com.example.ui.theme.LocalTrackAccentColor.current, fontSize = 7.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(4.dp))
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f)
                .padding(4.dp)
                .pointerInput(cutoff, resonance) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val w = size.width
                        val h = size.height

                        val deltaCutoff = (dragAmount.x / w) * (12000f - 100f)
                        val newCutoff = (cutoff + deltaCutoff).coerceIn(100f, 12000f)
                        onCutoffChange?.invoke(newCutoff)
                        onHUDUpdate?.invoke("CUTOFF: ${newCutoff.toInt()} Hz")

                        val deltaReso = -(dragAmount.y / h) * 0.95f
                        val newReso = (resonance + deltaReso).coerceIn(0f, 0.95f)
                        onResonanceChange?.invoke(newReso)
                        onHUDUpdate?.invoke("RESO: ${String.format("%.2f", newReso)}")
                    }
                }
        ) {
            val h = size.height
            val w = size.width
            if (h <= 8f || w <= 8f) return@Canvas
            
            val path = Path()
            val normCutoff = ((cutoff - 100f) / (12000f - 100f)).coerceIn(0f, 1f)
            val infX = normCutoff * w
            val resH = (resonance / 0.95f) * (h * 0.45f)
            val infY = (h * 0.7f - resH).coerceIn(4f, h - 4f)

            path.moveTo(0f, h * 0.7f)
            when (filterMode.toInt()) {
                0 -> {
                    path.lineTo(infX * 0.8f, h * 0.7f)
                    path.quadraticTo(infX, infY, infX + (w - infX) * 0.15f, h * 0.95f)
                    path.lineTo(w, h * 0.95f)
                }
                1 -> {
                    path.lineTo(0f, h * 0.95f)
                    path.lineTo(infX * 0.82f, h * 0.95f)
                    path.quadraticTo(infX, infY, infX + (w - infX) * 0.18f, h * 0.7f)
                    path.lineTo(w, h * 0.7f)
                }
                else -> {
                    path.lineTo(0f, h * 0.95f)
                    path.lineTo(infX * 0.65f, h * 0.95f)
                    path.quadraticTo(infX, infY, infX + (w - infX) * 0.35f, h * 0.95f)
                    path.lineTo(w, h * 0.95f)
                }
            }

            drawPath(path, color = activeAccent, style = Stroke(width = 2.5.dp.toPx()))
            
            // Draw grid lines to feel like a premium spectrum analyzer
            for (i in 1..4) {
                val gridX = (i.toFloat() / 5f) * w
                drawLine(
                    color = com.example.ui.theme.LoopixTheme.colors.textSecondary.copy(alpha = 0.12f),
                    start = Offset(gridX, 0f),
                    end = Offset(gridX, h),
                    strokeWidth = 1.dp.toPx()
                )
                val gridY = (i.toFloat() / 5f) * h
                drawLine(
                    color = com.example.ui.theme.LoopixTheme.colors.textSecondary.copy(alpha = 0.12f),
                    start = Offset(0f, gridY),
                    end = Offset(w, gridY),
                    strokeWidth = 1.dp.toPx()
                )
            }

            // Interactive grip handle node
            drawCircle(color = activeAccent.copy(alpha = 0.35f), radius = 7.dp.toPx(), center = Offset(infX, infY))
            drawCircle(color = activeAccent, radius = 3.dp.toPx(), center = Offset(infX, infY))
        }
    }
}

@Composable
fun EnvLfoPage(
    trackId: Int, 
    synth: NovaSynth,
    visualState: FloatArray?,
    onHUDUpdate: (String) -> Unit
) {
    var attack = synth.getParameterValue("attack")
    var decay = synth.getParameterValue("decay")
    var sustain = synth.getParameterValue("sustain")
    var release = synth.getParameterValue("release")

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth > 650.dp
        if (isWide) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .background(com.example.ui.theme.LoopixTheme.colors.panelBackground, RoundedCornerShape(8.dp))
                        .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(8.dp))
                        .padding(6.dp)
                ) {
                    AdvancedEnvelopeEditor(trackId, 0, synth, onHUDUpdate)
                    Spacer(modifier = Modifier.height(4.dp))
                    AdvancedEnvelopeEditor(trackId, 1, synth, onHUDUpdate)
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .background(com.example.ui.theme.LoopixTheme.colors.panelBackground, RoundedCornerShape(8.dp))
                        .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(8.dp))
                        .padding(6.dp)
                ) {
                    MultiLfoControls(trackId, synth, onHUDUpdate)
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(com.example.ui.theme.LoopixTheme.colors.panelBackground, RoundedCornerShape(8.dp))
                        .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(8.dp))
                        .padding(6.dp)
                ) {
                    AdvancedEnvelopeEditor(trackId, 0, synth, onHUDUpdate)
                    Spacer(modifier = Modifier.height(4.dp))
                    AdvancedEnvelopeEditor(trackId, 1, synth, onHUDUpdate)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(com.example.ui.theme.LoopixTheme.colors.panelBackground, RoundedCornerShape(8.dp))
                        .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(8.dp))
                        .padding(6.dp)
                ) {
                    MultiLfoControls(trackId, synth, onHUDUpdate)
                }
            }
        }
    }
}

@Composable
fun EnvelopeControls(
    trackId: Int,
    synth: NovaSynth,
    attack: Float,
    onAttackChange: (Float) -> Unit,
    decay: Float,
    onDecayChange: (Float) -> Unit,
    sustain: Float,
    onSustainChange: (Float) -> Unit,
    release: Float,
    onReleaseChange: (Float) -> Unit,
    onHUDUpdate: (String) -> Unit
) {
    var visualTime by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            withFrameMillis { frameTime ->
                visualTime = (frameTime % 1000000).toFloat() / 1000f
            }
        }
    }

    val currentEnvVal = 0f
    val activeVoiceState = com.example.plugins.synths.novasynth.dsp.ADSR.State.IDLE

    val activeAccent = com.example.ui.theme.LocalTrackAccentColor.current
    Text("AMPLITUDE ENVELOPE (ADSR)", color = activeAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    Spacer(modifier = Modifier.height(4.dp))

    Row(modifier = Modifier.fillMaxWidth().height(160.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        com.example.ui.DawSlider(value = attack, onValueChange = { onAttackChange(it); com.example.audio.NativeAudioEngine.setSynthAttack(trackId, it) }, valueRange = 0.005f..4f, label = "A", valueDisplay = String.format("%.2fs", attack), accentColor = activeAccent, sliderSize = com.example.ui.SliderSize.VerticalMedium)
        com.example.ui.DawSlider(value = decay, onValueChange = { onDecayChange(it); com.example.audio.NativeAudioEngine.setSynthDecay(trackId, it) }, valueRange = 0.01f..4f, label = "D", valueDisplay = String.format("%.2fs", decay), accentColor = activeAccent, sliderSize = com.example.ui.SliderSize.VerticalMedium)
        com.example.ui.DawSlider(value = sustain, onValueChange = { onSustainChange(it); com.example.audio.NativeAudioEngine.setSynthSustain(trackId, it) }, valueRange = 0f..1f, label = "S", valueDisplay = String.format("%.2f", sustain), accentColor = activeAccent, sliderSize = com.example.ui.SliderSize.VerticalMedium)
        com.example.ui.DawSlider(value = release, onValueChange = { onReleaseChange(it); com.example.audio.NativeAudioEngine.setSynthRelease(trackId, it) }, valueRange = 0.01f..5f, label = "R", valueDisplay = String.format("%.2fs", release), accentColor = activeAccent, sliderSize = com.example.ui.SliderSize.VerticalMedium)
    }

    Spacer(modifier = Modifier.height(4.dp))

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(6.dp))
            .background(com.example.ui.theme.LoopixTheme.colors.background, RoundedCornerShape(6.dp))
    ) {
        val h = size.height
        val w = size.width
        if (h <= 8f || w <= 8f) return@Canvas
        
        val path = Path()

        val aW = (attack / 4f) * w * 0.25f
        val dW = (decay / 4f) * w * 0.25f
        val sH = (1f - sustain) * h * 0.7f + h * 0.15f
        val rW = (release / 5f) * w * 0.25f

        path.moveTo(4f, h - 4f)
        path.lineTo(aW.coerceIn(4f, w * 0.3f), 4f)
        path.lineTo((aW + dW).coerceIn(4f, w * 0.6f), sH)
        path.lineTo((w - rW).coerceIn(4f, w - 4f), sH)
        path.lineTo(w - 4f, h - 4f)

        drawPath(path, color = activeAccent, style = Stroke(width = 2.dp.toPx()))

        var playheadX = 4f
        var playheadY = h - 4f
        val isNotePlaying = activeVoiceState != com.example.plugins.synths.novasynth.dsp.ADSR.State.IDLE

        if (isNotePlaying) {
            when (activeVoiceState) {
                com.example.plugins.synths.novasynth.dsp.ADSR.State.ATTACK -> {
                    playheadX = 4f + (currentEnvVal * aW).coerceIn(0f, aW)
                    playheadY = h - 4f - (currentEnvVal * (h - 8f))
                }
                com.example.plugins.synths.novasynth.dsp.ADSR.State.DECAY -> {
                    val range = (1f - sustain).coerceAtLeast(0.01f)
                    val progress = ((1f - currentEnvVal) / range).coerceIn(0f, 1f)
                    playheadX = 4f + aW + progress * dW
                    playheadY = h - 4f - (currentEnvVal * (h - 8f))
                }
                com.example.plugins.synths.novasynth.dsp.ADSR.State.SUSTAIN -> {
                    playheadX = 4f + aW + dW + 0.5f * (w - rW - aW - dW - 4f)
                    playheadY = sH
                }
                com.example.plugins.synths.novasynth.dsp.ADSR.State.RELEASE -> {
                    val progress = if (sustain > 0f) (1f - (currentEnvVal / sustain)).coerceIn(0f, 1f) else 1f
                    playheadX = w - rW + progress * rW
                    playheadY = h - 4f - (currentEnvVal * (h - 8f))
                }
                else -> {
                    playheadX = 4f
                    playheadY = h - 4f
                }
            }

            drawCircle(
                color = activeAccent.copy(alpha = 0.4f),
                radius = 6.dp.toPx(),
                center = Offset(playheadX, playheadY)
            )
            drawCircle(
                color = activeAccent,
                radius = 3.dp.toPx(),
                center = Offset(playheadX, playheadY)
            )
        }
    }
}

@Composable
fun MultiLfoControls(
    trackId: Int,
    synth: NovaSynth,
    onHUDUpdate: (String) -> Unit
) {
    var selectedLfo by remember { mutableIntStateOf(0) }
    
    val activeAccent = com.example.ui.theme.LocalTrackAccentColor.current
    
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("MODULATION LFO ${selectedLfo + 1}", color = activeAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.weight(1f))
        
        // Tab Selector
        Row(
            modifier = Modifier
                .height(22.dp)
                .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(4.dp))
                .background(com.example.ui.theme.LoopixTheme.colors.surfaceHeader, RoundedCornerShape(4.dp))
                .clip(RoundedCornerShape(4.dp))
        ) {
            for (i in 0..3) {
                val isSel = selectedLfo == i
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .fillMaxHeight()
                        .background(if (isSel) activeAccent else Color.Transparent)
                        .clickable { selectedLfo = i },
                    contentAlignment = Alignment.Center
                ) {
                    Text("LFO ${i+1}", color = if (isSel) Color.White else com.example.ui.theme.LoopixTheme.colors.textSecondary, fontSize = 7.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    
    Spacer(modifier = Modifier.height(4.dp))
    
    val num = selectedLfo + 1
    var rate = synth.getParameterValue("lfo_${num}_rate")
    var wave = synth.getParameterValue("lfo_${num}_wave")
    var sync = synth.getParameterValue("lfo_${num}_sync")
    var phase = synth.getParameterValue("lfo_${num}_phase")
    var mode = synth.getParameterValue("lfo_${num}_mode")
    var fade = synth.getParameterValue("lfo_${num}_fade")
    var bipolar = synth.getParameterValue("lfo_${num}_bipolar")
    
    // Waveform Selector
    val waves = listOf("SINE", "TRI", "SAW \u2191", "SAW \u2193", "SQUARE", "RAND", "S&H")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(6.dp))
            .background(com.example.ui.theme.LoopixTheme.colors.surfaceHeader, RoundedCornerShape(6.dp))
            .clip(RoundedCornerShape(6.dp))
    ) {
        waves.forEachIndexed { idx, name ->
            val isSel = wave.toInt() == idx
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(if (isSel) activeAccent else Color.Transparent)
                    .clickable {
                        wave = idx.toFloat()
                        synth.parameters["lfo_${num}_wave"]?.value = idx.toFloat()
                        com.example.audio.NativeAudioEngine.setSynthLfoParam(trackId, selectedLfo, 1, idx.toFloat())
                        onHUDUpdate("LFO $num WAVE: $name")
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(name, color = if (isSel) Color.White else com.example.ui.theme.LoopixTheme.colors.textSecondary, fontSize = 7.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
    
    Spacer(modifier = Modifier.height(6.dp))
    
    // Main Knobs
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        RotaryKnob(value = rate, onValueChange = { 
            rate = it
            synth.parameters["lfo_${num}_rate"]?.value = it
            com.example.audio.NativeAudioEngine.setSynthLfoParam(trackId, selectedLfo, 0, it)
        }, valueRange = 0.01f..100f, label = "RATE", valueDisplay = String.format("%.2fHz", rate), accentColor = activeAccent, defaultValue = 5.0f, modifier = Modifier.size(42.dp), onHUDUpdate = onHUDUpdate)
        
        RotaryKnob(value = phase, onValueChange = { 
            phase = it
            synth.parameters["lfo_${num}_phase"]?.value = it
            com.example.audio.NativeAudioEngine.setSynthLfoParam(trackId, selectedLfo, 4, it)
        }, valueRange = 0f..360f, label = "PHASE", valueDisplay = String.format("%.0f°", phase), accentColor = activeAccent, defaultValue = 0f, modifier = Modifier.size(42.dp), onHUDUpdate = onHUDUpdate)
        
        RotaryKnob(value = fade, onValueChange = { 
            fade = it
            synth.parameters["lfo_${num}_fade"]?.value = it
            com.example.audio.NativeAudioEngine.setSynthLfoParam(trackId, selectedLfo, 6, it)
        }, valueRange = 0f..5f, label = "FADE IN", valueDisplay = String.format("%.2fs", fade), accentColor = activeAccent, defaultValue = 0f, modifier = Modifier.size(42.dp), onHUDUpdate = onHUDUpdate)
    }
    
    Spacer(modifier = Modifier.height(4.dp))
    
    // Mini Switches
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        val modes = listOf("FREE", "NOTE", "LEGATO")
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(4.dp))
                .clip(RoundedCornerShape(4.dp))
        ) {
            modes.forEachIndexed { idx, name ->
                val isSel = mode.toInt() == idx
                Box(
                    modifier = Modifier
                        .height(20.dp).padding(horizontal = 8.dp)
                        .background(if (isSel) activeAccent else com.example.ui.theme.LoopixTheme.colors.surfaceHeader)
                        .clickable {
                            mode = idx.toFloat()
                            synth.parameters["lfo_${num}_mode"]?.value = mode
                            com.example.audio.NativeAudioEngine.setSynthLfoParam(trackId, selectedLfo, 5, mode)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(name, color = if (isSel) Color.White else com.example.ui.theme.LoopixTheme.colors.textSecondary, fontSize = 7.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(4.dp))
                .clip(RoundedCornerShape(4.dp))
        ) {
            val isBipolar = bipolar > 0.5f
            Box(
                modifier = Modifier
                    .height(20.dp).padding(horizontal = 8.dp)
                    .background(if (isBipolar) activeAccent else com.example.ui.theme.LoopixTheme.colors.surfaceHeader)
                    .clickable {
                        bipolar = if (isBipolar) 0f else 1f
                        synth.parameters["lfo_${num}_bipolar"]?.value = bipolar
                        com.example.audio.NativeAudioEngine.setSynthLfoParam(trackId, selectedLfo, 7, bipolar)
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(if (isBipolar) "BIPOLAR" else "UNIPOLAR", color = if (isBipolar) Color.White else com.example.ui.theme.LoopixTheme.colors.textSecondary, fontSize = 7.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun StudioFxPage(
    trackId: Int, 
    synth: NovaSynth,
    visualState: FloatArray?,
    onHUDUpdate: (String) -> Unit
) {
    var orderTrigger by remember(trackId) { mutableIntStateOf(0) }
    val dummy = orderTrigger // force recompose when order changes
    
    val fxOrderArray = IntArray(16)
    for (i in 0..15) {
        fxOrderArray[i] = synth.parameters["fx_order_$i"]?.value?.toInt() ?: 0
    }

    // Available modules that aren't in the chain yet
    val availableModules = (1..13).filter { !fxOrderArray.contains(it) }

    val moduleNames = mapOf(
        1 to "DISTORTION", 2 to "CHORUS", 3 to "DELAY", 4 to "REVERB",
        5 to "PHASER", 6 to "FLANGER", 7 to "STEREO WIDENER", 8 to "EQ",
        9 to "COMPRESSOR", 10 to "TAPE SATURATION", 11 to "BIT CRUSHER",
        12 to "RING MODULATOR", 13 to "FILTER FX"
    )

    val moduleParams = mapOf(
        1 to listOf("distortion_mix" to "MIX", "distortion_drive" to "DRIVE"),
        2 to listOf("chorus_mix" to "MIX", "chorus_depth" to "DEPTH", "chorus_rate" to "RATE"),
        3 to listOf("delay_mix" to "MIX", "delay_feedback" to "FBACK"),
        4 to listOf("reverb_mix" to "MIX", "reverb_decay" to "DECAY"),
        5 to listOf("phaser_mix" to "MIX", "phaser_rate" to "RATE", "phaser_depth" to "DEPTH", "phaser_feedback" to "FBACK"),
        6 to listOf("flanger_mix" to "MIX", "flanger_rate" to "RATE", "flanger_depth" to "DEPTH", "flanger_feedback" to "FBACK"),
        7 to listOf("widener_width" to "WIDTH", "widener_mid" to "MID", "widener_side" to "SIDE"),
        8 to listOf("eq_mix" to "MIX", "eq_low" to "LOW", "eq_mid" to "MID", "eq_high" to "HIGH"),
        9 to listOf("comp_threshold" to "THRESH", "comp_ratio" to "RATIO", "comp_attack" to "ATTACK", "comp_release" to "RELEASE"),
        10 to listOf("tape_drive" to "DRIVE"),
        11 to listOf("bitcrush_mix" to "MIX", "bitcrush_depth" to "DEPTH", "bitcrush_rate" to "RATE"),
        12 to listOf("ringmod_mix" to "MIX", "ringmod_freq" to "FREQ", "ringmod_depth" to "DEPTH"),
        13 to listOf("filterfx_mix" to "MIX", "filterfx_cutoff" to "CUTOFF", "filterfx_res" to "RES")
    )

    fun swapFx(idx1: Int, idx2: Int) {
        if (idx1 in 0..15 && idx2 in 0..15) {
            val temp = fxOrderArray[idx1]
            fxOrderArray[idx1] = fxOrderArray[idx2]
            fxOrderArray[idx2] = temp
            for (i in 0..15) synth.parameters["fx_order_$i"]?.value = fxOrderArray[i].toFloat()
            com.example.audio.NativeAudioEngine.syncSynthToNative(trackId, synth)
            orderTrigger++
        }
    }

    fun addFx(fxId: Int) {
        for (i in 0..15) {
            if (fxOrderArray[i] == 0) {
                fxOrderArray[i] = fxId
                synth.parameters["fx_order_$i"]?.value = fxId.toFloat()
                com.example.audio.NativeAudioEngine.syncSynthToNative(trackId, synth)
                orderTrigger++
                break
            }
        }
    }

    fun removeFx(index: Int) {
        fxOrderArray[index] = 0
        // compact array
        val newArr = IntArray(16)
        var writer = 0
        for (i in 0..15) {
            if (fxOrderArray[i] != 0) {
                newArr[writer++] = fxOrderArray[i]
            }
        }
        for (i in 0..15) {
            synth.parameters["fx_order_$i"]?.value = newArr[i].toFloat()
        }
        com.example.audio.NativeAudioEngine.syncSynthToNative(trackId, synth)
        orderTrigger++
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("STUDIO EFFECTS UNIT", color = com.example.ui.theme.LocalTrackAccentColor.current, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            
            // Add FX Dropdown
            var showAddMenu by remember { mutableStateOf(false) }
            if (availableModules.isNotEmpty()) {
                Box {
                    Button(
                        onClick = { showAddMenu = true },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.height(24.dp)
                    ) {
                        Text("+ Add Mod", fontSize = 10.sp, color = com.example.ui.theme.LocalTrackAccentColor.current)
                    }
                    DropdownMenu(expanded = showAddMenu, onDismissRequest = { showAddMenu = false }) {
                        availableModules.forEach { modId ->
                            DropdownMenuItem(
                                text = { Text(moduleNames[modId] ?: "Unknown", fontSize = 11.sp) },
                                onClick = {
                                    addFx(modId)
                                    showAddMenu = false
                                }
                            )
                        }
                    }
                }
            }
        }

        // Render FX in order
        for (i in 0..15) {
            val fxId = fxOrderArray[i]
            if (fxId != 0) {
                val moduleName = moduleNames[fxId] ?: "UNKNOWN FX"
                val paramsList = moduleParams[fxId] ?: emptyList()
                
                FxCardWrapper(
                    title = "[$i] $moduleName",
                    isActive = synth.parameters[paramsList.firstOrNull()?.first ?: ""]?.value ?: 0f > 0.01f,
                    onMoveUp = { if (i > 0) swapFx(i, i - 1) },
                    onMoveDown = { if (i < 15) swapFx(i, i + 1) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.weight(1f)) {
                            GenericFxKnobRow(paramsList, synth, trackId, onHUDUpdate)
                        }
                        // Remove button
                        Text("X", color = Color.Red, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp).clickable { removeFx(i) })
                    }
                }
            }
        }
    }
}

@Composable
fun DistortionCard(
    mix: Float,
    onMixChange: (Float) -> Unit,
    drive: Float,
    onDriveChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onHUDUpdate: (String) -> Unit
) {
    val activeAccent = com.example.ui.theme.LocalTrackAccentColor.current
    Column(
        modifier = modifier
            .background(com.example.ui.theme.LoopixTheme.colors.panelBackground, RoundedCornerShape(8.dp))
            .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(8.dp))
            .padding(6.dp)
    ) {
        Text("DISTORTION", color = activeAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            RotaryKnob(value = mix, onValueChange = onMixChange, valueRange = 0f..1f, label = "MIX", valueDisplay = "${(mix * 100).toInt()}%", accentColor = activeAccent, defaultValue = 0f, modifier = Modifier.size(46.dp), onHUDUpdate = onHUDUpdate)
            RotaryKnob(value = drive, onValueChange = onDriveChange, valueRange = 1f..10f, label = "DRIVE", valueDisplay = String.format("%.1fx", drive), accentColor = activeAccent, defaultValue = 2f, modifier = Modifier.size(46.dp), onHUDUpdate = onHUDUpdate)
        }
    }
}

@Composable
fun ChorusCard(
    mix: Float,
    onMixChange: (Float) -> Unit,
    rate: Float,
    onRateChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onHUDUpdate: (String) -> Unit
) {
    val activeAccent = com.example.ui.theme.LocalTrackAccentColor.current
    Column(
        modifier = modifier
            .background(com.example.ui.theme.LoopixTheme.colors.panelBackground, RoundedCornerShape(8.dp))
            .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(8.dp))
            .padding(6.dp)
    ) {
        Text("CHORUS", color = activeAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            RotaryKnob(value = mix, onValueChange = onMixChange, valueRange = 0f..1f, label = "MIX", valueDisplay = "${(mix * 100).toInt()}%", accentColor = activeAccent, defaultValue = 0f, modifier = Modifier.size(46.dp), onHUDUpdate = onHUDUpdate)
            RotaryKnob(value = rate, onValueChange = onRateChange, valueRange = 0.1f..5f, label = "RATE", valueDisplay = String.format("%.1fHz", rate), accentColor = activeAccent, defaultValue = 1f, modifier = Modifier.size(46.dp), onHUDUpdate = onHUDUpdate)
        }
    }
}

@Composable
fun DelayCard(
    mix: Float,
    onMixChange: (Float) -> Unit,
    feedback: Float,
    onFeedbackChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onHUDUpdate: (String) -> Unit
) {
    val activeAccent = com.example.ui.theme.LocalTrackAccentColor.current
    Column(
        modifier = modifier
            .background(com.example.ui.theme.LoopixTheme.colors.panelBackground, RoundedCornerShape(8.dp))
            .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(8.dp))
            .padding(6.dp)
    ) {
        Text("DELAY", color = activeAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            RotaryKnob(value = mix, onValueChange = onMixChange, valueRange = 0f..1f, label = "MIX", valueDisplay = "${(mix * 100).toInt()}%", accentColor = activeAccent, defaultValue = 0f, modifier = Modifier.size(46.dp), onHUDUpdate = onHUDUpdate)
            RotaryKnob(value = feedback, onValueChange = onFeedbackChange, valueRange = 0f..0.95f, label = "FBACK", valueDisplay = "${(feedback * 100).toInt()}%", accentColor = activeAccent, defaultValue = 0.4f, modifier = Modifier.size(46.dp), onHUDUpdate = onHUDUpdate)
        }
    }
}

@Composable
fun ReverbCard(
    mix: Float,
    onMixChange: (Float) -> Unit,
    decay: Float,
    onDecayChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onHUDUpdate: (String) -> Unit
) {
    val activeAccent = com.example.ui.theme.LocalTrackAccentColor.current
    Column(
        modifier = modifier
            .background(com.example.ui.theme.LoopixTheme.colors.panelBackground, RoundedCornerShape(8.dp))
            .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(8.dp))
            .padding(6.dp)
    ) {
        Text("REVERB", color = activeAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            RotaryKnob(value = mix, onValueChange = onMixChange, valueRange = 0f..1f, label = "MIX", valueDisplay = "${(mix * 100).toInt()}%", accentColor = activeAccent, defaultValue = 0f, modifier = Modifier.size(46.dp), onHUDUpdate = onHUDUpdate)
            RotaryKnob(value = decay, onValueChange = onDecayChange, valueRange = 0.1f..5f, label = "DECAY", valueDisplay = String.format("%.1fs", decay), accentColor = activeAccent, defaultValue = 1.5f, modifier = Modifier.size(46.dp), onHUDUpdate = onHUDUpdate)
        }
    }
}

@Composable
fun ModMatrixPage(trackId: Int, synth: NovaSynth, visualState: FloatArray?) {
    var glideTime by remember(trackId) { mutableStateOf(synth.parameters["glide_time"]?.value ?: 0f) }
    var playModeIsMono by remember(trackId) { mutableStateOf(synth.parameters["play_mode_mono"]?.value ?: 1f) }
    var legatoEnabled by remember(trackId) { mutableStateOf(synth.parameters["legato_enabled"]?.value ?: 1f) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth > 650.dp

        if (isWide) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Column(modifier = Modifier.weight(1.1f)) {
                    ModMatrixRoutings(trackId, synth)
                }
                Column(modifier = Modifier.weight(0.9f)) {
                    VoiceSettingsSection(trackId, synth, glideTime, { glideTime = it }, playModeIsMono, { playModeIsMono = it }, legatoEnabled, { legatoEnabled = it })
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ModMatrixRoutings(trackId, synth)
                VoiceSettingsSection(trackId, synth, glideTime, { glideTime = it }, playModeIsMono, { playModeIsMono = it }, legatoEnabled, { legatoEnabled = it })
            }
        }
    }
}

@Composable
fun ModMatrixRoutings(
    trackId: Int,
    synth: NovaSynth
) {
    val activeAccent = com.example.ui.theme.LocalTrackAccentColor.current
    val modMatrix = synth.modMatrix
    
    // We observe all routes by holding them in state to allow dynamic addition
    var routesTrigger by remember(trackId) { mutableIntStateOf(0) }
    
    val sources = listOf(
        Pair(com.example.plugins.synths.novasynth.modulation.ModMatrix.SRC_LFO, "LFO 1"),
        Pair(com.example.plugins.synths.novasynth.modulation.ModMatrix.SRC_LFO2, "LFO 2"),
        Pair(com.example.plugins.synths.novasynth.modulation.ModMatrix.SRC_LFO3, "LFO 3"),
        Pair(com.example.plugins.synths.novasynth.modulation.ModMatrix.SRC_LFO4, "LFO 4"),
        Pair(com.example.plugins.synths.novasynth.modulation.ModMatrix.SRC_AMP_ENV, "Amp Env"),
        Pair(com.example.plugins.synths.novasynth.modulation.ModMatrix.SRC_ENV, "Filter Env"),
        Pair(com.example.plugins.synths.novasynth.modulation.ModMatrix.SRC_MOD_ENV, "Mod Env"),
        Pair(com.example.plugins.synths.novasynth.modulation.ModMatrix.SRC_VELOCITY, "Velocity"),
        Pair(com.example.plugins.synths.novasynth.modulation.ModMatrix.SRC_MOD_WHEEL, "Mod Wheel"),
        Pair(10, "Macro 1"),
        Pair(11, "Macro 2"),
        Pair(12, "Macro 3"),
        Pair(13, "Macro 4")
    )
    
    val destinations = listOf(
        Pair(com.example.plugins.synths.novasynth.modulation.ModMatrix.DST_PITCH, "Pitch"),
        Pair(com.example.plugins.synths.novasynth.modulation.ModMatrix.DST_CUTOFF, "Filter Cutoff"),
        Pair(com.example.plugins.synths.novasynth.modulation.ModMatrix.DST_RESONANCE, "Resonance"),
        Pair(com.example.plugins.synths.novasynth.modulation.ModMatrix.DST_PAN, "Pan"),
        Pair(com.example.plugins.synths.novasynth.modulation.ModMatrix.DST_VOLUME, "Volume"),
        Pair(com.example.plugins.synths.novasynth.modulation.ModMatrix.DST_OSC_A_PITCH, "Osc A Pitch"),
        Pair(com.example.plugins.synths.novasynth.modulation.ModMatrix.DST_OSC_B_PITCH, "Osc B Pitch"),
        Pair(com.example.plugins.synths.novasynth.modulation.ModMatrix.DST_OSC_A_LEVEL, "Osc A Level"),
        Pair(com.example.plugins.synths.novasynth.modulation.ModMatrix.DST_OSC_B_LEVEL, "Osc B Level"),
        
        Pair(22, "Distortion Drive"),
        Pair(23, "Distortion Mix"),
        Pair(24, "Chorus Rate"),
        Pair(25, "Chorus Depth"),
        Pair(26, "Chorus Mix"),
        Pair(27, "Delay Feedback"),
        Pair(28, "Delay Mix"),
        Pair(29, "Reverb Decay"),
        Pair(30, "Reverb Mix"),
        Pair(31, "Phaser Rate"),
        Pair(32, "Phaser Depth"),
        Pair(33, "Phaser Mix"),
        Pair(34, "Phaser Feedback"),
        Pair(35, "Flanger Rate"),
        Pair(36, "Flanger Depth"),
        Pair(37, "Flanger Mix"),
        Pair(38, "Flanger Feedback"),
        Pair(39, "Stereo Width"),
        Pair(40, "EQ Low"),
        Pair(41, "EQ Mid"),
        Pair(42, "EQ High"),
        Pair(43, "Comp Threshold"),
        Pair(44, "Comp Ratio"),
        Pair(45, "Tape Drive"),
        Pair(47, "Bitcrush Mix"),
        Pair(48, "Bitcrush Rate"),
        Pair(49, "RingMod Freq"),
        Pair(50, "RingMod Mix"),
        Pair(51, "FilterFX Cutoff"),
        Pair(52, "FilterFX Res"),
        Pair(53, "FilterFX Mix")
    )

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("MODULATION ROUTINGS", color = activeAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Button(
            onClick = { 
                modMatrix.setRoute(sources[0].first, destinations[0].first, 0f)
                synth.syncToNativeEngine()
                routesTrigger++ 
            }, 
            colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier.height(24.dp)
        ) {
            Text("+ Add Route", fontSize = 10.sp, color = activeAccent)
        }
    }
    
    Spacer(modifier = Modifier.height(6.dp))

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Force recomposition
        val dummy = routesTrigger
        
        modMatrix.routes.forEachIndexed { index, route ->
            var sourceExpanded by remember { mutableStateOf(false) }
            var destExpanded by remember { mutableStateOf(false) }
            
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(6.dp))
                    .background(com.example.ui.theme.LoopixTheme.colors.panelBackground, RoundedCornerShape(6.dp))
                    .padding(6.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    // Source Selector
                    Box {
                        Text(
                            text = sources.find { it.first == route.source }?.second ?: "Source", 
                            color = com.example.ui.theme.LoopixTheme.colors.textPrimary, 
                            fontSize = 11.sp, 
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { sourceExpanded = true }
                        )
                        DropdownMenu(expanded = sourceExpanded, onDismissRequest = { sourceExpanded = false }) {
                            sources.forEach { (srcId, srcName) ->
                                DropdownMenuItem(
                                    text = { Text(srcName, fontSize=11.sp) }, 
                                    onClick = { 
                                        route.amount = 0f
                                        modMatrix.routes[index] = route.copy(source = srcId)
                                        synth.syncToNativeEngine()
                                        routesTrigger++
                                        sourceExpanded = false 
                                    }
                                )
                            }
                        }
                    }
                    
                    Text("→", color = activeAccent, fontSize = 12.sp)

                    // Destination Selector
                    Box {
                        Text(
                            text = destinations.find { it.first == route.destination }?.second ?: "Destination", 
                            color = com.example.ui.theme.LoopixTheme.colors.textPrimary, 
                            fontSize = 11.sp, 
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { destExpanded = true }
                        )
                        DropdownMenu(expanded = destExpanded, onDismissRequest = { destExpanded = false }) {
                            destinations.forEach { (dstId, dstName) ->
                                DropdownMenuItem(
                                    text = { Text(dstName, fontSize=11.sp) }, 
                                    onClick = { 
                                        route.amount = 0f
                                        modMatrix.routes[index] = route.copy(destination = dstId)
                                        synth.syncToNativeEngine()
                                        routesTrigger++
                                        destExpanded = false 
                                    }
                                )
                            }
                        }
                    }
                    
                    Text("${(route.amount * 100).toInt()}%", color = activeAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    
                    // Remove button
                    Box(modifier = Modifier.clickable {
                        modMatrix.routes.removeAt(index)
                        synth.syncToNativeEngine()
                        routesTrigger++
                    }) {
                        Text("X", color = Color.Red, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                
                Slider(
                    value = route.amount,
                    onValueChange = { newAmt ->
                        modMatrix.routes[index].amount = newAmt
                    },
                    onValueChangeFinished = {
                        synth.syncToNativeEngine()
                        routesTrigger++
                    },
                    valueRange = -1f..1f,
                    colors = SliderDefaults.colors(activeTrackColor = activeAccent, thumbColor = activeAccent),
                    modifier = Modifier.height(24.dp)
                )
            }
        }
    }
}

@Composable
fun VoiceSettingsSection(
    trackId: Int,
    synth: NovaSynth,
    glideTime: Float,
    onGlideTimeChange: (Float) -> Unit,
    playModeIsMono: Float,
    onPlayModeMonoChange: (Float) -> Unit,
    legatoEnabled: Float,
    onLegatoEnabledChange: (Float) -> Unit
) {
    val activeAccent = com.example.ui.theme.LocalTrackAccentColor.current
    Text("VOICE SETTINGS & GLIDE", color = activeAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    Spacer(modifier = Modifier.height(6.dp))

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(8.dp))
            .background(com.example.ui.theme.LoopixTheme.colors.panelBackground, RoundedCornerShape(8.dp))
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RotaryKnob(
            value = glideTime,
            onValueChange = {
                onGlideTimeChange(it)
                if (synth.parameters["glide_time"] == null) {
                    synth.parameters["glide_time"] = com.example.plugins.synths.novasynth.PluginParameter("Glide Time", 0f, 1f, 0f)
                }
                synth.parameters["glide_time"]?.value = it
                com.example.audio.NativeAudioEngine.setSynthGlideTime(trackId, it)
            },
            valueRange = 0f..1f,
            label = "PORTAMENTO",
            valueDisplay = if (glideTime == 0f) "OFF" else String.format("%.2fs", glideTime),
            accentColor = activeAccent,
            defaultValue = 0f,
            modifier = Modifier.size(46.dp)
        )

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(4.dp))
                    .clip(RoundedCornerShape(4.dp))
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(if (playModeIsMono == 1f) activeAccent else Color.Transparent)
                        .clickable {
                            onPlayModeMonoChange(1f)
                            if (synth.parameters["play_mode_mono"] == null) {
                                synth.parameters["play_mode_mono"] = com.example.plugins.synths.novasynth.PluginParameter("Play Mode Mono", 0f, 1f, 1f, isInt = true)
                            }
                            synth.parameters["play_mode_mono"]?.value = 1f
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("MONO", color = if (playModeIsMono == 1f) Color.Black else com.example.ui.theme.LoopixTheme.colors.textSecondary, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(if (playModeIsMono == 0f) activeAccent else Color.Transparent)
                        .clickable {
                            onPlayModeMonoChange(0f)
                            if (synth.parameters["play_mode_mono"] == null) {
                                synth.parameters["play_mode_mono"] = com.example.plugins.synths.novasynth.PluginParameter("Play Mode Mono", 0f, 1f, 1f, isInt = true)
                            }
                            synth.parameters["play_mode_mono"]?.value = 0f
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("POLY", color = if (playModeIsMono == 0f) Color.Black else com.example.ui.theme.LoopixTheme.colors.textSecondary, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("LEGATO", color = com.example.ui.theme.LoopixTheme.colors.textPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    Text("Glide overlapping only", color = com.example.ui.theme.LoopixTheme.colors.textSecondary, fontSize = 7.sp)
                }
                Switch(
                    checked = legatoEnabled == 1f,
                    onCheckedChange = {
                        val v = if (it) 1f else 0f
                        onLegatoEnabledChange(v)
                        if (synth.parameters["legato_enabled"] == null) {
                            synth.parameters["legato_enabled"] = com.example.plugins.synths.novasynth.PluginParameter("Legato Enabled", 0f, 1f, 1f, isInt = true)
                        }
                        synth.parameters["legato_enabled"]?.value = v
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = activeAccent, checkedTrackColor = activeAccent.copy(alpha = 0.4f)),
                    modifier = Modifier.scale(0.7f)
                )
            }
        }
    }
}

@Composable
fun MacrosPage(
    trackId: Int,
    synth: NovaSynth,
    visualState: FloatArray?,
    onHUDUpdate: (String) -> Unit
) {
    val activeAccent = com.example.ui.theme.LocalTrackAccentColor.current
    var selectedMacroIndex by remember { mutableStateOf(0) } // 0..7
    
    // Read macro parameters values dynamically
    var m1 = synth.getParameterValue("macro_1")
    var m2 = synth.getParameterValue("macro_2")
    var m3 = synth.getParameterValue("macro_3")
    var m4 = synth.getParameterValue("macro_4")
    var m5 = synth.getParameterValue("macro_5")
    var m6 = synth.getParameterValue("macro_6")
    var m7 = synth.getParameterValue("macro_7")
    var m8 = synth.getParameterValue("macro_8")

    // Re-read when active preset loads or page changes
    LaunchedEffect(trackId, synth) {
        m1 = synth.getParameterValue("macro_1")
        m2 = synth.getParameterValue("macro_2")
        m3 = synth.getParameterValue("macro_3")
        m4 = synth.getParameterValue("macro_4")
        m5 = synth.getParameterValue("macro_5")
        m6 = synth.getParameterValue("macro_6")
        m7 = synth.getParameterValue("macro_7")
        m8 = synth.getParameterValue("macro_8")
    }

    val macroValues = listOf(m1, m2, m3, m4, m5, m6, m7, m8)
    val setMacroValue: (Int, Float) -> Unit = { idx, value ->
        synth.setParameterValueNative("macro_${idx + 1}", value)
        when (idx) {
            0 -> m1 = value
            1 -> m2 = value
            2 -> m3 = value
            3 -> m4 = value
            4 -> m5 = value
            5 -> m6 = value
            6 -> m7 = value
            7 -> m8 = value
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Text("ASSIGNABLE MACRO CONTROLS", color = activeAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 2.dp))

        // Macros grid (2 rows of 4 knobs)
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (i in 0..3) {
                val isSel = selectedMacroIndex == i
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isSel) com.example.ui.theme.LoopixTheme.colors.surfaceHeader else com.example.ui.theme.LoopixTheme.colors.panelBackground)
                        .border(1.dp, if (isSel) activeAccent else com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(6.dp))
                        .clickable { selectedMacroIndex = i }
                        .padding(vertical = 4.dp, horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    RotaryKnob(
                        value = macroValues[i],
                        onValueChange = { setMacroValue(i, it) },
                        valueRange = 0f..1f,
                        label = "MACRO ${i + 1}",
                        valueDisplay = String.format("%.0f%%", macroValues[i] * 100f),
                        accentColor = activeAccent,
                        modifier = Modifier.size(46.dp),
                        onHUDUpdate = onHUDUpdate
                    )
                }
            }
        }
        
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (i in 4..7) {
                val isSel = selectedMacroIndex == i
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isSel) com.example.ui.theme.LoopixTheme.colors.surfaceHeader else com.example.ui.theme.LoopixTheme.colors.panelBackground)
                        .border(1.dp, if (isSel) activeAccent else com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(6.dp))
                        .clickable { selectedMacroIndex = i }
                        .padding(vertical = 4.dp, horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    RotaryKnob(
                        value = macroValues[i],
                        onValueChange = { setMacroValue(i, it) },
                        valueRange = 0f..1f,
                        label = "MACRO ${i + 1}",
                        valueDisplay = String.format("%.0f%%", macroValues[i] * 100f),
                        accentColor = activeAccent,
                        modifier = Modifier.size(46.dp),
                        onHUDUpdate = onHUDUpdate
                    )
                }
            }
        }

        // Selected Macro Assignments & Routing Matrix
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(6.dp))
                .background(com.example.ui.theme.LoopixTheme.colors.background)
                .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(6.dp))
                .padding(4.dp)
        ) {
            val routes = synth.macroRoutes[selectedMacroIndex]
            
            // Re-render trigger state to force redraw when matrix routes change
            var triggerRecomposition by remember { mutableStateOf(0) }
            val dummy = triggerRecomposition

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "MACRO ${selectedMacroIndex + 1} TARGET PARAMETERS",
                        color = com.example.ui.theme.LoopixTheme.colors.textPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                    
                    Text(
                        text = "+ ADD ROUTE",
                        color = activeAccent,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clickable {
                                val available = listOf("cutoff", "resonance", "reverb_mix", "delay_mix", "osc_a_vol", "osc_b_vol", "osc_b_detune", "drive")
                                val existingDests = routes.map { it.destParam }
                                val next = available.firstOrNull { it !in existingDests } ?: "cutoff"
                                routes.add(NovaSynth.MacroRoute(next, 0.5f))
                                triggerRecomposition++
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))

                if (routes.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No destinations mapped. Spin/Automate this macro in your DAW.", color = com.example.ui.theme.LoopixTheme.colors.textSecondary, fontSize = 9.sp)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(routes) { route ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(com.example.ui.theme.LoopixTheme.colors.surfaceHeader)
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.clickable {
                                        val d = listOf("cutoff", "resonance", "reverb_mix", "delay_mix", "osc_a_vol", "osc_b_vol", "osc_b_detune", "drive")
                                        val curIdx = d.indexOf(route.destParam)
                                        val nextIdx = (curIdx + 1) % d.size
                                        route.destParam = d[nextIdx]
                                        triggerRecomposition++
                                    }
                                ) {
                                    Text(
                                        text = route.destParam.uppercase().replace("_", " "),
                                        color = activeAccent,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("⇅", color = Color.Gray, fontSize = 8.sp)
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                                ) {
                                    Slider(
                                        value = route.amount,
                                        onValueChange = {
                                            route.amount = it
                                            triggerRecomposition++
                                        },
                                        valueRange = -1f..1f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = activeAccent,
                                            activeTrackColor = activeAccent,
                                            inactiveTrackColor = com.example.ui.theme.LoopixTheme.colors.border
                                        ),
                                        modifier = Modifier.weight(1f).scale(0.85f)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = String.format("%+d%%", (route.amount * 100).toInt()),
                                        color = Color.White,
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.width(32.dp)
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        routes.remove(route)
                                        triggerRecomposition++
                                    },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Text("✕", color = Color.Red, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PresetsPage(trackId: Int, synth: NovaSynth, onHUDUpdate: (String) -> Unit) {
    val activeAccent = com.example.ui.theme.LocalTrackAccentColor.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    
    // Clipboards
    val clipboardManager = androidx.compose.ui.platform.LocalClipboardManager.current

    // Init state / standard Init Patch configuration
    val initPatch = remember {
        SynthPreset(
            name = "Factory Init",
            category = "Init",
            parameters = mapOf(
                "osc_a_wave" to 1f, // Saw
                "osc_b_wave" to 1f,
                "osc_a_vol" to 0.8f,
                "osc_b_vol" to 0.0f,
                "sub_mix" to 0.0f,
                "noise_mix" to 0.0f,
                "cutoff" to 20000f,
                "resonance" to 0f,
                "filter_mode" to 0f,
                "drive" to 1f,
                "attack" to 0.01f,
                "decay" to 0.15f,
                "sustain" to 1.0f,
                "release" to 0.3f,
                "lfo_rate" to 2.0f,
                "lfo_depth" to 0.0f,
                "distortion_mix" to 0f,
                "chorus_mix" to 0f,
                "delay_mix" to 0f,
                "reverb_mix" to 0f,
                "widener_width" to 1f,
                "macro_1" to 0.0f,
                "macro_2" to 0.0f
            ),
            modRoutes = emptyList(),
            macroRoutes = emptyList(),
            author = "NovaSynth",
            description = "Factory Default State",
            tags = listOf("init", "default")
        )
    }

    // Dynamic Preference databases
    val prefs = remember { context.getSharedPreferences("novasynth_prefs", android.content.Context.MODE_PRIVATE) }
    var favorites by remember { 
        mutableStateOf(prefs.getStringSet("novasynth_favorites", emptySet()) ?: emptySet()) 
    }
    var recentPresets by remember {
        mutableStateOf(prefs.getString("novasynth_recent", "")?.split(",")?.filter { it.isNotEmpty() } ?: emptyList())
    }

    // Dynamic loading lists (Factory + Users)
    var userPresets by remember { mutableStateOf<List<SynthPreset>>(emptyList()) }
    
    fun reloadUserPresets() {
        coroutineScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val up = com.example.plugins.synths.novasynth.presets.PresetManager.loadUserPresets(context)
            withContext(kotlinx.coroutines.Dispatchers.Main) {
                userPresets = up
            }
        }
    }

    LaunchedEffect(trackId, synth) {
        reloadUserPresets()
    }

    val factoryPresets = synth.presetManager.presets
    val allPresets = listOf(initPatch) + factoryPresets + userPresets

    var selectedTabCategory by remember { mutableStateOf("All") }
    var searchQuery by remember { mutableStateOf("") }
    
    var selectedPresetName by remember(trackId) {
        mutableStateOf(synth.activePresetName)
    }

    // Popup and dialog controllers
    var showSaveDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var showRandomDialog by remember { mutableStateOf(false) }

    // Save variables
    var saveName by remember { mutableStateOf("") }
    var saveCat by remember { mutableStateOf("Bass") }
    var saveAuthor by remember { mutableStateOf("Producer") }
    var saveDesc by remember { mutableStateOf("Created on NovaSynth") }
    var saveTagsStr by remember { mutableStateOf("user, custom") }

    // Import text
    var importJsonStr by remember { mutableStateOf("") }

    // Randomize variables
    var randomMode by remember { mutableStateOf("Subtle") }

    // Computed filtered presets list
    val filteredPresets = allPresets.filter { preset ->
        val matchesCategory = when (selectedTabCategory) {
            "All" -> preset.category != "Init"
            "Favorites" -> favorites.contains(preset.name)
            "User" -> preset.isUser
            "Recently Used" -> recentPresets.contains(preset.name)
            else -> preset.category.equals(selectedTabCategory, ignoreCase = true)
        }
        val matchesSearch = preset.name.contains(searchQuery, ignoreCase = true) ||
                preset.category.contains(searchQuery, ignoreCase = true) ||
                preset.description.contains(searchQuery, ignoreCase = true) ||
                preset.tags.any { it.contains(searchQuery, ignoreCase = true) }
        
        matchesCategory && (searchQuery.isEmpty() || matchesSearch)
    }

    fun loadSelectedPreset(preset: SynthPreset) {
        selectedPresetName = preset.name
        
        coroutineScope.launch(kotlinx.coroutines.Dispatchers.Default) {
             synth.loadPreset(preset)
             withContext(kotlinx.coroutines.Dispatchers.Main) {
                 com.example.audio.NativeAudioEngine.syncSynthToNative(trackId, synth)
             }
        }

        // Add to recent list
        val rList = recentPresets.toMutableList()
        rList.remove(preset.name)
        rList.add(0, preset.name)
        val trimmed = rList.take(8)
        recentPresets = trimmed
        prefs.edit().putString("novasynth_recent", trimmed.joinToString(",")).apply()
    }

    fun loadNextPreset() {
        if (filteredPresets.isNotEmpty()) {
            val curIdx = filteredPresets.indexOfFirst { it.name == selectedPresetName }
            val nextIdx = if (curIdx == -1 || curIdx == filteredPresets.size - 1) 0 else curIdx + 1
            loadSelectedPreset(filteredPresets[nextIdx])
        }
    }

    fun loadPrevPreset() {
        if (filteredPresets.isNotEmpty()) {
            val curIdx = filteredPresets.indexOfFirst { it.name == selectedPresetName }
            val prevIdx = if (curIdx <= 0) filteredPresets.size - 1 else curIdx - 1
            loadSelectedPreset(filteredPresets[prevIdx])
        }
    }

    val toggleFavorite: (String) -> Unit = { name ->
        val next = favorites.toMutableSet()
        if (next.contains(name)) next.remove(name) else next.add(name)
        favorites = next
        prefs.edit().putStringSet("novasynth_favorites", next).apply()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // High Level Actions row (Init Preset, Randomize, Export/Import, Save)
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { loadSelectedPreset(initPatch) },
                colors = ButtonDefaults.buttonColors(containerColor = com.example.ui.theme.LoopixTheme.colors.surfaceHeader),
                shape = RoundedCornerShape(4.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                modifier = Modifier.weight(1f).height(28.dp)
            ) {
                Text("INIT PATCH", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.ExtraBold)
            }

            Button(
                onClick = { showRandomDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = activeAccent),
                shape = RoundedCornerShape(4.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                modifier = Modifier.weight(1f).height(28.dp)
            ) {
                Text("RANDOMIZE", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.ExtraBold)
            }

            Button(
                onClick = {
                    val currentPresetMap = HashMap<String, Float>()
                    synth.parameters.forEach { (k, v) -> currentPresetMap[k] = v.value }
                    
                    val mRoutes = ArrayList<SynthPreset.ModRouteData>()
                    synth.modMatrix.routes.forEach {
                        mRoutes.add(SynthPreset.ModRouteData(it.source, it.destination, it.amount))
                    }

                    val macRoutes = ArrayList<SynthPreset.MacroRouteData>()
                    for (mIdx in 0 until 8) {
                        synth.macroRoutes[mIdx].forEach {
                            macRoutes.add(SynthPreset.MacroRouteData(mIdx + 1, it.destParam, it.amount))
                        }
                    }

                    val presetToSave = SynthPreset(
                        name = "Custom Preset",
                        category = "User",
                        parameters = currentPresetMap,
                        modRoutes = mRoutes,
                        macroRoutes = macRoutes,
                        author = "User",
                        description = "Exported User Preset"
                    )
                    
                    val jsonStr = com.example.plugins.synths.novasynth.presets.PresetManager.toJson(presetToSave)
                    clipboardManager.setText(androidx.compose.ui.text.AnnotatedString(jsonStr))
                    onHUDUpdate("PRESET COPIED TO CLIPBOARD!")
                },
                colors = ButtonDefaults.buttonColors(containerColor = com.example.ui.theme.LoopixTheme.colors.surfaceHeader),
                shape = RoundedCornerShape(4.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                modifier = Modifier.weight(1f).height(28.dp)
            ) {
                Text("EXPORT", color = com.example.ui.theme.LoopixTheme.colors.textSecondary, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            }

            Button(
                onClick = { showImportDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = com.example.ui.theme.LoopixTheme.colors.surfaceHeader),
                shape = RoundedCornerShape(4.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                modifier = Modifier.weight(1f).height(28.dp)
            ) {
                Text("IMPORT", color = com.example.ui.theme.LoopixTheme.colors.textSecondary, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            }

            Button(
                onClick = { 
                    saveName = "My Sound " + (userPresets.size + 1)
                    showSaveDialog = true 
                },
                colors = ButtonDefaults.buttonColors(containerColor = activeAccent),
                shape = RoundedCornerShape(4.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                modifier = Modifier.weight(1.3f).height(28.dp)
            ) {
                Text("SAVE SOUND", color = Color.Black, fontSize = 8.sp, fontWeight = FontWeight.ExtraBold)
            }
        }

        // Search Bar & Chevrons Navigation Row
        Row(
            modifier = Modifier.fillMaxWidth().height(28.dp).padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Elegant Dark Search bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search patches...", color = Color.DarkGray, fontSize = 9.sp) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedContainerColor = com.example.ui.theme.LoopixTheme.colors.panelBackground,
                    unfocusedContainerColor = com.example.ui.theme.LoopixTheme.colors.panelBackground,
                    focusedBorderColor = activeAccent,
                    unfocusedBorderColor = com.example.ui.theme.LoopixTheme.colors.border
                ),
                textStyle = LocalTextStyle.current.copy(fontSize = 9.sp),
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.weight(1f).fillMaxHeight()
            )

            // Previous button chevron
            IconButton(
                onClick = { loadPrevPreset() },
                modifier = Modifier.size(32.dp).background(com.example.ui.theme.LoopixTheme.colors.panelBackground, RoundedCornerShape(4.dp))
            ) {
                Text("◀", color = com.example.ui.theme.LoopixTheme.colors.textSecondary, fontSize = 9.sp)
            }

            // Next button chevron
            IconButton(
                onClick = { loadNextPreset() },
                modifier = Modifier.size(32.dp).background(com.example.ui.theme.LoopixTheme.colors.panelBackground, RoundedCornerShape(4.dp))
            ) {
                Text("▶", color = com.example.ui.theme.LoopixTheme.colors.textSecondary, fontSize = 9.sp)
            }
        }

        // Horizontal Categories tabs scroll bar
        val categories = listOf("All", "Bass", "Lead", "Pad", "Pluck", "Ambient", "FX", "Keys", "Arp", "Wavetable", "Experimental", "Favorites", "User", "Recently Used")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            categories.forEach { cat ->
                val isSelCat = selectedTabCategory == cat
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (isSelCat) activeAccent else com.example.ui.theme.LoopixTheme.colors.panelBackground)
                        .clickable { selectedTabCategory = cat }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = cat.uppercase(),
                        color = if (isSelCat) Color.White else Color.Gray,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        // Large searchable scrolls content presets list
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (filteredPresets.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                        Text("No matching sounds found.", color = Color.Gray, fontSize = 10.sp)
                    }
                }
            } else {
                items(filteredPresets) { preset ->
                    val isSel = selectedPresetName == preset.name
                    val isFav = favorites.contains(preset.name)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isSel) com.example.ui.theme.LoopixTheme.colors.surfaceHeader else com.example.ui.theme.LoopixTheme.colors.panelBackground)
                            .border(1.dp, if (isSel) activeAccent else com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(6.dp))
                            .clickable { loadSelectedPreset(preset) }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = preset.name,
                                    color = if (isSel) activeAccent else com.example.ui.theme.LoopixTheme.colors.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "· " + preset.category.uppercase(),
                                    color = activeAccent,
                                    fontSize = 7.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            
                            if (preset.description.isNotEmpty()) {
                                Text(preset.description, color = Color.Gray, fontSize = 7.5.sp, maxLines = 1)
                            }
                            
                            if (preset.tags.isNotEmpty()) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.padding(top = 2.dp)
                                ) {
                                    preset.tags.take(3).forEach { tag ->
                                        Text(
                                            text = "#$tag",
                                            color = Color.DarkGray,
                                            fontSize = 7.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier
                                                .background(com.example.ui.theme.LoopixTheme.colors.surfaceHeader, RoundedCornerShape(2.dp))
                                                .padding(horizontal = 3.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Right side icons: Favorite star, Delete user presets
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // Favorite toggle button
                            IconButton(
                                onClick = { toggleFavorite(preset.name) },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Text(
                                    text = if (isFav) "★" else "☆",
                                    color = if (isFav) activeAccent else com.example.ui.theme.LoopixTheme.colors.textSecondary,
                                    fontSize = 13.sp
                                )
                            }

                            // Dynamic Delete user preset file
                            if (preset.isUser) {
                                IconButton(
                                    onClick = {
                                        com.example.plugins.synths.novasynth.presets.PresetManager.deleteUserPreset(context, preset.name)
                                        reloadUserPresets()
                                    },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Text("✕", color = Color.Red, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Modal dialogs templates
    // 1. Randomization dialog modes
    if (showRandomDialog) {
        AlertDialog(
            onDismissRequest = { showRandomDialog = false },
            containerColor = com.example.ui.theme.LoopixTheme.colors.background,
            confirmButton = {
                Button(
                    onClick = {
                        synth.randomizePatch(randomMode)
                        com.example.audio.NativeAudioEngine.syncSynthToNative(trackId, synth)
                        showRandomDialog = false
                        onHUDUpdate("RANDOMIZED ($randomMode)!")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = activeAccent)
                ) {
                    Text("Randomize", color = Color.White)
                }
            },
            dismissButton = {
                Button(
                    onClick = { showRandomDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent)
                ) {
                    Text("Cancel", color = Color.Gray)
                }
            },
            title = { Text("Randomize Sound Patch", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("Select a mutation mode:", color = Color.Gray, fontSize = 9.sp, modifier = Modifier.padding(bottom = 2.dp))
                    listOf("Subtle", "Aggressive", "Modulation Only", "FX Only").forEach { m ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { randomMode = m }
                                .padding(vertical = 4.dp)
                        ) {
                            RadioButton(
                                selected = randomMode == m,
                                onClick = { randomMode = m },
                                colors = RadioButtonDefaults.colors(selectedColor = activeAccent)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(m, color = Color.White, fontSize = 10.sp)
                        }
                    }
                }
            }
        )
    }

    // 2. Import dialog
    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            containerColor = com.example.ui.theme.LoopixTheme.colors.background,
            confirmButton = {
                Button(
                    onClick = {
                        try {
                            val preset = com.example.plugins.synths.novasynth.presets.PresetManager.fromJson(importJsonStr)
                            loadSelectedPreset(preset)
                            showImportDialog = false
                            onHUDUpdate("PRESET IMPORTED SUCCESSFULLY!")
                        } catch (e: Exception) {
                            onHUDUpdate("IMPORT FAILED: INVALID JSON")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = activeAccent)
                ) {
                    Text("Import", color = Color.Black)
                }
            },
            dismissButton = {
                Button(
                    onClick = { showImportDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent)
                ) {
                    Text("Cancel", color = Color.Gray)
                }
            },
            title = { Text("Import Sound Preset JSON", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("Paste preset JSON string here:", color = Color.Gray, fontSize = 9.sp, modifier = Modifier.padding(bottom = 2.dp))
                    OutlinedTextField(
                        value = importJsonStr,
                        onValueChange = { importJsonStr = it },
                        modifier = Modifier.fillMaxWidth().height(100.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = activeAccent
                        ),
                        textStyle = LocalTextStyle.current.copy(fontSize = 8.sp)
                    )
                }
            }
        )
    }

    // 3. User Preset Save dialog
    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            containerColor = com.example.ui.theme.LoopixTheme.colors.background,
            confirmButton = {
                Button(
                    onClick = {
                        val currentPresetMap = HashMap<String, Float>()
                        synth.parameters.forEach { (k, v) -> currentPresetMap[k] = v.value }
                        
                        val mRoutes = ArrayList<SynthPreset.ModRouteData>()
                        synth.modMatrix.routes.forEach {
                            mRoutes.add(SynthPreset.ModRouteData(it.source, it.destination, it.amount))
                        }

                        val macRoutes = ArrayList<SynthPreset.MacroRouteData>()
                        for (mIdx in 0 until 8) {
                            synth.macroRoutes[mIdx].forEach {
                                macRoutes.add(SynthPreset.MacroRouteData(mIdx + 1, it.destParam, it.amount))
                            }
                        }

                        val tagsList = saveTagsStr.split(",").map { it.trim() }.filter { it.isNotEmpty() }

                        val userPreset = SynthPreset(
                            name = saveName,
                            category = saveCat,
                            parameters = currentPresetMap,
                            modRoutes = mRoutes,
                            macroRoutes = macRoutes,
                            author = saveAuthor,
                            description = saveDesc,
                            tags = tagsList,
                            isUser = true,
                            creationDate = "2026-05-27"
                        )
                        
                        com.example.plugins.synths.novasynth.presets.PresetManager.saveUserPreset(context, userPreset)
                        reloadUserPresets()
                        loadSelectedPreset(userPreset)
                        showSaveDialog = false
                        onHUDUpdate("PRESET SAVED!")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = activeAccent)
                ) {
                    Text("Save Preset", color = Color.Black)
                }
            },
            dismissButton = {
                Button(
                    onClick = { showSaveDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent)
                ) {
                    Text("Cancel", color = Color.Gray)
                }
            },
            title = { Text("Save Active Sound Preset", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text("Preset Name", color = Color.Gray, fontSize = 8.sp)
                    OutlinedTextField(
                        value = saveName,
                        onValueChange = { saveName = it },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, focusedBorderColor = activeAccent)
                    )
                    Spacer(modifier = Modifier.height(4.dp))

                    Text("Category", color = Color.Gray, fontSize = 8.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        listOf("Bass", "Lead", "Pad", "Pluck", "Ambient", "FX", "Keys", "Arp", "Wavetable", "Experimental").forEach { s ->
                            val isSelS = saveCat == s
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (isSelS) activeAccent else com.example.ui.theme.LoopixTheme.colors.surfaceHeader)
                                    .clickable { saveCat = s }
                                    .padding(vertical = 4.dp, horizontal = 6.dp)
                            ) {
                                Text(s, color = if (isSelS) Color.Black else Color.White, fontSize = 8.sp)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))

                    Text("Author", color = Color.Gray, fontSize = 8.sp)
                    OutlinedTextField(
                        value = saveAuthor,
                        onValueChange = { saveAuthor = it },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, focusedBorderColor = activeAccent)
                    )
                    Spacer(modifier = Modifier.height(4.dp))

                    Text("Description", color = Color.Gray, fontSize = 8.sp)
                    OutlinedTextField(
                        value = saveDesc,
                        onValueChange = { saveDesc = it },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, focusedBorderColor = activeAccent)
                    )
                    Spacer(modifier = Modifier.height(4.dp))

                    Text("Tags (comma separated)", color = Color.Gray, fontSize = 8.sp)
                    OutlinedTextField(
                        value = saveTagsStr,
                        onValueChange = { saveTagsStr = it },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, focusedBorderColor = activeAccent)
                    )
                }
            }
        )
    }
}

@Composable
fun MasterVisualizerUI(visualState: FloatArray, accentColor: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(com.example.ui.theme.LoopixTheme.colors.surfaceHeader, RoundedCornerShape(6.dp))
            .border(1.dp, com.example.ui.theme.LoopixTheme.colors.border, RoundedCornerShape(6.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // OSCILLOSCOPE PANEL
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(4.dp))
                .background(com.example.ui.theme.LoopixTheme.colors.background)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                
                // Draw grid
                drawLine(color = accentColor.copy(alpha = 0.2f), start = Offset(0f, h/2), end = Offset(w, h/2), strokeWidth = 1f)
                
                // Read osc data
                if (visualState.size > 12) {
                    val specSize = visualState[12].toInt()
                    val oscOffset = 13 + specSize
                    if (visualState.size > oscOffset) {
                        val oscSize = visualState[oscOffset].toInt()
                        if (oscSize > 0 && visualState.size >= oscOffset + 1 + oscSize) {
                            val path = Path()
                            val points = oscSize
                            for (i in 0 until points) {
                                val value = visualState[oscOffset + 1 + i]
                                val x = (i.toFloat() / (points - 1)) * w
                                val y = h/2f - (value * h/2f)
                                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            drawPath(path, color = accentColor, style = Stroke(width = 2.dp.toPx()))
                        }
                    }
                }
            }
            Text("OSCILLOSCOPE", color = accentColor.copy(alpha=0.6f), fontSize = 6.sp, modifier = Modifier.padding(4.dp).align(Alignment.BottomStart))
        }

        // FFT SPECTRUM PANEL
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(4.dp))
                .background(com.example.ui.theme.LoopixTheme.colors.background)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                
                // Read spectrum data
                if (visualState.size > 12) {
                    val specSize = visualState[12].toInt()
                    if (specSize > 0 && visualState.size >= 13 + specSize) {
                        val path = Path()
                        path.moveTo(0f, h)
                        for (i in 0 until specSize) {
                            val amp = visualState[13 + i]
                            val db = if (amp > 0f) 20f * kotlin.math.log10(amp) else -100f
                            // Normalize roughly -80dB to 0dB
                            val normY = ((db + 80f) / 80f).coerceIn(0f, 1f)
                            val x = (i.toFloat() / (specSize - 1)) * w
                            val y = h - (normY * h)
                            if (i == 0) path.lineTo(x, y) else path.lineTo(x, y)
                        }
                        path.lineTo(w, h)
                        path.close()
                        drawPath(path, Brush.verticalGradient(listOf(accentColor.copy(0.7f), accentColor.copy(0.1f))), style = androidx.compose.ui.graphics.drawscope.Fill)
                        drawPath(path, color = accentColor, style = Stroke(width = 1.dp.toPx()))
                    }
                }
            }
            Text("SPECTRUM", color = accentColor.copy(alpha=0.6f), fontSize = 6.sp, modifier = Modifier.padding(4.dp).align(Alignment.BottomStart))
        }
        
        // STATUS PANEL
        Box(
            modifier = Modifier
                .weight(0.5f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(4.dp))
                .background(com.example.ui.theme.LoopixTheme.colors.background)
                .padding(4.dp)
        ) {
            Column(verticalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxHeight()) {
                if (visualState.size > 11) {
                    val voices = visualState[11].toInt()
                    Text("VOICES: $voices", color = Color.White, fontSize = 7.sp, fontWeight = FontWeight.Bold)
                    
                    val lfo1 = visualState[7]
                    val lfo2 = visualState[8]
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("L1", color = Color.Gray, fontSize = 6.sp)
                        Box(Modifier.height(4.dp).weight(1f).background(Color.DarkGray)) {
                            Box(Modifier.fillMaxHeight().fillMaxWidth((lfo1+1f)/2f).background(accentColor))
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("L2", color = Color.Gray, fontSize = 6.sp)
                        Box(Modifier.height(4.dp).weight(1f).background(Color.DarkGray)) {
                            Box(Modifier.fillMaxHeight().fillMaxWidth((lfo2+1f)/2f).background(accentColor))
                        }
                    }
                }
            }
        }
    }
}
