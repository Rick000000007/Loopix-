package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.*
import com.example.arrangement.ArrangementEngine
import com.example.midi.PianoRollEngine
import com.example.ui.theme.LoopixTheme
import com.example.project.ProjectEngine
import com.example.project.ExportEngine
import com.example.audio.NativeAudioEngine
import kotlinx.coroutines.launch

@Composable
fun DawWorkspace(
    modifier: Modifier = Modifier,
    arrangementEngine: ArrangementEngine,
    pianoRollEngine: PianoRollEngine,
    layoutEngine: WorkspaceLayoutEngine,
    projectEngine: ProjectEngine,
    exportEngine: ExportEngine,
    masteringEngine: com.example.mastering.MasteringEngine,
    performanceEngine: com.example.performance.PerformanceEngine,
    sequencerEngine: com.example.sequencer.StepSequencerEngine
) {
    val centerMode by layoutEngine.centerMode.collectAsState()
    val rightPanelTrackId by layoutEngine.rightPanelTrackId.collectAsState()
    val isBottomPanelExpanded by layoutEngine.isBottomPanelExpanded.collectAsState()
    val isFullscreenMixer by layoutEngine.isFullscreenMixer.collectAsState()
    val isFullscreenMastering by layoutEngine.isFullscreenMastering.collectAsState()
    val fullscreenNovaSynthTrackId by layoutEngine.fullscreenSynthTrackId.collectAsState()
    val fullscreenSynthPluginId by layoutEngine.fullscreenSynthPluginId.collectAsState()
    
    val project by arrangementEngine.project.collectAsState()
    val activeTrackId by arrangementEngine.activeTrackId.collectAsState()

    // Global playhead updater
    LaunchedEffect(arrangementEngine) {
        // Playhead loop (fast)
        launch {
            while(true) {
                try {
                    val currentBeat = com.example.audio.NativeAudioEngine.getPlayheadPosition()
                    arrangementEngine.updatePlayhead(currentBeat)
                    
                    if (arrangementEngine.isPlaying.value && !arrangementEngine.timelineState.isLoopEnabled.value) {
                        var rawEnd = 0.0
                        
                        // Avoid allocations in 60fps loop: iterate instead of flatMap
                        val currentProject = arrangementEngine.project.value
                        for (track in currentProject.tracks) {
                            for (clip in track.clips) {
                                if (clip.endBeat > rawEnd) rawEnd = clip.endBeat
                            }
                        }
                        
                        val automationClips = arrangementEngine.automationEngine.clips.value
                        for (clip in automationClips) {
                            if (clip.endBeat > rawEnd) rawEnd = clip.endBeat
                        }
                        
                        val projectEndBeat = if (rawEnd <= 0.0) 4.0 else kotlin.math.ceil(rawEnd)
                        
                        // Stop automatically when reaching the project end bar
                        if (currentBeat >= projectEndBeat) {
                            arrangementEngine.stop()
                        }
                    }
                } catch(e: Exception) { }
                kotlinx.coroutines.delay(16) // ~60fps refresh rate
            }
        }
        // Meters loop (slower)
        launch {
            while(true) {
                try {
                    com.example.audio.NativeAudioEngine.pollLevels()
                } catch(e: Exception) { }
                kotlinx.coroutines.delay(40) // ~25fps meter refresh
            }
        }
    }

    // Synchronize Piano Roll to Active Track
    LaunchedEffect(activeTrackId, centerMode) {
        if (activeTrackId != null && centerMode == CenterPanelMode.PIANO_ROLL) {
            val currentTrack = project.tracks.find { it.id == activeTrackId }
            if (currentTrack != null) {
                val clip = currentTrack.clips.firstOrNull()
                if (clip != null) {
                    pianoRollEngine.openClip(clip)
                } else {
                    // Create a default clip on the track, and open its MIDI details.
                    arrangementEngine.addClip(currentTrack.id, 0.0, 16.0)
                    kotlinx.coroutines.delay(80) // let state flow propagate
                    val reloadedTrack = arrangementEngine.project.value.tracks.find { it.id == activeTrackId }
                    val reloadedClip = reloadedTrack?.clips?.firstOrNull()
                    if (reloadedClip != null) {
                        pianoRollEngine.openClip(reloadedClip)
                    }
                }
            }
        }
    }

    // Synchronize Modular Rack to Active Track
    LaunchedEffect(activeTrackId) {
        if (activeTrackId != null && rightPanelTrackId != null) {
            layoutEngine.openRackForTrack(activeTrackId!!)
        }
    }

    // Fullscreen overrides
    if (isFullscreenMastering) {
        MasteringUI(engine = arrangementEngine, projectEngine = projectEngine, exportEngine = exportEngine, masteringEngine = masteringEngine, onClose = { layoutEngine.toggleFullscreenMastering() })
        return
    }

    if (isFullscreenMixer) {
        MixerWorkspace(
            modifier = modifier,
            engine = arrangementEngine,
            onClose = { layoutEngine.toggleFullscreenMixer() },
            onOpenRack = { track -> layoutEngine.openRackForTrack(track.id); layoutEngine.toggleFullscreenMixer() },
            onOpenMastering = { layoutEngine.toggleFullscreenMastering() }
        )
        return
    }

    if (fullscreenNovaSynthTrackId != null) {
        val fullscreenTrack = project.tracks.find { it.mixerChannelBinding == fullscreenNovaSynthTrackId }
        val trackName = fullscreenTrack?.name ?: "Synth Master"
        val activeAccent = com.example.ui.theme.LocalTrackAccentColor.current
        
        var showKeyboardInFullscreen by remember { mutableStateOf(false) }

        Box(
            modifier = modifier
                .fillMaxSize()
                .background(LoopixTheme.colors.background)
                .clickable(enabled = true, onClick = {}) // block touch dispatch to background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp)
            ) {
                // Header of Fullscreen Editor
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(LoopixTheme.colors.surfaceHeader, RoundedCornerShape(6.dp))
                        .border(1.dp, LoopixTheme.colors.border, RoundedCornerShape(6.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "NOVASYNTH WORKSPACE",
                            color = activeAccent,
                            style = LoopixTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        )
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .background(LoopixTheme.colors.textSecondary, shape = androidx.compose.foundation.shape.CircleShape)
                        )
                        Text(
                            text = "TRACK: ${trackName.uppercase()}",
                            color = activeAccent,
                            style = LoopixTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Floating [X] Close Button, prominent and touch-friendly
                        IconButton(
                            onClick = { layoutEngine.closeFullscreenSynth() },
                            modifier = Modifier
                                .size(32.dp)
                                .background(LoopixTheme.colors.surface, RoundedCornerShape(16.dp))
                                .border(1.dp, LoopixTheme.colors.border, RoundedCornerShape(16.dp))
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Close Fullscreen Editor",
                                tint = LoopixTheme.colors.textPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                val synthName = fullscreenTrack?.synths?.find { it.id == fullscreenSynthPluginId }?.name ?: "NovaSynth"

                if (synthName == "Sampler") {
                    com.example.plugins.synths.sampler.ui.SamplerUI(
                        trackId = fullscreenNovaSynthTrackId ?: 1,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                } else {
                    // Complete rich advanced NovaSynth plugin page
                    com.example.plugins.synths.novasynth.ui.NovaSynthUI(
                        trackId = fullscreenNovaSynthTrackId ?: 1,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        onToggleKeyboard = { showKeyboardInFullscreen = !showKeyboardInFullscreen },
                        isKeyboardVisible = showKeyboardInFullscreen
                    )
                }
                
                if (showKeyboardInFullscreen) {
                    val bindingId = fullscreenTrack?.mixerChannelBinding ?: 1
                    Box(modifier = Modifier.fillMaxWidth().height(250.dp).padding(top = 8.dp)) {
                        FullscreenKeyboardPanel(trackId = bindingId, arrangementEngine = arrangementEngine)
                    }
                }
            }
        }
        return
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize().background(LoopixTheme.colors.background)) {
        val currentMaxWidth = if (maxWidth.value.isFinite()) maxWidth else 800.dp
        val currentMaxHeight = if (maxHeight.value.isFinite()) maxHeight else 600.dp
        
        var rightPanelWidth by remember(currentMaxWidth) { mutableStateOf(currentMaxWidth * 0.4f) }
        var bottomPanelHeight by remember(currentMaxHeight) { mutableStateOf(currentMaxHeight * 0.35f) }

        Column(modifier = Modifier.fillMaxSize()) {
            // Main Top Bar (controls workspace panels and transport)
            WorkspaceTopBar(layoutEngine = layoutEngine, engine = arrangementEngine, projectEngine = projectEngine, exportEngine = exportEngine)
            
            // Middle section (Left, Center, Right)
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                // Center
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (centerMode) {
                        CenterPanelMode.ARRANGEMENT -> {
                            ArrangementTimelineView(
                                engine = arrangementEngine,
                                onClipDoubleTap = { clip ->
                                    val track = arrangementEngine.project.value.tracks.find { it.id == clip.trackId }
                                    if (track?.type == com.example.arrangement.TrackType.DRUM) {
                                        sequencerEngine.openClip(clip)
                                        layoutEngine.setCenterMode(CenterPanelMode.DRUM_SEQUENCER)
                                    } else {
                                        pianoRollEngine.openClip(clip)
                                        layoutEngine.setCenterMode(CenterPanelMode.PIANO_ROLL)
                                    }
                                },
                                onOpenMixer = { layoutEngine.toggleFullscreenMixer() }
                            )
                        }
                        CenterPanelMode.PIANO_ROLL -> {
                            PianoRollView(
                                pianoRollEngine = pianoRollEngine,
                                arrangementEngine = arrangementEngine,
                                onClose = {
                                    pianoRollEngine.closeClip()
                                    layoutEngine.setCenterMode(CenterPanelMode.ARRANGEMENT)
                                }
                            )
                        }
                        CenterPanelMode.PERFORMANCE -> {
                            com.example.performance.PerformanceWorkspace(
                                engine = performanceEngine,
                                arrangementEngine = arrangementEngine
                            )
                        }
                        CenterPanelMode.DRUM_SEQUENCER -> {
                            DrumSequencerUI(
                                engine = arrangementEngine,
                                sequencerEngine = sequencerEngine,
                                onClose = {
                                    sequencerEngine.closeClip()
                                    layoutEngine.setCenterMode(CenterPanelMode.ARRANGEMENT)
                                }
                            )
                        }
                    }
                }
                
                // Right Panel Divider & Content
                if (rightPanelTrackId != null) {
                    val track = project.tracks.find { it.id == rightPanelTrackId }
                    // Resizer
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(8.dp)
                            .background(LoopixTheme.colors.background)
                            .draggable(
                                state = rememberDraggableState { delta ->
                                    // Reverse delta because dragging left means larger right panel
                                    rightPanelWidth = (rightPanelWidth - (delta / 2).dp).coerceIn(150.dp, maxOf(150.dp, currentMaxWidth * 0.8f))
                                },
                                orientation = Orientation.Horizontal
                            )
                    ) {
                        Box(modifier = Modifier.align(Alignment.Center).fillMaxHeight(0.2f).width(2.dp).background(LoopixTheme.colors.borderLight))
                    }
                    
                    Box(modifier = Modifier.width(rightPanelWidth).fillMaxHeight()) {
                        ModularRackWorkspace(
                            engine = arrangementEngine,
                            track = track,
                            onOpenFullscreenSynth = { trackId, pluginId ->
                                layoutEngine.openFullscreenSynth(trackId, pluginId)
                            },
                            onClose = { layoutEngine.closeRack() }
                        )
                    }
                }
            }
            
            // Bottom Panel Divider & Content
            if (isBottomPanelExpanded) {
                 Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .background(LoopixTheme.colors.background)
                        .draggable(
                            state = rememberDraggableState { delta ->
                                bottomPanelHeight = (bottomPanelHeight - (delta / 2).dp).coerceIn(100.dp, maxOf(100.dp, currentMaxHeight * 0.8f))
                            },
                            orientation = Orientation.Vertical
                        )
                ) {
                    Box(modifier = Modifier.align(Alignment.Center).fillMaxWidth(0.2f).height(2.dp).background(LoopixTheme.colors.borderLight))
                }

                Box(modifier = Modifier.fillMaxWidth().height(bottomPanelHeight).background(LoopixTheme.colors.panelBackground)) {
                    val activeTrack = project.tracks.find { it.id == activeTrackId }
                    val bindingId = activeTrack?.mixerChannelBinding ?: 1

                    val selectedClipIds by arrangementEngine.clipInteractionEngine.selectedClipIds.collectAsState()
                    val selectedClipId = if (selectedClipIds.size == 1) selectedClipIds.first() else null
                    val selectedClip = project.tracks.flatMap { it.clips }.find { it.id == selectedClipId }

                    if (selectedClip != null && selectedClip.isAudio) {
                        AudioClipEditorPanel(clip = selectedClip, engine = arrangementEngine)
                    } else {
                        FullscreenKeyboardPanel(trackId = bindingId, arrangementEngine = arrangementEngine)
                    }
                }
            }
        }
    }
}

