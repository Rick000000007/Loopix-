package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.example.arrangement.ArrangementEngine
import com.example.arrangement.ArrangementTrack
import com.example.arrangement.PluginNode
import com.example.arrangement.PluginType

import com.example.ui.theme.LoopixTheme

@Composable
fun ModularRackWorkspace(
    modifier: Modifier = Modifier,
    engine: ArrangementEngine,
    track: ArrangementTrack?,
    onOpenFullscreenSynth: (Int, String) -> Unit,
    onClose: () -> Unit
) {
    var showPluginBrowser by remember { mutableStateOf<PluginType?>(null) }
    var expandedPluginId by remember { mutableStateOf<String?>(null) }
    
    if (track == null) {
        Box(modifier = modifier.fillMaxSize().background(LoopixTheme.colors.background), contentAlignment = Alignment.Center) {
            Text("Select a track to view its Modular Rack", color = LoopixTheme.colors.textSecondary)
        }
        return
    }

    Box(modifier = modifier.fillMaxSize().background(LoopixTheme.colors.background)) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(LoopixTheme.dimensions.topBarHeight)
                    .background(LoopixTheme.colors.surfaceHeader)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "RACK: ${track.name.uppercase()}", 
                    color = track.color, 
                    style = LoopixTheme.typography.topBarTitle
                )
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, contentDescription = "Close Rack", tint = LoopixTheme.colors.textSecondary)
                }
            }
            
            // Racks
            val scrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                PluginChainGroup(
                    title = "MIDI FX",
                    trackId = track.mixerChannelBinding,
                    plugins = track.midiFx,
                    color = LoopixTheme.colors.accentOrange,
                    expandedPluginId = expandedPluginId,
                    onExpandedPluginChange = { expandedPluginId = it },
                    onAddClick = { showPluginBrowser = PluginType.MIDI_FX },
                    onPluginMenuClick = { pluginId -> /* not used independently now */ },
                    onPluginRemoveClick = { pluginId -> engine.removePlugin(track.id, pluginId) },
                    onPluginMoveUpClick = { pluginId -> engine.movePlugin(track.id, pluginId, -1) },
                    onPluginMoveDownClick = { pluginId -> engine.movePlugin(track.id, pluginId, 1) },
                    onPluginBypassClick = { pluginId, bypass -> engine.bypassPlugin(track.id, pluginId, bypass) },
                    onOpenFullscreenSynth = onOpenFullscreenSynth
                )
                PluginChainGroup(
                    title = "SYNTHS",
                    trackId = track.mixerChannelBinding,
                    plugins = track.synths,
                    color = LoopixTheme.colors.accentPurple,
                    expandedPluginId = expandedPluginId,
                    onExpandedPluginChange = { expandedPluginId = it },
                    onAddClick = { showPluginBrowser = PluginType.SYNTH },
                    onPluginMenuClick = { pluginId -> /* not used independently now */ },
                    onPluginRemoveClick = { pluginId -> engine.removePlugin(track.id, pluginId) },
                    onPluginMoveUpClick = { pluginId -> engine.movePlugin(track.id, pluginId, -1) },
                    onPluginMoveDownClick = { pluginId -> engine.movePlugin(track.id, pluginId, 1) },
                    onPluginBypassClick = { pluginId, bypass -> engine.bypassPlugin(track.id, pluginId, bypass) },
                    onOpenFullscreenSynth = onOpenFullscreenSynth
                )
                PluginChainGroup(
                    title = "FX Inserts",
                    trackId = track.mixerChannelBinding,
                    plugins = track.fx,
                    color = LoopixTheme.colors.accentCyan,
                    expandedPluginId = expandedPluginId,
                    onExpandedPluginChange = { expandedPluginId = it },
                    onAddClick = { showPluginBrowser = PluginType.FX },
                    onPluginMenuClick = { pluginId -> /* not used independently now */ },
                    onPluginRemoveClick = { pluginId -> engine.removePlugin(track.id, pluginId) },
                    onPluginMoveUpClick = { pluginId -> engine.movePlugin(track.id, pluginId, -1) },
                    onPluginMoveDownClick = { pluginId -> engine.movePlugin(track.id, pluginId, 1) },
                    onPluginBypassClick = { pluginId, bypass -> engine.bypassPlugin(track.id, pluginId, bypass) },
                    onOpenFullscreenSynth = onOpenFullscreenSynth
                )
            }
        }
        
        // Plugin Browser Overlay
        if (showPluginBrowser != null) {
            PluginBrowser(
                type = showPluginBrowser!!,
                onDismiss = { showPluginBrowser = null },
                onSelectPlugin = { name, type, configId ->
                    engine.addPlugin(track.id, name, type, configId)
                    showPluginBrowser = null
                }
            )
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun PluginChainGroup(
    title: String,
    trackId: Int,
    plugins: List<PluginNode>,
    color: Color,
    expandedPluginId: String?,
    onExpandedPluginChange: (String?) -> Unit,
    onAddClick: () -> Unit,
    onPluginMenuClick: (String) -> Unit,
    onPluginRemoveClick: (String) -> Unit,
    onPluginMoveUpClick: (String) -> Unit,
    onPluginMoveDownClick: (String) -> Unit,
    onPluginBypassClick: (String, Boolean) -> Unit,
    onOpenFullscreenSynth: (Int, String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(LoopixTheme.dimensions.borderRadius))
            .background(LoopixTheme.colors.surface)
            .border(LoopixTheme.dimensions.border, LoopixTheme.colors.border, RoundedCornerShape(LoopixTheme.dimensions.borderRadius))
            .padding(12.dp)
    ) {
        Text(title, color = color, style = LoopixTheme.typography.labelSmall)
        Spacer(Modifier.height(12.dp))
        
        if (plugins.isEmpty() && title.contains("INSTRUMENTS", ignoreCase = true)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "NO INSTRUMENT LOADED",
                    color = color.copy(alpha = 0.5f),
                    style = LoopixTheme.typography.labelSmall,
                    fontSize = 11.sp
                )
            }
        }
        
        plugins.forEachIndexed { index, plugin ->
            PluginNodeItem(
                trackId = trackId,
                plugin = plugin, 
                color = color, 
                isEditing = expandedPluginId == plugin.id,
                onEditToggle = {
                    onExpandedPluginChange(if (expandedPluginId == plugin.id) null else plugin.id)
                },
                onMenuClick = { onPluginMenuClick(plugin.id) },
                onRemoveClick = { onPluginRemoveClick(plugin.id) },
                onMoveUpClick = { onPluginMoveUpClick(plugin.id) },
                onMoveDownClick = { onPluginMoveDownClick(plugin.id) },
                onBypassClick = { onPluginBypassClick(plugin.id, !plugin.isBypassed) },
                canMoveUp = index > 0,
                canMoveDown = index < plugins.size - 1,
                onOpenFullscreenSynth = onOpenFullscreenSynth
            )
            Spacer(Modifier.height(8.dp))
        }
        
        // + Add Plugin Button
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(LoopixTheme.dimensions.borderRadius))
                .border(LoopixTheme.dimensions.thinBorder, color.copy(alpha = 0.5f), RoundedCornerShape(LoopixTheme.dimensions.borderRadius))
                .clickable { onAddClick() },
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Add, contentDescription = "Add Plugin", tint = color.copy(alpha = 0.8f))
                Spacer(Modifier.width(8.dp))
                Text("ADD PLUGIN", color = color.copy(alpha = 0.8f), style = LoopixTheme.typography.labelSmall)
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun PluginNodeItem(
    trackId: Int,
    plugin: PluginNode, 
    color: Color,
    isEditing: Boolean,
    onEditToggle: () -> Unit,
    onMenuClick: () -> Unit, 
    onRemoveClick: () -> Unit,
    onMoveUpClick: () -> Unit,
    onMoveDownClick: () -> Unit,
    onBypassClick: () -> Unit,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onOpenFullscreenSynth: (Int, String) -> Unit
) {
    var expandedMenu by remember { mutableStateOf(false) }
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val currentOnEditToggle by rememberUpdatedState(onEditToggle)
    val currentOnOpenFullscreenSynth by rememberUpdatedState(onOpenFullscreenSynth)

    LaunchedEffect(isEditing) {
        if (isEditing) {
            delay(50)
            bringIntoViewRequester.bringIntoView()
        }
    }

    val project by com.example.arrangement.ArrangementEngine.instance!!.project.collectAsState()
    val engine = com.example.arrangement.ArrangementEngine.instance!!
    val currentTrack = project.tracks.find { it.mixerChannelBinding == trackId }
    val fxIndex = currentTrack?.fx?.indexOfFirst { it.id == plugin.id } ?: -1

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoViewRequester)
            .clip(RoundedCornerShape(LoopixTheme.dimensions.borderRadiusSmall))
            .background(LoopixTheme.colors.surfaceHeader)
            .border(LoopixTheme.dimensions.border, if (plugin.isBypassed) LoopixTheme.colors.border else color.copy(alpha = 0.7f), RoundedCornerShape(LoopixTheme.dimensions.borderRadiusSmall))
    ) {
        // Plugin Header Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .pointerInput(trackId, plugin.id) {
                    detectTapGestures(
                        onTap = { currentOnEditToggle() },
                        onDoubleTap = {
                            if (plugin.type == PluginType.SYNTH) {
                                currentOnOpenFullscreenSynth(trackId, plugin.id)
                            }
                        }
                    )
                }
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(plugin.name, color = if (plugin.isBypassed) LoopixTheme.colors.textSecondary else LoopixTheme.colors.textPrimary, style = LoopixTheme.typography.bodyMedium)
                Text(if (plugin.isBypassed) "Bypassed • Tap to edit" else "Active • Tap to edit", color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelMini)
            }
            
            Box {
                IconButton(onClick = { expandedMenu = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Menu", tint = LoopixTheme.colors.textSecondary)
                }
                DropdownMenu(
                    expanded = expandedMenu,
                    onDismissRequest = { expandedMenu = false },
                    modifier = Modifier.background(LoopixTheme.colors.panelBackground)
                ) {
                    if (canMoveUp) {
                        DropdownMenuItem(
                            text = { Text("Move Up", color = LoopixTheme.colors.textPrimary) },
                            onClick = { expandedMenu = false; onMoveUpClick() }
                        )
                    }
                    if (canMoveDown) {
                        DropdownMenuItem(
                            text = { Text("Move Down", color = LoopixTheme.colors.textPrimary) },
                            onClick = { expandedMenu = false; onMoveDownClick() }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(if (plugin.isBypassed) "Enable" else "Bypass", color = LoopixTheme.colors.textPrimary) },
                        onClick = { expandedMenu = false; onBypassClick() }
                    )
                    DropdownMenuItem(
                        text = { Text("Remove Plugin", color = LoopixTheme.colors.errorTitle) },
                        onClick = { expandedMenu = false; onRemoveClick() }
                    )
                }
            }
        }

        // Expanded Parameter Sliders
        if (isEditing && plugin.type == PluginType.SYNTH && trackId != -1) {
            if (plugin.name == "NovaSynth") {
                com.example.plugins.synths.novasynth.ui.MiniNovaSynthUI(
                    trackId = trackId,
                    onDoubleTap = { onOpenFullscreenSynth(trackId, plugin.id) },
                    modifier = Modifier.fillMaxWidth()
                )
            } else if (plugin.name == "Sampler") {
                com.example.plugins.synths.sampler.ui.MiniSamplerUI(
                    trackId = trackId,
                    onDoubleTap = { onOpenFullscreenSynth(trackId, plugin.id) },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                var waveformIdx by remember { mutableStateOf(1) } // Default Saw
                var cutoff by remember { mutableStateOf(2000f) }
                var resonance by remember { mutableStateOf(0.5f) }
                var attack by remember { mutableStateOf(0.01f) }
                var release by remember { mutableStateOf(0.3f) }
                var detune by remember { mutableStateOf(0.25f) }
                var spread by remember { mutableStateOf(0.6f) }
                var wavetablePos by remember { mutableStateOf(0.1f) }
                var drive by remember { mutableStateOf(0.2f) }
                var glideTime by remember { mutableStateOf(0.03f) }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(LoopixTheme.colors.background)
                        .padding(12.dp)
                ) {
                // Waveform Selector Row
                Text("WAVEFORM SELECTOR", color = LoopixTheme.colors.brand, style = LoopixTheme.typography.labelMini)
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val waves = listOf("Sine", "Saw", "Square", "Tri", "Unison", "Table", "Noise")
                    waves.forEachIndexed { idx, name ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(32.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (waveformIdx == idx) LoopixTheme.colors.brand else LoopixTheme.colors.surfaceHeader)
                                .clickable {
                                    waveformIdx = idx
                                    com.example.audio.NativeAudioEngine.setSynthWaveform(trackId, idx)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = name, 
                                color = if (waveformIdx == idx) Color.Black else LoopixTheme.colors.textPrimary, 
                                fontSize = 9.sp, 
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Core Knobs/Sliders in Columns
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        com.example.ui.DawKnob(
                            value = cutoff,
                            onValueChange = {
                                cutoff = it
                                com.example.audio.NativeAudioEngine.setSynthCutoff(trackId, it)
                            },
                            valueRange = 40f..12000f,
                            label = "CUTOFF",
                            valueDisplay = "${cutoff.toInt()} Hz",
                            knobSize = com.example.ui.KnobSize.Medium,
                            accentColor = LoopixTheme.colors.accentPurple
                        )
                        com.example.ui.DawKnob(
                            value = resonance,
                            onValueChange = {
                                resonance = it
                                com.example.audio.NativeAudioEngine.setSynthResonance(trackId, it)
                            },
                            valueRange = 0.05f..1.0f,
                            label = "RES",
                            valueDisplay = String.format(java.util.Locale.US, "%.2f", resonance),
                            knobSize = com.example.ui.KnobSize.Medium,
                            accentColor = LoopixTheme.colors.accentPurple
                        )
                }

                Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        com.example.ui.DawKnob(
                            value = attack,
                            onValueChange = {
                                attack = it
                                com.example.audio.NativeAudioEngine.setSynthAttack(trackId, it)
                            },
                            valueRange = 0.001f..2.0f,
                            label = "ATTACK",
                            valueDisplay = String.format(java.util.Locale.US, "%.2fs", attack),
                            knobSize = com.example.ui.KnobSize.Medium,
                            accentColor = LoopixTheme.colors.accentCyan
                        )
                        com.example.ui.DawKnob(
                            value = release,
                            onValueChange = {
                                release = it
                                com.example.audio.NativeAudioEngine.setSynthRelease(trackId, it)
                            },
                            valueRange = 0.01f..4.0f,
                            label = "RELEASE",
                            valueDisplay = String.format(java.util.Locale.US, "%.2fs", release),
                            knobSize = com.example.ui.KnobSize.Medium,
                            accentColor = LoopixTheme.colors.accentCyan
                        )
                }

                if (waveformIdx == 4) { // Unison Detuned Supersaw
                    Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                            com.example.ui.DawKnob(
                                value = detune,
                                onValueChange = {
                                    detune = it
                                    com.example.audio.NativeAudioEngine.setSynthUnisonDetune(trackId, it)
                                },
                                valueRange = 0.01f..1.0f,
                                label = "DETUNE",
                                valueDisplay = String.format(java.util.Locale.US, "%.2f", detune),
                                knobSize = com.example.ui.KnobSize.Medium,
                                accentColor = LoopixTheme.colors.accentOrange
                            )
                            com.example.ui.DawKnob(
                                value = spread,
                                onValueChange = {
                                    spread = it
                                    com.example.audio.NativeAudioEngine.setSynthUnisonSpread(trackId, it)
                                },
                                valueRange = 0.0f..1.0f,
                                label = "SPREAD",
                                valueDisplay = String.format(java.util.Locale.US, "%.2f", spread),
                                knobSize = com.example.ui.KnobSize.Medium,
                                accentColor = LoopixTheme.colors.accentOrange
                            )
                    }
                }

                if (waveformIdx == 5) { // Morphing scanning wavetable
                    Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        com.example.ui.DawKnob(
                            value = wavetablePos,
                            onValueChange = {
                                wavetablePos = it
                                com.example.audio.NativeAudioEngine.setSynthWavetablePos(trackId, it)
                            },
                            valueRange = 0.0f..1.0f,
                            label = "WAVE POS",
                            valueDisplay = String.format(java.util.Locale.US, "%.2f", wavetablePos),
                            knobSize = com.example.ui.KnobSize.Medium,
                            accentColor = LoopixTheme.colors.accentOrange
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }

                Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        com.example.ui.DawKnob(
                            value = drive,
                            onValueChange = {
                                drive = it
                                com.example.audio.NativeAudioEngine.setSynthDrive(trackId, it)
                            },
                            valueRange = 0.0f..1.0f,
                            label = "DRIVE",
                            valueDisplay = String.format(java.util.Locale.US, "%.2f", drive),
                            knobSize = com.example.ui.KnobSize.Medium,
                            accentColor = LoopixTheme.colors.accentOrange
                        )
                        com.example.ui.DawKnob(
                            value = glideTime,
                            onValueChange = {
                                glideTime = it
                                com.example.audio.NativeAudioEngine.setSynthGlideTime(trackId, it)
                            },
                            valueRange = 0.0f..0.5f,
                            label = "GLIDE",
                            valueDisplay = String.format(java.util.Locale.US, "%.2fs", glideTime),
                            knobSize = com.example.ui.KnobSize.Medium,
                            accentColor = LoopixTheme.colors.accentOrange
                        )
                }
            } // closes Column
        } // closes else
    } // closes if (isEditing && plugin.type == PluginType.SYNTH ...)

    if (isEditing && plugin.type == PluginType.FX) {
        PluginEditorHost(
            plugin = plugin,
            trackId = currentTrack?.id ?: "",
            nativeTrackId = trackId,
            fxIndex = engine.project.value.tracks.find { it.id == currentTrack?.id }?.fx?.indexOfFirst { it.id == plugin.id } ?: -1,
            onParameterChange = { paramIndex, value ->
                val fxIndex = engine.project.value.tracks.find { it.id == currentTrack?.id }?.fx?.indexOfFirst { it.id == plugin.id } ?: -1
                if (fxIndex != -1 && currentTrack != null) {
                    com.example.audio.NativeAudioEngine.setFxParameter(trackId, fxIndex, paramIndex, value)
                    engine.setFxPluginParameter(currentTrack.id, plugin.id, paramIndex, value)
                }
            }
        )
    }
}
}

