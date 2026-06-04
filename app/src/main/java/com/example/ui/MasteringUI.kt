package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.arrangement.PluginNode
import com.example.arrangement.PluginType
import com.example.mastering.MasteringEngine
import com.example.arrangement.ArrangementEngine
import com.example.project.ProjectEngine
import com.example.project.ExportEngine
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import androidx.compose.runtime.rememberCoroutineScope
import com.example.arrangement.DawProject
import com.example.ui.theme.LoopixTheme
import com.example.audio.NativeAudioEngine
import kotlinx.coroutines.delay
import java.util.UUID

data class MasterPluginDef(val name: String, val pluginConfigId: Int)
data class MasterPluginCategory(val name: String, val plugins: List<MasterPluginDef>)

@Composable
fun MasterFxBrowser(
    onDismiss: () -> Unit,
    onSelectPlugin: (String, Int) -> Unit
) {
    val categories = listOf(
        MasterPluginCategory("Dynamics", listOf(
            MasterPluginDef("Compressor", 4),
            MasterPluginDef("Upward Compressor", 21),
            MasterPluginDef("Glue Compressor", 22),
            MasterPluginDef("Bus Compressor", 23),
            MasterPluginDef("Multiband Compressor", 8),
            MasterPluginDef("De-Esser", 17),
            MasterPluginDef("Noise Gate Pro", 25),
            MasterPluginDef("Transient Shaper", 20)
        )),
        MasterPluginCategory("Equalizers", listOf(
            MasterPluginDef("EQ", 3),
            MasterPluginDef("Parametric EQ", 6),
            MasterPluginDef("Dynamic EQ", 7),
            MasterPluginDef("Match EQ", 30)
        )),
        MasterPluginCategory("Saturation", listOf(
            MasterPluginDef("Distortion", 5),
            MasterPluginDef("Saturator", 11),
            MasterPluginDef("Exciter", 12),
            MasterPluginDef("Tape Saturation", 24),
            MasterPluginDef("True Clipper", 16)
        )),
        MasterPluginCategory("Utility", listOf(
            MasterPluginDef("Stereo Imager", 13),
            MasterPluginDef("Mid/Side Processor", 14),
            MasterPluginDef("Utility", 15),
            MasterPluginDef("Channel Strip", 26),
            MasterPluginDef("Parallel Processor", 27),
            MasterPluginDef("Frequency Analyzer", 28),
            MasterPluginDef("Oscilloscope", 29),
            MasterPluginDef("Tonal Balance Analyzer", 31)
        )),
        MasterPluginCategory("Mastering Tools", listOf(
            MasterPluginDef("Limiter", 9),
            MasterPluginDef("Maximizer", 10),
            MasterPluginDef("Loudness Processor", 18)
        ))
    )

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = LoopixTheme.colors.background.copy(alpha = 0.95f)
    ) {
        Column(modifier = Modifier.padding(32.dp)) {
            Text("MASTER FX BROWSER", color = LoopixTheme.colors.brand, style = LoopixTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(16.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                categories.forEach { category ->
                    item {
                        Text(category.name, color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                    }
                    items(category.plugins) { plugin ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(LoopixTheme.colors.surface)
                                .clickable { onSelectPlugin(plugin.name, plugin.pluginConfigId) }
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(plugin.name, color = LoopixTheme.colors.textPrimary)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text("Cancel")
            }
        }
    }
}

@Composable
fun MasteringUI(engine: ArrangementEngine, projectEngine: ProjectEngine, exportEngine: ExportEngine, masteringEngine: MasteringEngine, onClose: () -> Unit) {
    val masterTrack by masteringEngine.masterTrack.collectAsState()
    
    var currentTab by remember { mutableStateOf("PROJECT") }
    val tabs = listOf("PROJECT", "RENDER", "EXPORT", "ANALYSIS", "MASTERING")
    
    val currentLufs by masteringEngine.loudness.currentLufs.collectAsState()
    val peakLufs by masteringEngine.loudness.peakLufs.collectAsState()
    val currentPeak by masteringEngine.loudness.currentPeak.collectAsState()
    val correlation by masteringEngine.phase.correlation.collectAsState()
    val freqs by masteringEngine.spectrum.frequencies.collectAsState()

    var showBrowser by remember { mutableStateOf(false) }
    var expandedPluginId by remember { mutableStateOf<String?>(null) }
    var advancedPluginId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val fArray = FloatArray(128)
        while(true) {
            val analysis = NativeAudioEngine.getMasteringAnalysis()
            if (analysis.size >= 3) {
                val lufs = analysis[0]
                val peakLin = analysis[1]
                val corr = analysis[2]
                val peakDb = if (peakLin > 0f) 20f * kotlin.math.log10(peakLin) else -60f
                val spectrumSize = minOf(128, analysis.size - 3)
                for (i in 0 until spectrumSize) {
                    val db = analysis[3 + i]
                    val normalized = ((db + 100f) / 100f).coerceIn(0f, 1f)
                    fArray[i] = normalized
                }
                masteringEngine.spectrum.frequencies.value = fArray.clone()
                masteringEngine.updateMeters(peakDb, peakDb, lufs, corr)
            }
            delay(40)
        }
    }

    val applyPreset = { preset: String ->
        // Clear existing
        masterTrack.fx.forEach { 
            NativeAudioEngine.removePlugin(masterTrack.mixerChannelBinding, it.nativePluginId) 
        }
        val newFxList = mutableListOf<PluginNode>()
        
        val addFx = { name: String, configId: Int, state: Map<String, Float> ->
            val nativeId = NativeAudioEngine.addFxToTrack(masterTrack.mixerChannelBinding, configId)
            val currentFxIndex = newFxList.size
            state.forEach { (k, v) -> NativeAudioEngine.setFxParameter(masterTrack.mixerChannelBinding, currentFxIndex, k.toInt(), v) }
            val node = PluginNode(id = UUID.randomUUID().toString(), name = name, type = PluginType.FX, pluginConfigId = configId, nativePluginId = nativeId, pluginState = state)
            newFxList.add(node)
        }

        when (preset) {
            "Streaming" -> {
                addFx("Parametric EQ", 6, mapOf("0" to 1000f, "1" to 1.0f, "2" to 0.0f))
                addFx("Compressor", 4, mapOf("0" to -14f, "1" to 2.5f, "2" to 30f, "3" to 150f, "4" to 2f))
                addFx("Saturator", 11, mapOf("0" to 0.1f))
                addFx("Stereo Imager", 13, mapOf("0" to 1.1f))
                addFx("Limiter", 9, mapOf("0" to -0.3f, "1" to -0.3f, "2" to 50f))
            }
            "Club" -> {
                addFx("Parametric EQ", 6, mapOf("0" to 60f, "1" to 1.2f, "2" to 3.0f))
                addFx("Compressor", 4, mapOf("0" to -16f, "1" to 4.0f, "2" to 10f, "3" to 80f, "4" to 3f))
                addFx("Saturator", 11, mapOf("0" to 0.3f))
                addFx("Limiter", 9, mapOf("0" to -0.1f, "1" to -0.1f, "2" to 30f))
            }
            "Podcast" -> {
                addFx("Parametric EQ", 6, mapOf("0" to 200f, "1" to 0.5f, "2" to -2.0f))
                addFx("Compressor", 4, mapOf("0" to -18f, "1" to 3.0f, "2" to 20f, "3" to 200f, "4" to 4f))
                addFx("Limiter", 9, mapOf("0" to -1.0f, "1" to -1.0f, "2" to 100f))
            }
            "Dynamic" -> {
                addFx("Compressor", 4, mapOf("0" to -10f, "1" to 1.5f, "2" to 50f, "3" to 300f, "4" to 1f))
                addFx("Stereo Imager", 13, mapOf("0" to 1.05f))
                addFx("Limiter", 9, mapOf("0" to -1.0f, "1" to -0.5f, "2" to 150f))
            }
        }
        masteringEngine.updateMasterTrack(masterTrack.copy(fx = newFxList))
    }

    Box(modifier = Modifier.fillMaxSize().background(LoopixTheme.colors.background)) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(LoopixTheme.colors.surfaceHeader)
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("MASTER SUITE", color = LoopixTheme.colors.brand, style = LoopixTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.width(32.dp))
                
                tabs.forEach { tabName ->
                    val isActive = tabName == currentTab
                    TextButton(
                        onClick = { currentTab = tabName },
                        colors = ButtonDefaults.textButtonColors(
                            containerColor = if (isActive) LoopixTheme.colors.surface else Color.Transparent
                        )
                    ) {
                        Text(tabName, color = if (isActive) LoopixTheme.colors.brand else LoopixTheme.colors.textSecondary, fontSize = 12.sp, fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal)
                    }
                }
                
                Spacer(modifier = Modifier.weight(1f))
                Button(onClick = onClose, colors = ButtonDefaults.buttonColors(containerColor = LoopixTheme.colors.surface)) {
                    Text("Close", color = LoopixTheme.colors.textPrimary)
                }
            }
            
            Box(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                when (currentTab) {
                    "PROJECT" -> ProjectSuiteUI(engine, projectEngine)
                    "RENDER" -> RenderSuiteUI(engine, exportEngine, projectEngine)
                    "EXPORT" -> ExportSuiteUI(engine, exportEngine, projectEngine)
                    "ANALYSIS" -> AnalysisSuiteUI(masteringEngine, currentLufs, peakLufs, currentPeak, correlation, freqs)
                    "MASTERING" -> MasteringSuiteContentUI(masteringEngine, showBrowser = { showBrowser = true }, applyPreset)
                }
            }
            
        }
        if (showBrowser) {
            MasterFxBrowser(
                onDismiss = { showBrowser = false },
                onSelectPlugin = { name, configId ->
                    showBrowser = false
                    val nativeId = NativeAudioEngine.addFxToTrack(masterTrack.mixerChannelBinding, configId)
                    val newPlugin = PluginNode(
                        id = UUID.randomUUID().toString(),
                        name = name,
                        type = PluginType.FX,
                        pluginConfigId = configId,
                        nativePluginId = nativeId
                    )
                    val newFx = masterTrack.fx.toMutableList().apply { add(newPlugin) }
                    masteringEngine.updateMasterTrack(masterTrack.copy(fx = newFx))
                }
            )
        }
    }
}