@Composable
fun TopBarIconActionButton(icon: androidx.compose.ui.graphics.vector.ImageVector, isActive: Boolean, activeColor: Color = LoopixTheme.colors.textPrimary, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clickable(onClick = onClick)
            .background(
                if (isActive) LoopixTheme.colors.borderLight else Color.Transparent,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(LoopixTheme.dimensions.borderRadiusSmall)
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (isActive) activeColor else LoopixTheme.colors.textSecondary,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
fun WorkspaceTopBar(
    layoutEngine: WorkspaceLayoutEngine, 
    engine: ArrangementEngine,
    projectEngine: ProjectEngine,
    exportEngine: ExportEngine
) {
    val centerMode by layoutEngine.centerMode.collectAsState()
    val rightPanelTrackId by layoutEngine.rightPanelTrackId.collectAsState()
    val activeTrackId by engine.activeTrackId.collectAsState()
    val isBottomPanelExpanded by layoutEngine.isBottomPanelExpanded.collectAsState()
    val project by engine.project.collectAsState()
    val isPlaying by engine.isPlaying.collectAsState()
    val isLoopEnabled by engine.timelineState.isLoopEnabled.collectAsState()
    val isRecording by engine.recordingEngine.isRecording.collectAsState()
    val isMetronome by engine.metronomeEngine.isEnabled.collectAsState()
    val snapMode by engine.snapState.snapMode.collectAsState()
    val isSnapEnabled = snapMode != com.example.arrangement.SnapMode.OFF
    
    val coroutineScope = rememberCoroutineScope()
    val isDirty by projectEngine.isDirty.collectAsState()

    var projectMenuExpanded by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showPerformanceSettings by remember { mutableStateOf(false) }
    var showAudioDeviceManager by remember { mutableStateOf(false) }
    var showTimeSigDialog by remember { mutableStateOf(false) }
    
    var showSaveDialog by remember { mutableStateOf(false) }
    var showSaveAsDialog by remember { mutableStateOf(false) }
    var showProjectBrowser by remember { mutableStateOf(false) }
    var saveAsName by remember { mutableStateOf(project.name) }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    
    if (showProjectBrowser) {
        ProjectBrowserDialog(
            projectEngine = projectEngine,
            onDismiss = { showProjectBrowser = false },
            onLoadProject = { file ->
                showProjectBrowser = false
                val performLoad: () -> Unit = {
                    coroutineScope.launch { 
                        val name = file.nameWithoutExtension
                        // Handle version extensions if they exist, but normally .lxp is base 
                        val cleanName = if (name.contains(".v")) name.substringBefore(".v") else name 
                        val p = projectEngine.loadProject(cleanName)
                        if (p != null) {
                            engine.loadProject(p)
                            projectEngine.markClean()
                        }
                    }
                }
                if (isDirty) {
                    pendingAction = performLoad
                    showSaveDialog = true
                } else {
                    performLoad()
                }
            }
        )
    }

    if (showSaveDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showSaveDialog = false; pendingAction = null },
            title = { Text("Save Project?") },
            text = { Text("Save changes to '${project.name}'?") },
            confirmButton = {
                androidx.compose.material3.Button(onClick = {
                    showSaveDialog = false
                    coroutineScope.launch { 
                        if (project.name == "New Project" || project.name.isBlank()) {
                            showSaveAsDialog = true // Redirect to Save As
                        } else {
                        	projectEngine.saveProject(engine.project.value, project.name)
                        	pendingAction?.invoke()
                        	pendingAction = null
                        }
                    }
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = {
                    showSaveDialog = false
                    pendingAction?.invoke()
                    pendingAction = null
                }) {
                    Text("Don't Save")
                }
            }
        )
    }

    if (showSaveAsDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showSaveAsDialog = false; pendingAction = null },
            title = { Text("Save Project As") },
            text = { 
                androidx.compose.material3.OutlinedTextField(
                    value = saveAsName,
                    onValueChange = { saveAsName = it },
                    label = { Text("Project Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                androidx.compose.material3.Button(onClick = {
                    showSaveAsDialog = false
                    val newName = if (saveAsName.isNotBlank()) saveAsName else "Untitled Project"
                    coroutineScope.launch { 
                        projectEngine.saveProject(engine.project.value.copy(name = newName), newName)
                        pendingAction?.invoke()
                        pendingAction = null
                    }
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = {
                    showSaveAsDialog = false
                    pendingAction = null
                }) {
                    Text("Cancel")
                }
            }
        )
    }

    
    if (showPerformanceSettings) {
        PerformanceSettingsPanel(engine = engine, onDismiss = { showPerformanceSettings = false })
    }

    if (showAudioDeviceManager) {
        val context = androidx.compose.ui.platform.LocalContext.current
        val deviceManager = remember(context) { com.example.audio.AudioDeviceManager(context) }
        
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showAudioDeviceManager = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(modifier = Modifier.fillMaxSize(0.9f).clip(RoundedCornerShape(16.dp))) {
                com.example.ui.AudioDeviceManagerUI(
                    deviceManager = deviceManager,
                    onClose = { showAudioDeviceManager = false }
                )
            }
        }
        
        DisposableEffect(deviceManager) {
            onDispose {
                deviceManager.cleanup()
            }
        }
    }

    if (showTimeSigDialog) {
        TimeSigAndMetronomeDialog(
            project = project,
            metronomeEngine = engine.metronomeEngine,
            onDismissRequest = { showTimeSigDialog = false },
            onTimeSigChanged = { num, den -> engine.setTimeSignature(num, den) }
        )
    }
    
    if (showExportDialog) {
        ExportDialog(
            onDismiss = { showExportDialog = false },
            onExport = { format, sr, bd, q ->
                showExportDialog = false
                coroutineScope.launch {
                    NativeAudioEngine.setExportConfig(sr, bd, q)
                    exportEngine.exportAudio("MyExport_Audio", 0.0, 16.0, format)
                }
            },
            onExportStems = { format, sr, bd, q ->
                showExportDialog = false    
                coroutineScope.launch {
                    NativeAudioEngine.setExportConfig(sr, bd, q)
                    exportEngine.exportStems("Stem", 0.0, 16.0, format)
                }
            },
            onExportZip = {
                showExportDialog = false
                coroutineScope.launch {
                    exportEngine.exportProjectZip("MyProject_Export")
                }
            },
            onExportMidi = {
                showExportDialog = false
                coroutineScope.launch {
                    exportEngine.exportMidi("MyExport_MIDI")
                }
            }
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(LoopixTheme.dimensions.topBarHeight)
            .background(LoopixTheme.colors.surfaceHeader)
            .border(width = 1.dp, color = LoopixTheme.colors.border, shape = androidx.compose.foundation.shape.RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp))
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val activeAccent = com.example.ui.theme.LocalTrackAccentColor.current
        
        // Settings / Performance Panel / Logo
        Box(modifier = Modifier.clickable { showPerformanceSettings = true }.padding(4.dp)) {
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(id = com.example.R.drawable.loopix_logo),
                contentDescription = "Loopix Logo",
                modifier = Modifier.height(24.dp).widthIn(max = 80.dp)
            )
        }
        
        Spacer(modifier = Modifier.width(8.dp))

        // Document Actions
        Row(modifier = Modifier.background(LoopixTheme.colors.background, shape = androidx.compose.foundation.shape.RoundedCornerShape(LoopixTheme.dimensions.borderRadius)).padding(2.dp)) {
            Box {
                TopBarIconActionButton(icon = Icons.Outlined.Folder, isActive = projectMenuExpanded, onClick = { projectMenuExpanded = true })
                DropdownMenu(
                    expanded = projectMenuExpanded,
                    onDismissRequest = { projectMenuExpanded = false },
                    modifier = Modifier.background(LoopixTheme.colors.panelBackground)
                ) {
                    DropdownMenuItem(text = { Text("New Project", color = LoopixTheme.colors.textPrimary) }, onClick = { 
                        projectMenuExpanded = false
                        val performNew: () -> Unit = { engine.loadProject(com.example.arrangement.DawProject()); projectEngine.markClean() }
                        if (isDirty) {
                            pendingAction = performNew
                            showSaveDialog = true
                        } else {
                            performNew()
                        }
                    })
                    DropdownMenuItem(text = { Text("Load Project", color = LoopixTheme.colors.textPrimary) }, onClick = { 
                        projectMenuExpanded = false
                        showProjectBrowser = true
                    })
                    DropdownMenuItem(text = { Text("Save As...", color = LoopixTheme.colors.textPrimary) }, onClick = { 
                        projectMenuExpanded = false
                        saveAsName = project.name
                        showSaveAsDialog = true
                    })
                    DropdownMenuItem(text = { Text("Export Project...", color = LoopixTheme.colors.textPrimary) }, onClick = { projectMenuExpanded = false; showExportDialog = true })
                }
            }
            TopBarIconActionButton(
                icon = Icons.Outlined.Save,
                isActive = isDirty,
                onClick = {
                    if (project.name == "New Project" || project.name.isBlank()) {
                        saveAsName = project.name
                        showSaveAsDialog = true
                    } else {
                        coroutineScope.launch { projectEngine.saveProject(engine.project.value, project.name) }
                    }
                }
            )
            TopBarIconActionButton(icon = Icons.AutoMirrored.Outlined.Undo, isActive = false, onClick = { engine.undo() })
            TopBarIconActionButton(icon = Icons.AutoMirrored.Outlined.Redo, isActive = false, onClick = { engine.redo() })
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Transport Controls
        Row(modifier = Modifier.background(LoopixTheme.colors.background, shape = androidx.compose.foundation.shape.RoundedCornerShape(LoopixTheme.dimensions.borderRadius)).padding(2.dp)) {
            TopBarIconActionButton(icon = Icons.Filled.PlayArrow, isActive = isPlaying, activeColor = LoopixTheme.colors.active, onClick = { if (isPlaying) engine.pause() else engine.play() })
            TopBarIconActionButton(icon = Icons.Filled.Stop, isActive = false, onClick = { if (isRecording) engine.toggleRecord() else engine.stop() })
            TopBarIconActionButton(icon = Icons.Filled.FiberManualRecord, isActive = isRecording, activeColor = LoopixTheme.colors.errorTitle, onClick = { engine.toggleRecord() })
            TopBarIconActionButton(icon = Icons.Outlined.Loop, isActive = isLoopEnabled, activeColor = LoopixTheme.colors.active, onClick = { engine.timelineState.setLoopEnabled(!isLoopEnabled) })
        }
        
        Spacer(modifier = Modifier.width(16.dp))

        // BPM & Time Signature
        BpmControl(
            bpm = project.bpm,
            timeSignature = project.timeSignature,
            onBpmChanged = { newBpm -> engine.setBpm(newBpm) },
            onTimeSigClicked = { showTimeSigDialog = true }
        )

        Spacer(modifier = Modifier.width(16.dp))

        // Tooling
        Row(modifier = Modifier.background(LoopixTheme.colors.background, shape = androidx.compose.foundation.shape.RoundedCornerShape(LoopixTheme.dimensions.borderRadius)).padding(2.dp)) {
            TopBarIconActionButton(icon = Icons.Outlined.Timer, isActive = isMetronome, activeColor = LoopixTheme.colors.active, onClick = { engine.metronomeEngine.setEnabled(!isMetronome) })
            TopBarIconActionButton(icon = Icons.Outlined.GridOn, isActive = isSnapEnabled, activeColor = LoopixTheme.colors.active, onClick = { engine.snapState.toggleSnap() })
        }

        Spacer(modifier = Modifier.width(16.dp))

        // Workspace Panels (Mixer, Piano Roll, Rack, Keys)
        Row(modifier = Modifier.background(LoopixTheme.colors.background, shape = androidx.compose.foundation.shape.RoundedCornerShape(LoopixTheme.dimensions.borderRadius)).padding(2.dp)) {
            TopBarIconActionButton(icon = Icons.Outlined.Tune, isActive = false, onClick = { layoutEngine.toggleFullscreenMixer() })
            TopBarIconActionButton(icon = Icons.Outlined.Piano, isActive = centerMode == CenterPanelMode.PIANO_ROLL, onClick = { if(centerMode != CenterPanelMode.PIANO_ROLL) layoutEngine.setCenterMode(CenterPanelMode.PIANO_ROLL) else layoutEngine.setCenterMode(CenterPanelMode.ARRANGEMENT) })
            TopBarIconActionButton(icon = Icons.Outlined.DashboardCustomize, isActive = rightPanelTrackId != null, onClick = { 
                if (rightPanelTrackId != null) layoutEngine.closeRack() 
                else {
                    val fallbackId = activeTrackId ?: project.tracks.firstOrNull()?.id
                    fallbackId?.let { layoutEngine.openRackForTrack(it) }
                }
            })
            TopBarIconActionButton(icon = Icons.Outlined.Keyboard, isActive = isBottomPanelExpanded, onClick = { layoutEngine.toggleBottomPanel() })
        }
        
        Spacer(modifier = Modifier.weight(1f))
        
        PerformanceOverlay(modifier = Modifier.height(LoopixTheme.dimensions.topBarHeight - 16.dp))
        
        TopBarIconActionButton(icon = Icons.Outlined.Headset, isActive = showAudioDeviceManager, onClick = { showAudioDeviceManager = true })
        TopBarIconActionButton(icon = Icons.Outlined.Settings, isActive = showPerformanceSettings, onClick = { showPerformanceSettings = true })
    }
}