data class PluginDef(val name: String, val pluginConfigId: Int)
data class PluginCategory(val name: String, val plugins: List<PluginDef>)

@Composable
fun PluginBrowser(
    type: PluginType,
    onDismiss: () -> Unit,
    onSelectPlugin: (String, PluginType, Int) -> Unit
) {
    val categories = when (type) {
        PluginType.SYNTH -> listOf(
            PluginCategory("Synthesizers", listOf(
                PluginDef("NovaSynth", 1),
                PluginDef("PadSynth", 2),
                PluginDef("FM-X", 3),
                PluginDef("BassSynth", 4),
                PluginDef("Sampler", 5)
            ))
        )
        PluginType.FX -> listOf(
            PluginCategory("Dynamics", listOf(
                PluginDef("Compressor", 4),
                PluginDef("Gate", 19),
                PluginDef("Noise Gate Pro", 25),
                PluginDef("Upward Compressor", 21),
                PluginDef("Glue Compressor", 22),
                PluginDef("Bus Compressor", 23),
                PluginDef("De-Esser", 17),
                PluginDef("Multiband Compressor", 8),
                PluginDef("Transient Shaper", 20)
            )),
            PluginCategory("Equalizers", listOf(
                PluginDef("EQ", 3),
                PluginDef("Parametric EQ", 6),
                PluginDef("Dynamic EQ", 7),
                PluginDef("Match EQ", 30)
            )),
            PluginCategory("Saturation", listOf(
                PluginDef("Distortion", 5),
                PluginDef("Saturator", 11),
                PluginDef("Exciter", 12),
                PluginDef("Tape Saturation", 24),
                PluginDef("True Clipper", 16)
            )),
            PluginCategory("Utility", listOf(
                PluginDef("Stereo Imager", 13),
                PluginDef("Mid/Side Processor", 14),
                PluginDef("Utility", 15),
                PluginDef("Channel Strip", 26),
                PluginDef("Parallel Processor", 27),
                PluginDef("Frequency Analyzer", 28),
                PluginDef("Oscilloscope", 29),
                PluginDef("Tonal Balance Analyzer", 31)
            )),
            PluginCategory("Time Based", listOf(
                PluginDef("Reverb", 1),
                PluginDef("Delay", 2)
            )),
            PluginCategory("Mastering", listOf(
                PluginDef("Limiter", 9),
                PluginDef("Maximizer", 10),
                PluginDef("Loudness Processor", 18)
            ))
        )
        PluginType.MIDI_FX -> listOf(
            PluginCategory("MIDI Effects", listOf(
                PluginDef("Arpeggiator", 1),
                PluginDef("Chord Generator", 2),
                PluginDef("Scale Lock", 3)
            ))
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.7f))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(300.dp)
                .fillMaxHeight(0.8f)
                .clip(RoundedCornerShape(LoopixTheme.dimensions.borderRadius))
                .background(LoopixTheme.colors.background)
                .border(LoopixTheme.dimensions.border, LoopixTheme.colors.borderLight, RoundedCornerShape(LoopixTheme.dimensions.borderRadius))
                .clickable(enabled = false) {} // block touches
        ) {
            // Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(LoopixTheme.colors.surfaceHeader)
                    .padding(16.dp)
            ) {
                Text("BROWSER: ${type.name}", color = LoopixTheme.colors.brand, style = LoopixTheme.typography.titleMedium)
            }
            
            // List
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                categories.forEach { category ->
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(LoopixTheme.colors.surfaceHeader)
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(category.name, color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelSmall)
                        }
                        HorizontalDivider(color = LoopixTheme.colors.border)
                    }
                    items(category.plugins) { plugin ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectPlugin(plugin.name, type, plugin.pluginConfigId) }
                                .padding(16.dp)
                        ) {
                            Text(plugin.name, color = LoopixTheme.colors.textPrimary, style = LoopixTheme.typography.bodyMedium)
                        }
                        HorizontalDivider(color = LoopixTheme.colors.border)
                    }
                }
            }
        }
    }
}