@Composable
fun ProjectSuiteUI(engine: ArrangementEngine, projectEngine: ProjectEngine) {
    val project by engine.project.collectAsState()
    val scope = rememberCoroutineScope()
    
    var projectName by remember { mutableStateOf(project.name) }
    var saveStatus by remember { mutableStateOf("") }
    
    var showNewProjectDialog by remember { mutableStateOf(false) }

    if (showNewProjectDialog) {
        AlertDialog(
            onDismissRequest = { showNewProjectDialog = false },
            title = { Text("NEW PROJECT") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = "Untitled Project", onValueChange = {}, label = { Text("Project Name") })
                    OutlinedTextField(value = "120", onValueChange = {}, label = { Text("BPM") })
                    OutlinedTextField(value = "4/4", onValueChange = {}, label = { Text("Time Signature") })
                    Text("Template", modifier = Modifier.padding(top = 8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = true, onClick = {}, label = { Text("Empty") })
                        FilterChip(selected = false, onClick = {}, label = { Text("Song") })
                        FilterChip(selected = false, onClick = {}, label = { Text("Podcast") })
                    }
                }
            },
            confirmButton = {
                Button(onClick = { 
                    engine.loadProject(DawProject(name = "Untitled Project", bpm = 120.0))
                    projectName = "Untitled Project"
                    showNewProjectDialog = false 
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewProjectDialog = false }) { Text("Cancel") }
            }
        )
    }
    
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("PROJECT DELIVERY CENTER", color = LoopixTheme.colors.brand, style = LoopixTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { showNewProjectDialog = true }, colors = ButtonDefaults.buttonColors(containerColor = LoopixTheme.colors.surfaceHeader)) {
                Text("NEW PROJECT", color = LoopixTheme.colors.textPrimary)
            }
            Button(onClick = { 
                scope.launch {
                    val loaded = projectEngine.loadProject(projectName)
                    if (loaded != null) {
                        saveStatus = "Loaded $projectName"
                        engine.loadProject(loaded)
                    } else {
                        saveStatus = "Could not load project"
                    }
                }
            }, colors = ButtonDefaults.buttonColors(containerColor = LoopixTheme.colors.surfaceHeader)) {
                Text("OPEN PROJECT", color = LoopixTheme.colors.textPrimary)
            }
            Button(onClick = { 
                scope.launch {
                    val success = projectEngine.saveProject(project.copy(name = projectName), projectName)
                    saveStatus = if (success) "Saved $projectName successfully" else "Failed to save project"
                }
            }, colors = ButtonDefaults.buttonColors(containerColor = LoopixTheme.colors.brand)) {
                Text("SAVE PROJECT", color = Color.Black, fontWeight = FontWeight.Bold)
            }
            OutlinedTextField(
                value = projectName,
                onValueChange = { projectName = it },
                label = { Text("Project Name") },
                modifier = Modifier.width(200.dp)
            )
        }
        if (saveStatus.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(saveStatus, color = LoopixTheme.colors.brand)
        }
        
        Spacer(modifier = Modifier.height(32.dp))
        Text("Autosave Settings", color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelSmall)
        Spacer(modifier = Modifier.height(8.dp))
        var autosaveMode by remember { mutableStateOf("Off") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Off", "30 Seconds", "1 Minute", "5 Minutes").forEach { mode ->
                FilterChip(
                    selected = autosaveMode == mode,
                    onClick = { autosaveMode = mode },
                    label = { Text(mode) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = LoopixTheme.colors.brand,
                        selectedLabelColor = Color.Black
                    )
                )
            }
        }
    }
}