@Composable
fun TopBarIconButton(text: String, isActive: Boolean, activeColor: Color = LoopixTheme.colors.textPrimary, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clickable(onClick = onClick)
            .background(
                if (isActive) LoopixTheme.colors.borderLight else Color.Transparent,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(LoopixTheme.dimensions.borderRadiusSmall)
            )
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            color = if (isActive) activeColor else LoopixTheme.colors.textSecondary,
            style = LoopixTheme.typography.labelSmall
        )
    }
}

@Composable
fun TopBarViewButton(text: String, isActive: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clickable(onClick = onClick)
            .background(
                if (isActive) LoopixTheme.colors.borderLight else Color.Transparent,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(LoopixTheme.dimensions.borderRadiusSmall)
            )
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            color = if (isActive) LoopixTheme.colors.textPrimary else LoopixTheme.colors.textSecondary,
            style = LoopixTheme.typography.labelSmall
        )
    }
}

@Composable
fun BpmControl(
    bpm: Double,
    timeSignature: com.example.arrangement.TimeSignature,
    onBpmChanged: (Double) -> Unit,
    onTimeSigClicked: () -> Unit
) {
    var showEditor by remember { mutableStateOf(false) }
    var dragAccumulator by remember { mutableStateOf(0f) }

    Row(
        modifier = Modifier
            .background(LoopixTheme.colors.background, shape = androidx.compose.foundation.shape.RoundedCornerShape(LoopixTheme.dimensions.borderRadius))
            .padding(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // BPM Display
        Box(
            modifier = Modifier
                .clickable { showEditor = true }
                .draggable(
                    state = rememberDraggableState { delta ->
                        dragAccumulator += delta
                        if (kotlin.math.abs(dragAccumulator) > 5f) {
                            val change = if (dragAccumulator > 0) 1.0 else -1.0
                            val newBpm = (bpm + change).coerceIn(20.0, 400.0)
                            onBpmChanged(newBpm)
                            dragAccumulator = 0f
                        }
                    },
                    orientation = Orientation.Horizontal
                )
                .background(Color.Transparent, shape = androidx.compose.foundation.shape.RoundedCornerShape(LoopixTheme.dimensions.borderRadiusSmall))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            val formattedBpm = if (bpm % 1.0 == 0.0) bpm.toInt().toString() else "%.1f".format(bpm)
            Text(
                text = "$formattedBpm BPM",
                color = LoopixTheme.colors.textPrimary,
                style = LoopixTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.width(4.dp))

        // Time Signature Display
        Box(
            modifier = Modifier
                .clickable { onTimeSigClicked() }
                .background(Color.Transparent, shape = androidx.compose.foundation.shape.RoundedCornerShape(LoopixTheme.dimensions.borderRadiusSmall))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "${timeSignature.numerator}/${timeSignature.denominator}",
                color = LoopixTheme.colors.textSecondary,
                style = LoopixTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }

    if (showEditor) {
        AlertDialog(
            onDismissRequest = { showEditor = false },
            containerColor = LoopixTheme.colors.panelBackground,
            title = { Text("Edit BPM", color = LoopixTheme.colors.textPrimary, style = LoopixTheme.typography.titleMedium) },
            text = {
                var textValue by remember { mutableStateOf(if (bpm % 1.0 == 0.0) bpm.toInt().toString() else bpm.toString()) }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { 
                            val next = (bpm - 1.0).coerceIn(20.0, 400.0)
                            onBpmChanged(next)
                            textValue = if (next % 1.0 == 0.0) next.toInt().toString() else next.toString()
                        }) {
                            Icon(Icons.Filled.Remove, contentDescription = "Decrease BPM", tint = LoopixTheme.colors.textPrimary)
                        }
                        
                        OutlinedTextField(
                            value = textValue,
                            onValueChange = { newText ->
                                textValue = newText
                                newText.toDoubleOrNull()?.let { 
                                    if (it in 20.0..400.0) {
                                        onBpmChanged(it)
                                    }
                                }
                            },
                            modifier = Modifier.width(100.dp),
                            textStyle = androidx.compose.ui.text.TextStyle(color = LoopixTheme.colors.textPrimary, textAlign = androidx.compose.ui.text.style.TextAlign.Center, fontSize = 20.sp),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = LoopixTheme.colors.active,
                                unfocusedBorderColor = LoopixTheme.colors.borderLight,
                                focusedTextColor = LoopixTheme.colors.textPrimary,
                                unfocusedTextColor = LoopixTheme.colors.textPrimary
                            )
                        )

                        IconButton(onClick = { 
                            val next = (bpm + 1.0).coerceIn(20.0, 400.0)
                            onBpmChanged(next)
                            textValue = if (next % 1.0 == 0.0) next.toInt().toString() else next.toString()
                        }) {
                            Icon(Icons.Filled.Add, contentDescription = "Increase BPM", tint = LoopixTheme.colors.textPrimary)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showEditor = false }) {
                    Text("OK", color = LoopixTheme.colors.active)
                }
            }
        )
    }
}

@Composable
fun ExportDialog(
    onDismiss: () -> Unit,
    onExport: (ExportEngine.ExportFormat, sampleRate: Int, bitDepth: Int, quality: Int) -> Unit,
    onExportStems: (ExportEngine.ExportFormat, sampleRate: Int, bitDepth: Int, quality: Int) -> Unit,
    onExportZip: () -> Unit,
    onExportMidi: () -> Unit
) {
    var selectedFormat by remember { mutableStateOf<ExportEngine.ExportFormat?>(null) }
    var sampleRate by remember { mutableStateOf("48000 Hz") }
    var bitDepth by remember { mutableStateOf("24-bit") }
    var bitrate by remember { mutableStateOf("320 kbps") }
    var normalize by remember { mutableStateOf(false) }
    val activeAccent = com.example.ui.theme.LocalTrackAccentColor.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LoopixTheme.colors.panelBackground,
        title = { Text("Export Project", color = LoopixTheme.colors.textPrimary, style = LoopixTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (selectedFormat == null) {
                    Text("Select export type:", color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.bodyMedium)
                    
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Audio Formats", color = LoopixTheme.colors.textPrimary, style = LoopixTheme.typography.titleMedium)
                        
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { selectedFormat = ExportEngine.ExportFormat.WAV }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = LoopixTheme.colors.surfaceHeader, contentColor = LoopixTheme.colors.textPrimary)) { Text("WAV") }
                            Button(onClick = { selectedFormat = ExportEngine.ExportFormat.FLAC }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = LoopixTheme.colors.surfaceHeader, contentColor = LoopixTheme.colors.textPrimary)) { Text("FLAC") }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { selectedFormat = ExportEngine.ExportFormat.MP3 }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = LoopixTheme.colors.surfaceHeader, contentColor = LoopixTheme.colors.textPrimary)) { Text("MP3") }
                            Button(onClick = { selectedFormat = ExportEngine.ExportFormat.OGG }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = LoopixTheme.colors.surfaceHeader, contentColor = LoopixTheme.colors.textPrimary)) { Text("OGG") }
                        }
                        
                        HorizontalDivider(color = LoopixTheme.colors.borderLight)
                        
                        Text("Other Formats", color = LoopixTheme.colors.textPrimary, style = LoopixTheme.typography.titleMedium)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onExportMidi() }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = LoopixTheme.colors.surfaceHeader, contentColor = LoopixTheme.colors.textPrimary)) { Text("MIDI") }
                            Button(onClick = { onExportZip() }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = LoopixTheme.colors.surfaceHeader, contentColor = LoopixTheme.colors.textPrimary)) { Text("ZIP (Project)") }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { 
                                val sr = if (sampleRate == "48000 Hz") 48000 else 44100
                                val bd = if (bitDepth == "24-bit") 24 else 16
                                onExportStems(ExportEngine.ExportFormat.WAV, sr, bd, 100)
                            }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = LoopixTheme.colors.surfaceHeader, contentColor = activeAccent)) { Text("Export Stems (WAV)") }
                        }
                    }
                } else {
                    Text("Settings: ${selectedFormat?.name}", color = activeAccent, style = LoopixTheme.typography.titleMedium)
                    
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Sample Rate", color = LoopixTheme.colors.textPrimary)
                        Text(sampleRate, color = LoopixTheme.colors.textSecondary, modifier = Modifier.clickable { sampleRate = if (sampleRate == "48000 Hz") "44100 Hz" else "48000 Hz" })
                    }
                    if (selectedFormat == ExportEngine.ExportFormat.WAV || selectedFormat == ExportEngine.ExportFormat.FLAC) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Bit Depth", color = LoopixTheme.colors.textPrimary)
                            Text(bitDepth, color = LoopixTheme.colors.textSecondary, modifier = Modifier.clickable { bitDepth = if (bitDepth == "24-bit") "16-bit" else "24-bit" })
                        }
                    }
                    if (selectedFormat == ExportEngine.ExportFormat.MP3 || selectedFormat == ExportEngine.ExportFormat.OGG) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Bitrate", color = LoopixTheme.colors.textPrimary)
                            Text(bitrate, color = LoopixTheme.colors.textSecondary, modifier = Modifier.clickable { bitrate = if (bitrate == "320 kbps") "192 kbps" else if (bitrate == "192 kbps") "128 kbps" else "320 kbps" })
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Normalize Audio", color = LoopixTheme.colors.textPrimary)
                        Switch(checked = normalize, onCheckedChange = { normalize = it }, colors = SwitchDefaults.colors(checkedThumbColor = LoopixTheme.colors.active, checkedTrackColor = LoopixTheme.colors.active.copy(alpha = 0.5f)))
                    }
                }
            }
        },
        confirmButton = {
            if (selectedFormat != null) {
                TextButton(onClick = { 
                    selectedFormat?.let { format -> 
                        val sr = if (sampleRate == "48000 Hz") 48000 else 44100
                        val bd = if (bitDepth == "24-bit") 24 else 16
                        val q = if (bitrate == "320 kbps") 100 else if (bitrate == "192 kbps") 80 else 60
                        onExport(format, sr, bd, q) 
                    } 
                }) {
                    Text("Export", color = activeAccent)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = {
                if (selectedFormat != null) selectedFormat = null else onDismiss()
            }) {
                Text(if (selectedFormat != null) "Back" else "Cancel", color = LoopixTheme.colors.textSecondary)
            }
        }
    )
}