@Composable
fun RenderSuiteUI(engine: ArrangementEngine, exportEngine: ExportEngine, projectEngine: ProjectEngine) {
    val scope = rememberCoroutineScope()
    var renderStatus by remember { mutableStateOf("") }
    var fileName by remember { mutableStateOf("LoopixRender") }
    
    val options = listOf("Entire Song", "Loop Region", "Selection", "Track Stems", "Bus Stems", "Master Only")
    var selectedOption by remember { mutableStateOf("Master Only") }
    val formats = listOf("WAV", "FLAC", "MP3", "OGG")
    var selectedFormat by remember { mutableStateOf("WAV") }
    
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("RENDER SUITE", color = LoopixTheme.colors.brand, style = LoopixTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(24.dp))
        
        Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Render Options", color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelSmall)
                options.forEach { opt ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = selectedOption == opt, onClick = { selectedOption = opt })
                        Text(opt, color = LoopixTheme.colors.textPrimary, fontSize = 12.sp)
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Format", color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelSmall)
                formats.forEach { fmt ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = selectedFormat == fmt, onClick = { selectedFormat = fmt })
                        Text(fmt, color = LoopixTheme.colors.textPrimary, fontSize = 12.sp)
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Bit Depth", color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelSmall)
                val depths = listOf("16-bit", "24-bit", "32-bit Float")
                var selectedDepth by remember { mutableStateOf("24-bit") }
                depths.forEach { dpt ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = selectedDepth == dpt, onClick = { selectedDepth = dpt })
                        Text(dpt, color = LoopixTheme.colors.textPrimary, fontSize = 12.sp)
                    }
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                Text("Sample Rate", color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelSmall)
                val rates = listOf("44.1kHz", "48kHz", "88.2kHz", "96kHz")
                var selectedRate by remember { mutableStateOf("48kHz") }
                rates.forEach { rate ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = selectedRate == rate, onClick = { selectedRate = rate })
                        Text(rate, color = LoopixTheme.colors.textPrimary, fontSize = 12.sp)
                    }
                }
            }
            Column {
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = { Text("File Name") },
                )
            }
        }
        
        Spacer(modifier = Modifier.weight(1f))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(renderStatus, color = LoopixTheme.colors.brand)
            Button(onClick = { 
                scope.launch {
                    renderStatus = "Rendering..."
                    val formatEnum = com.example.project.ExportEngine.ExportFormat.valueOf(selectedFormat)
                    val success = if (selectedOption == "Track Stems" || selectedOption == "Bus Stems") {
                        exportEngine.exportStems(fileName, 0.0, 32.0, formatEnum)
                    } else {
                        exportEngine.exportAudio(fileName, 0.0, 32.0, formatEnum)
                    }
                    renderStatus = if (success) "Render complete" else "Render failed"
                }
            }, colors = ButtonDefaults.buttonColors(containerColor = LoopixTheme.colors.brand)) {
                Text("START RENDER", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun ExportSuiteUI(engine: ArrangementEngine, exportEngine: ExportEngine, projectEngine: ProjectEngine) {
    val scope = rememberCoroutineScope()
    var exportStatus by remember { mutableStateOf("") }
    var fileName by remember { mutableStateOf("ProjectArchive") }
    
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("EXPORT SUITE", color = LoopixTheme.colors.brand, style = LoopixTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        Text("Export Project Package including Project File, Audio Assets, Samples, Presets.", color = LoopixTheme.colors.textSecondary, fontSize = 12.sp)
        Spacer(modifier = Modifier.height(24.dp))
        
        var selectedPack by remember { mutableStateOf("Portable Project") }
        listOf("Portable Project", "Archive Project", "Compressed Package").forEach { pack ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = selectedPack == pack, onClick = { selectedPack = pack })
                Text(pack, color = LoopixTheme.colors.textPrimary, fontSize = 14.sp)
            }
        }
        
        Spacer(modifier = Modifier.height(24.dp))
        OutlinedTextField(
            value = fileName,
            onValueChange = { fileName = it },
            label = { Text("Package Name") },
        )
        
        Spacer(modifier = Modifier.weight(1f))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(exportStatus, color = LoopixTheme.colors.brand)
            Button(onClick = { 
                scope.launch {
                    exportStatus = "Exporting ZIP..."
                    val success = exportEngine.exportProjectZip(fileName)
                    exportStatus = if (success) "Export complete" else "Export failed"
                }
            }, colors = ButtonDefaults.buttonColors(containerColor = LoopixTheme.colors.brand)) {
                Text("EXPORT PROJECT", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun AnalysisSuiteUI(masteringEngine: MasteringEngine, currentLufs: Float, peakLufs: Float, currentPeak: Float, correlation: Float, freqs: FloatArray) {
    Row(modifier = Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // Analyzer Dock
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(modifier = Modifier.weight(1.5f).fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(LoopixTheme.colors.panelBackground)) {
                Column(modifier = Modifier.padding(8.dp).fillMaxSize()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("SPECTRUM ANALYZER", color = LoopixTheme.colors.brand, style = LoopixTheme.typography.labelSmall)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Reference Track", color = LoopixTheme.colors.textSecondary, fontSize = 10.sp)
                            Spacer(modifier = Modifier.width(4.dp))
                            Switch(
                                checked = false, 
                                onCheckedChange = { /* Mock toggle */ },
                                colors = SwitchDefaults.colors(checkedThumbColor = LoopixTheme.colors.brand)
                            )
                        }
                    }
                    Canvas(modifier = Modifier.fillMaxSize().padding(top = 8.dp)) {
                        val width = size.width
                        val height = size.height
                        val barWidth = width / freqs.size
                        freqs.forEachIndexed { i, mag ->
                            val x = i * barWidth
                            var barHeight = mag * height
                            if (barHeight.isNaN()) barHeight = 0f
                            barHeight = barHeight.coerceIn(0f, height.coerceAtLeast(0f))
                            val y = height - barHeight
                            drawRect(
                                color = LoopixTheme.colors.brand.copy(alpha = 0.7f),
                                topLeft = Offset(x, y),
                                size = androidx.compose.ui.geometry.Size(maxOf(0f, barWidth * 0.8f), barHeight)
                            )
                        }
                    }
                }
            }
            
            Row(modifier = Modifier.weight(0.5f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(LoopixTheme.colors.panelBackground).padding(8.dp)) {
                    Text("LOUDNESS METER", color = LoopixTheme.colors.brand, style = LoopixTheme.typography.labelSmall)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("INTEGRATED LUFS", color = LoopixTheme.colors.textPrimary, fontSize = 12.sp)
                        Text(String.format("%.1f", currentLufs), color = LoopixTheme.colors.brand)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("SHORT-TERM LUFS", color = LoopixTheme.colors.textPrimary, fontSize = 12.sp)
                        Text(String.format("%.1f", currentLufs), color = LoopixTheme.colors.brand)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("TRUE PEAK", color = LoopixTheme.colors.textPrimary, fontSize = 12.sp)
                        Text(String.format("%.1f dB", currentPeak), color = if (currentPeak > -0.1f) Color.Red else LoopixTheme.colors.active)
                    }
                }
                
                Column(modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(LoopixTheme.colors.panelBackground).padding(8.dp)) {
                    Text("STEREO & PHASE", color = LoopixTheme.colors.brand, style = LoopixTheme.typography.labelSmall)
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("PHASE CORRELATION: ${String.format("%.2f", correlation)}", color = if (correlation < 0f) Color.Red else LoopixTheme.colors.brand, fontSize = 14.sp)
                    Text(if (correlation < 0f) "OUT OF PHASE" else "IN PHASE", color = LoopixTheme.colors.textSecondary, fontSize = 10.sp)
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("DYNAMIC RANGE: ${String.format("%.1f", masteringEngine.loudness.dynamicRange.value)} dB", color = LoopixTheme.colors.brand, fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
fun MasteringSuiteContentUI(
    masteringEngine: MasteringEngine,
    showBrowser: () -> Unit,
    applyPreset: (String) -> Unit
) {
    val masterTrack by masteringEngine.masterTrack.collectAsState()
    var expandedPluginId by remember { mutableStateOf<String?>(null) }
    var advancedPluginId by remember { mutableStateOf<String?>(null) }
    
    // Modular FX Chain
    Column(modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)).background(LoopixTheme.colors.surface).padding(16.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("MASTER FX CHAIN", color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelSmall)
            Button(onClick = { applyPreset("Dynamic") }, colors = ButtonDefaults.buttonColors(containerColor = LoopixTheme.colors.brand)) {
                Text("MASTER ASSISTANT", color = Color.Black, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        
        val scrollState = rememberScrollState()
        Column(modifier = Modifier.weight(1f).verticalScroll(scrollState).padding(end = 8.dp)) {
            masterTrack.fx.forEachIndexed { index, plugin ->
                var dragOffset by remember { mutableStateOf(0f) }
                
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset(y = dragOffset.dp)
                        .clip(RoundedCornerShape(LoopixTheme.dimensions.borderRadiusSmall))
                        .background(LoopixTheme.colors.surfaceHeader)
                        .border(LoopixTheme.dimensions.border, if (plugin.isBypassed) LoopixTheme.colors.border else LoopixTheme.colors.brand.copy(alpha = 0.7f), RoundedCornerShape(LoopixTheme.dimensions.borderRadiusSmall))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .pointerInput(plugin.id) {
                                detectTapGestures(
                                    onTap = { expandedPluginId = if (expandedPluginId == plugin.id) null else plugin.id },
                                    onDoubleTap = { advancedPluginId = if (advancedPluginId == plugin.id) null else plugin.id }
                                )
                            }
                            .pointerInput(index) {
                                detectDragGesturesAfterLongPress(
                                    onDragEnd = { dragOffset = 0f },
                                    onDragCancel = { dragOffset = 0f },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragOffset += dragAmount.y
                                        if (dragOffset > 80f && index < masterTrack.fx.size - 1) {
                                            val newFx = masterTrack.fx.toMutableList()
                                            val p = newFx.removeAt(index)
                                            newFx.add(index + 1, p)
                                            NativeAudioEngine.reorderPlugin(masterTrack.mixerChannelBinding, p.nativePluginId, index + 1)
                                            masteringEngine.updateMasterTrack(masterTrack.copy(fx = newFx))
                                            dragOffset = 0f
                                        } else if (dragOffset < -80f && index > 0) {
                                            val newFx = masterTrack.fx.toMutableList()
                                            val p = newFx.removeAt(index)
                                            newFx.add(index - 1, p)
                                            NativeAudioEngine.reorderPlugin(masterTrack.mixerChannelBinding, p.nativePluginId, index - 1)
                                            masteringEngine.updateMasterTrack(masterTrack.copy(fx = newFx))
                                            dragOffset = 0f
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
                            Text(if (plugin.isBypassed) "Bypassed • Tap to edit" else "Active • Tap to edit • Long press to reorder", color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelMini)
                        }
                        Row {
                            TextButton(onClick = { 
                                val bypass = !plugin.isBypassed
                                NativeAudioEngine.setPluginBypass(masterTrack.mixerChannelBinding, plugin.nativePluginId, bypass)
                                val newFx = masterTrack.fx.map { if (it.id == plugin.id) it.copy(isBypassed = bypass) else it }
                                masteringEngine.updateMasterTrack(masterTrack.copy(fx = newFx))
                            }) {
                                Text(if (plugin.isBypassed) "ENABLE" else "BYPASS", color = LoopixTheme.colors.textSecondary, fontSize = 10.sp)
                            }
                            TextButton(onClick = { 
                                NativeAudioEngine.removePlugin(masterTrack.mixerChannelBinding, plugin.nativePluginId)
                                val newFx = masterTrack.fx.filter { it.id != plugin.id }
                                masteringEngine.updateMasterTrack(masterTrack.copy(fx = newFx))
                            }) {
                                Text("X", color = LoopixTheme.colors.errorTitle, fontSize = 12.sp)
                            }
                        }
                    }

                    if (expandedPluginId == plugin.id) {
                        PluginEditorHost(
                            plugin = plugin,
                            trackId = "master",
                            nativeTrackId = masterTrack.mixerChannelBinding,
                            fxIndex = masterTrack.fx.indexOfFirst { it.id == plugin.id },
                            onParameterChange = { paramIndex, value ->
                                val fxIndex = masterTrack.fx.indexOfFirst { it.id == plugin.id }
                                if (fxIndex != -1) {
                                    com.example.audio.NativeAudioEngine.setFxParameter(masterTrack.mixerChannelBinding, fxIndex, paramIndex, value)
                                    val state = plugin.pluginState.toMutableMap()
                                    state[paramIndex.toString()] = value
                                    val newFx = masterTrack.fx.map { if (it.id == plugin.id) it.copy(pluginState = state) else it }
                                    masteringEngine.updateMasterTrack(masterTrack.copy(fx = newFx))
                                }
                            }
                        )
                    }
                    
                    if (advancedPluginId == plugin.id) {
                        Box(modifier = Modifier.fillMaxWidth().padding(8.dp).background(LoopixTheme.colors.panelBackground)) {
                            Text("Advanced controls visible", color = LoopixTheme.colors.textSecondary, fontSize = 10.sp)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(LoopixTheme.dimensions.borderRadius))
                    .border(LoopixTheme.dimensions.thinBorder, LoopixTheme.colors.brand.copy(alpha = 0.5f), RoundedCornerShape(LoopixTheme.dimensions.borderRadius))
                    .clickable { showBrowser() },
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("+ ADD MASTER FX", color = LoopixTheme.colors.brand.copy(alpha = 0.8f), style = LoopixTheme.typography.labelSmall)
                }
            }
        }
    }
}