@Composable
fun TimeSigAndMetronomeDialog(
    project: com.example.arrangement.DawProject,
    metronomeEngine: com.example.recording.MetronomeEngine,
    onDismissRequest: () -> Unit,
    onTimeSigChanged: (Int, Int) -> Unit
) {
    val isEnabled by metronomeEngine.isEnabled.collectAsState()
    val volume by metronomeEngine.volume.collectAsState()
    val soundType by metronomeEngine.soundType.collectAsState()
    val countInBars by metronomeEngine.countInBars.collectAsState()
    val playDuringPlayback by metronomeEngine.playDuringPlayback.collectAsState()
    val playDuringRecording by metronomeEngine.playDuringRecording.collectAsState()
    val latencyCompensationMs by metronomeEngine.latencyCompensationMs.collectAsState()

    var customNumerator by remember(project.timeSignature) { mutableStateOf(project.timeSignature.numerator.toString()) }
    var customDenominator by remember(project.timeSignature) { mutableStateOf(project.timeSignature.denominator.toString()) }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        containerColor = LoopixTheme.colors.panelBackground,
        title = {
            Text(
                text = "Timing & Metronome Settings",
                color = LoopixTheme.colors.textPrimary,
                style = LoopixTheme.typography.titleMedium
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // SECTION 1: TIME SIGNATURE
                Text(
                    text = "Time Signature",
                    color = LoopixTheme.colors.textSecondary,
                    style = LoopixTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )

                // Presets Grid
                val presets = listOf(
                    Pair(2, 4), Pair(3, 4), Pair(4, 4), Pair(5, 4),
                    Pair(6, 8), Pair(7, 8), Pair(9, 8), Pair(12, 8)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                        presets.take(4).forEach { (num, den) ->
                            val isSelected = project.timeSignature.numerator == num && project.timeSignature.denominator == den
                            Button(
                                onClick = {
                                    onTimeSigChanged(num, den)
                                    customNumerator = num.toString()
                                    customDenominator = den.toString()
                                },
                                modifier = Modifier.fillMaxWidth().height(36.dp),
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isSelected) LoopixTheme.colors.active else LoopixTheme.colors.background,
                                    contentColor = LoopixTheme.colors.textPrimary
                                )
                            ) {
                                Text("$num/$den", style = LoopixTheme.typography.labelSmall)
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                        presets.drop(4).forEach { (num, den) ->
                            val isSelected = project.timeSignature.numerator == num && project.timeSignature.denominator == den
                            Button(
                                onClick = {
                                    onTimeSigChanged(num, den)
                                    customNumerator = num.toString()
                                    customDenominator = den.toString()
                                },
                                modifier = Modifier.fillMaxWidth().height(36.dp),
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isSelected) LoopixTheme.colors.active else LoopixTheme.colors.background,
                                    contentColor = LoopixTheme.colors.textPrimary
                                )
                            ) {
                                Text("$num/$den", style = LoopixTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                // Custom Entry Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = customNumerator,
                        onValueChange = {
                            customNumerator = it
                            it.toIntOrNull()?.let { num ->
                                val safeNum = num.coerceIn(1, 32)
                                onTimeSigChanged(safeNum, customDenominator.toIntOrNull() ?: 4)
                            }
                        },
                        label = { Text("Numerator", style = LoopixTheme.typography.bodySmall) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = LoopixTheme.colors.active,
                            unfocusedBorderColor = LoopixTheme.colors.borderLight,
                            focusedTextColor = LoopixTheme.colors.textPrimary,
                            unfocusedTextColor = LoopixTheme.colors.textPrimary
                        )
                    )

                    Text("/", color = LoopixTheme.colors.textPrimary, fontSize = 24.sp)

                    OutlinedTextField(
                        value = customDenominator,
                        onValueChange = {
                            customDenominator = it
                            it.toIntOrNull()?.let { den ->
                                val safeDen = den.coerceIn(1, 32)
                                onTimeSigChanged(customNumerator.toIntOrNull() ?: 4, safeDen)
                            }
                        },
                        label = { Text("Denominator", style = LoopixTheme.typography.bodySmall) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = LoopixTheme.colors.active,
                            unfocusedBorderColor = LoopixTheme.colors.borderLight,
                            focusedTextColor = LoopixTheme.colors.textPrimary,
                            unfocusedTextColor = LoopixTheme.colors.textPrimary
                        )
                    )
                }

                HorizontalDivider(color = LoopixTheme.colors.borderLight, thickness = 1.dp)

                // SECTION 2: METRONOME ENGINE
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Metronome Enable",
                        color = LoopixTheme.colors.textPrimary,
                        style = LoopixTheme.typography.bodyMedium
                    )
                    Switch(
                        checked = isEnabled,
                        onCheckedChange = { metronomeEngine.setEnabled(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = LoopixTheme.colors.active,
                            checkedTrackColor = LoopixTheme.colors.active.copy(alpha = 0.5f)
                        )
                    )
                }

                // Volume slider
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Metronome Level",
                            color = LoopixTheme.colors.textSecondary,
                            style = LoopixTheme.typography.bodyMedium
                        )
                        Text(
                            text = "${(volume * 100).toInt()}%",
                            color = LoopixTheme.colors.textPrimary,
                            style = LoopixTheme.typography.bodyMedium
                        )
                    }
                    Slider(
                        value = volume,
                        onValueChange = { metronomeEngine.setVolume(it) },
                        colors = SliderDefaults.colors(
                            thumbColor = LoopixTheme.colors.active,
                            activeTrackColor = LoopixTheme.colors.active
                        )
                    )
                }

                // Click Sound Type Dropdown / Grid Selection
                Text(
                    text = "Metronome Sound Type",
                    color = LoopixTheme.colors.textSecondary,
                    style = LoopixTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )

                val soundTypes = listOf("Classic Woodblock", "Modern Beep", "Retro Rimshot", "High-Contrast Digital")
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    soundTypes.forEachIndexed { index, name ->
                        val isSoundSelected = (soundType == index)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { metronomeEngine.setSoundType(index) }
                                .background(
                                    if (isSoundSelected) LoopixTheme.colors.borderLight else Color.Transparent,
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp)
                                )
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSoundSelected,
                                onClick = { metronomeEngine.setSoundType(index) },
                                colors = RadioButtonDefaults.colors(selectedColor = LoopixTheme.colors.active)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(name, color = LoopixTheme.colors.textPrimary, style = LoopixTheme.typography.bodyMedium)
                        }
                    }
                }

                HorizontalDivider(color = LoopixTheme.colors.borderLight, thickness = 1.dp)

                // Metronome gates and latency
                Text(
                    text = "Behavior & Settings",
                    color = LoopixTheme.colors.textSecondary,
                    style = LoopixTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Play during playback", color = LoopixTheme.colors.textPrimary, style = LoopixTheme.typography.bodyMedium)
                    Checkbox(
                        checked = playDuringPlayback,
                        onCheckedChange = { metronomeEngine.setPlayDuringPlayback(it) },
                        colors = CheckboxDefaults.colors(checkedColor = LoopixTheme.colors.active)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Play during recording", color = LoopixTheme.colors.textPrimary, style = LoopixTheme.typography.bodyMedium)
                    Checkbox(
                        checked = playDuringRecording,
                        onCheckedChange = { metronomeEngine.setPlayDuringRecording(it) },
                        colors = CheckboxDefaults.colors(checkedColor = LoopixTheme.colors.active)
                    )
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Latency Compensation", color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.bodyMedium)
                        Text("${latencyCompensationMs.toInt()} ms", color = LoopixTheme.colors.textPrimary, style = LoopixTheme.typography.bodyMedium)
                    }
                    Slider(
                        value = latencyCompensationMs,
                        onValueChange = { metronomeEngine.setLatencyCompensation(it) },
                        valueRange = -100f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = LoopixTheme.colors.active,
                            activeTrackColor = LoopixTheme.colors.active
                        )
                    )
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    Text("Count-in Preroll", color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.bodyMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(0, 1, 2, 4).forEach { bars ->
                            val isSel = countInBars == bars
                            Button(
                                onClick = { metronomeEngine.setCountInBars(bars) },
                                modifier = Modifier.weight(1f).height(36.dp),
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isSel) LoopixTheme.colors.active else LoopixTheme.colors.background,
                                    contentColor = LoopixTheme.colors.textPrimary
                                )
                            ) {
                                Text(if (bars == 0) "OFF" else "$bars Bar", style = LoopixTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismissRequest) {
                Text("Close", color = LoopixTheme.colors.active)
            }
        }
    )
}
