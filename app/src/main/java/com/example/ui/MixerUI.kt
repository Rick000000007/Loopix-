package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.arrangement.ArrangementEngine
import com.example.arrangement.ArrangementTrack
import com.example.audio.NativeAudioEngine
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt
import com.example.ui.theme.LoopixTheme

// Decibel conversion
fun linearToDb(linear: Float): Float {
    if (linear.isNaN() || linear <= 0.00001f) return -100f
    return 20f * log10(linear)
}

@Composable
fun MixerWorkspace(
    modifier: Modifier = Modifier,
    engine: ArrangementEngine,
    onClose: () -> Unit,
    onOpenRack: (ArrangementTrack) -> Unit = {},
    onOpenMastering: () -> Unit = {}
) {
    val project by engine.project.collectAsState()
    
    // Split tracks logically
    val standardTracks = project.tracks.filter { it.type in listOf(com.example.arrangement.TrackType.SYNTH, com.example.arrangement.TrackType.AUDIO, com.example.arrangement.TrackType.DRUM) }
    val groupTracks = project.tracks.filter { it.type == com.example.arrangement.TrackType.GROUP }
    val returnTracks = project.tracks.filter { it.type == com.example.arrangement.TrackType.RETURN }

    Column(modifier = modifier
        .fillMaxSize()
        .background(LoopixTheme.colors.background)
    ) {
        // Top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .background(LoopixTheme.colors.surfaceHeader)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val activeAccent = com.example.ui.theme.LocalTrackAccentColor.current
                Text("MIXER", color = activeAccent, style = LoopixTheme.typography.topBarTitle)
                Spacer(Modifier.width(24.dp))
                
                TextButton(onClick = { /* Action not specified */ }) {
                    Text("ROUTING", color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelSmall)
                }
                TextButton(onClick = { /* Action not specified */ }) {
                    Text("FX RACK", color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelSmall)
                }
                TextButton(onClick = onOpenMastering) {
                    Text("MASTER SUITE", color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelSmall)
                }
            }
            
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = "Close Mixer", tint = LoopixTheme.colors.textSecondary)
            }
        }
        
        // Mixer scroll view
        val activeTrackId by engine.activeTrackId.collectAsState()
        
        val listState = androidx.compose.foundation.lazy.rememberLazyListState()
        LaunchedEffect(activeTrackId) {
            val idx = project.tracks.indexOfFirst { it.id == activeTrackId }
            if (idx >= 0) {
                listState.animateScrollToItem(idx) // + offset depending on master
            }
        }

        Row(modifier = Modifier.fillMaxSize().padding(8.dp)) {
            // Master Strip pinned
            MasterStrip(engine)
            
            Box(Modifier.padding(horizontal = 8.dp).width(2.dp).fillMaxHeight().background(LoopixTheme.colors.border))

            androidx.compose.foundation.lazy.LazyRow(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Track Strips
                items(standardTracks, key = { it.id }) { track ->
                    TrackMixerStrip(
                        track = track,
                        engine = engine,
                        onOpenRack = { onOpenRack(track) },
                        allTracks = project.tracks
                    )
                }
                
                if (groupTracks.isNotEmpty()) {
                    item { Box(Modifier.width(2.dp).fillMaxHeight().background(LoopixTheme.colors.border)) }
                    items(groupTracks, key = { it.id }) { track ->
                        TrackMixerStrip(
                            track = track,
                            engine = engine,
                            onOpenRack = { onOpenRack(track) },
                            allTracks = project.tracks
                        )
                    }
                }
                
                if (returnTracks.isNotEmpty()) {
                    item { Box(Modifier.width(2.dp).fillMaxHeight().background(LoopixTheme.colors.border)) }
                    items(returnTracks, key = { it.id }) { track ->
                        TrackMixerStrip(
                            track = track,
                            engine = engine,
                            onOpenRack = { onOpenRack(track) },
                            allTracks = project.tracks
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MasterStrip(engine: ArrangementEngine) {
    val project by engine.project.collectAsState()
    
    Column(
        modifier = Modifier
            .width(84.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(LoopixTheme.dimensions.borderRadius))
            .background(LoopixTheme.colors.surface)
            .border(LoopixTheme.dimensions.border, LoopixTheme.colors.border, RoundedCornerShape(LoopixTheme.dimensions.borderRadius))
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("MASTER", color = LoopixTheme.colors.errorTitle, style = LoopixTheme.typography.labelSmall)
        Spacer(Modifier.height(8.dp))
        
        // Master Mono Button
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .background(if (project.masterMono) LoopixTheme.colors.brand else LoopixTheme.colors.background)
                .clickable { engine.setMasterMono(!project.masterMono) }
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("MONO", color = if (project.masterMono) LoopixTheme.colors.background else LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelMini)
        }
        
        Spacer(Modifier.height(4.dp))

        // Master Mute Button
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .background(if (project.masterMute) LoopixTheme.colors.errorTitle else LoopixTheme.colors.background)
                .clickable { engine.setMasterMute(!project.masterMute) }
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("MUTE", color = if (project.masterMute) LoopixTheme.colors.background else LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelMini)
        }

        Spacer(Modifier.weight(1f))
        
        // Clip Indicator
        val clip by com.example.audio.NativeAudioEngine.masterClip.collectAsState()
        Box(
            modifier = Modifier
                .fillMaxWidth(0.8f)
                .height(16.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (clip) Color.Red else LoopixTheme.colors.background)
                .clickable { com.example.audio.NativeAudioEngine.masterClip.value = false },
            contentAlignment = Alignment.Center
        ) {
            if (clip) Text("CLIP", color = Color.White, style = LoopixTheme.typography.labelMini)
        }
        
        Spacer(Modifier.height(4.dp))
        
        // Meters with Gain Readout
        val mLevels by com.example.audio.NativeAudioEngine.masterLevels.collectAsState()
        
        // Gain Readout for highest peak
        val maxPeak = maxOf(mLevels.first, mLevels.second)
        val db = if (maxPeak > 0f) (20f * kotlin.math.log10(maxPeak.toDouble())).toFloat() else -90f
        val dbString = if (db <= -90f) "-∞ dB" else String.format("%.1f dB", db)
        Text(dbString, color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelMini)
        
        Spacer(Modifier.height(4.dp))
        
        Row(
            modifier = Modifier.weight(3f).fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            LevelMeter(peak = mLevels.first, modifier = Modifier.weight(1f).fillMaxHeight())
            Spacer(Modifier.width(4.dp))
            LevelMeter(peak = mLevels.second, modifier = Modifier.weight(1f).fillMaxHeight())
        }
        
        Spacer(Modifier.height(8.dp))
        
        // Master Volume Fader
        VolumeFader(
            volume = project.masterVolume,
            color = LoopixTheme.colors.errorTitle,
            onVolumeChange = { 
                engine.setMasterVolume(it)
            }
        )
    }
}

@Composable
fun TrackMixerStrip(
    track: ArrangementTrack,
    engine: ArrangementEngine,
    allTracks: List<ArrangementTrack>,
    onOpenRack: () -> Unit = {}
) {
    val activeTrackId by engine.activeTrackId.collectAsState()
    val isSelected = track.id == activeTrackId

    Column(
        modifier = Modifier
            .width(84.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(LoopixTheme.dimensions.borderRadius))
            .background(if (isSelected) track.color.copy(alpha = 0.12f) else LoopixTheme.colors.panelBackground)
            .border(
                if (isSelected) LoopixTheme.dimensions.thickBorder else LoopixTheme.dimensions.border,
                if (isSelected) track.color else track.color.copy(alpha = 0.5f),
                RoundedCornerShape(LoopixTheme.dimensions.borderRadius)
            )
            .clickable { engine.trackSelectionManager.selectTrack(track.id) }
            .padding(LoopixTheme.spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(track.name, color = track.color, style = LoopixTheme.typography.labelSmall, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        
        // Channel Analyzer
        var spectrum by remember { mutableStateOf(FloatArray(0)) }
        LaunchedEffect(track.mixerChannelBinding) {
            while(true) {
                val analysis = NativeAudioEngine.getTrackAnalysis(track.mixerChannelBinding)
                if (analysis.size >= 3) {
                    val specSize = analysis.size - 3
                    val newSpec = FloatArray(specSize)
                    for (i in 0 until specSize) {
                        newSpec[i] = analysis[i + 3]
                    }
                    spectrum = newSpec
                }
                delay(40)
            }
        }
        
        Box(modifier = Modifier.fillMaxWidth().height(40.dp).background(LoopixTheme.colors.background, RoundedCornerShape(2.dp))) {
            androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                if (spectrum.isNotEmpty()) {
                    val drawS = spectrum.size
                    for (i in 0 until drawS) {
                        val dbOut = spectrum[i]
                        val normOut = ((dbOut + 80f) / 80f).coerceIn(0f, 1f)
                        val x = i * (w / drawS.toFloat())
                        drawRect(
                            color = track.color.copy(alpha = 0.7f),
                            topLeft = Offset(x, h - (normOut * h)),
                            size = androidx.compose.ui.geometry.Size(maxOf(1f, w / drawS.toFloat()), normOut * h)
                        )
                    }
                }
            }
        }
        
        Spacer(Modifier.height(4.dp))
        val icon = when(track.type) {
            com.example.arrangement.TrackType.SYNTH -> Icons.Default.Build
            com.example.arrangement.TrackType.DRUM -> Icons.Default.Home
            com.example.arrangement.TrackType.AUDIO -> Icons.Default.Call
            com.example.arrangement.TrackType.GROUP -> Icons.Default.List
            com.example.arrangement.TrackType.RETURN -> Icons.Default.Settings
            else -> Icons.Default.Build
        }
        Icon(icon, contentDescription = null, tint = track.color.copy(alpha=0.7f), modifier = Modifier.size(16.dp))
        Spacer(Modifier.height(8.dp))
        
        // Output Routing
        var showOutputMenu by remember { mutableStateOf(false) }
        Box(modifier = Modifier.fillMaxWidth().background(LoopixTheme.colors.background).border(1.dp, LoopixTheme.colors.borderLight).padding(2.dp).clickable { showOutputMenu = true }, contentAlignment = Alignment.Center) {
            val outName = if (track.outputRoutingId == "master") "MASTER" else allTracks.find { it.id == track.outputRoutingId }?.name ?: "MASTER"
            Text(outName, color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelMini, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            
            DropdownMenu(expanded = showOutputMenu, onDismissRequest = { showOutputMenu = false }) {
                DropdownMenuItem(text = { Text("MASTER") }, onClick = { engine.setTrackOutputRouting(track.id, "master"); showOutputMenu = false })
                allTracks.filter { it.type == com.example.arrangement.TrackType.GROUP && it.id != track.id }.forEach { group ->
                    DropdownMenuItem(text = { Text(group.name) }, onClick = { engine.setTrackOutputRouting(track.id, group.id); showOutputMenu = false })
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        
        // Routing / FX slots placeholder
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .background(LoopixTheme.colors.background, RoundedCornerShape(LoopixTheme.dimensions.borderRadiusSmall))
                .border(LoopixTheme.dimensions.thinBorder, LoopixTheme.colors.border, RoundedCornerShape(LoopixTheme.dimensions.borderRadiusSmall))
                .clickable { onOpenRack() },
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("FX", color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelMini)
                val pluginCount = track.synths.size + track.fx.size + track.midiFx.size
                if (pluginCount == 0) {
                    Text("+", color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelSmall)
                } else {
                    Text("$pluginCount", color = track.color, style = LoopixTheme.typography.labelSmall)
                }
            }
        }
        
        Spacer(Modifier.height(8.dp))
        
        // Sends Box
        var showSendsDialog by remember { mutableStateOf(false) }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .background(LoopixTheme.colors.background, RoundedCornerShape(LoopixTheme.dimensions.borderRadiusSmall))
                .border(LoopixTheme.dimensions.thinBorder, LoopixTheme.colors.border, RoundedCornerShape(LoopixTheme.dimensions.borderRadiusSmall))
                .clickable { showSendsDialog = true }
                .padding(2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val activeSends = track.sends.filter { it.amount > 0f && it.targetTrackId != "none" }
            if (activeSends.isEmpty()) {
                Spacer(Modifier.weight(1f))
                Text("SND +", color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelMini)
                Spacer(Modifier.weight(1f))
            } else {
                Text("SND (${activeSends.size})", color = track.color, style = LoopixTheme.typography.labelMini)
                var rawSum = activeSends.sumOf { it.amount.toDouble() }.toFloat() / activeSends.size
                if (rawSum.isNaN()) rawSum = 0f
                val sumAmount = rawSum.coerceIn(0f, 1f)
                Box(Modifier.fillMaxWidth().height(4.dp).background(Color.Gray)) {
                    Box(Modifier.fillMaxWidth(sumAmount).fillMaxHeight().background(track.color))
                }
            }
        }
        
        if (showSendsDialog) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showSendsDialog = false },
                title = { Text("Track Sends", color = LoopixTheme.colors.textPrimary) },
                text = {
                    Column {
                        val sendLetter = listOf("A", "B", "C", "D")
                        for (i in 0..3) {
                            val currentSend = track.sends.getOrNull(i) ?: com.example.arrangement.SendRouting("none", 0f)
                            var expanded by remember { mutableStateOf(false) }
                            
                            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("Send ${sendLetter[i]}", color = LoopixTheme.colors.textSecondary, modifier = Modifier.width(60.dp))
                                
                                Box(modifier = Modifier.weight(1f).clickable { expanded = true }) {
                                    val targetName = allTracks.find { it.id == currentSend.targetTrackId }?.name ?: "None"
                                    Text(targetName, color = LoopixTheme.colors.textPrimary)
                                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                        DropdownMenuItem(text = { Text("None") }, onClick = { engine.setTrackSendSlot(track.id, i, "none", 0f); expanded = false })
                                        allTracks.filter { (it.type == com.example.arrangement.TrackType.RETURN || it.type == com.example.arrangement.TrackType.GROUP) && it.id != track.id }.forEach { target ->
                                            DropdownMenuItem(text = { Text(target.name) }, onClick = { engine.setTrackSendSlot(track.id, i, target.id, currentSend.amount); expanded = false })
                                        }
                                    }
                                }
                                
                                if (currentSend.targetTrackId != "none") {
                                    Slider(
                                        value = currentSend.amount,
                                        onValueChange = { engine.setTrackSendSlot(track.id, i, currentSend.targetTrackId, it) },
                                        modifier = Modifier.width(100.dp),
                                        valueRange = 0f..1f
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showSendsDialog = false }) { Text("Close") }
                },
                containerColor = LoopixTheme.colors.panelBackground
            )
        }
        
        Spacer(Modifier.height(16.dp))
        
        // Pan
        PanKnob(
            pan = track.pan, 
            color = track.color,
            onPanChange = { engine.setTrackPan(track.id, it) },
            onDragStart = { engine.pushProjectUndoState() },
            onDragEnd = { engine.commitProjectDrag() }
        )
        
        Spacer(Modifier.height(8.dp))
        
        // Solo/Mute
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            // Solo
            Box(
                modifier = Modifier
                    .size(24.dp, 20.dp)
                    .background(if (track.isSoloed) LoopixTheme.colors.warning else LoopixTheme.colors.background, RoundedCornerShape(LoopixTheme.dimensions.borderRadiusSmall))
                    .clickable { engine.setTrackSolo(track.id, !track.isSoloed) },
                contentAlignment = Alignment.Center
            ) {
                Text("S", color = if (track.isSoloed) Color.Black else LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelMini)
            }
            // Mute
            Box(
                modifier = Modifier
                    .size(24.dp, 20.dp)
                    .background(if (track.isMuted) LoopixTheme.colors.errorTitle else LoopixTheme.colors.background, RoundedCornerShape(LoopixTheme.dimensions.borderRadiusSmall))
                    .clickable { engine.setTrackMute(track.id, !track.isMuted) },
                contentAlignment = Alignment.Center
            ) {
                Text("M", color = if (track.isMuted) Color.White else LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelMini)
            }
        }
        
        Spacer(Modifier.height(8.dp))
        
        // Meters and Fader
        Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            IsolateTrackMeter(trackIdBinding = track.mixerChannelBinding, modifier = Modifier.weight(1f).fillMaxHeight())
            Spacer(Modifier.width(8.dp))
            VolumeFader(
                volume = track.volume,
                color = track.color,
                onVolumeChange = { engine.setTrackVolume(track.id, it) },
                onDragStart = { engine.pushProjectUndoState() },
                onDragEnd = { engine.commitProjectDrag() }
            )
        }
        
        Spacer(Modifier.height(8.dp))
        
        // Track number or icon
        Text("CH ${track.mixerChannelBinding}", color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelMini)
    }
}

@Composable
fun VolumeFader(
    volume: Float, 
    color: Color, 
    onVolumeChange: (Float) -> Unit,
    onDragStart: () -> Unit = {},
    onDragEnd: () -> Unit = {}
) {
    val faderHeight = 200.dp
    val density = LocalDensity.current
    
    // Log scale visually
    val maxVol = 1.5f
    val safeVol = if (volume.isNaN() || volume.isInfinite()) 0f else volume
    var normalizedVol = safeVol / maxVol
    if (normalizedVol.isNaN() || normalizedVol.isInfinite()) normalizedVol = 0f
    
    val faderYPercent = 1f - normalizedVol.coerceIn(0f, 1f)

    val currentVolume by androidx.compose.runtime.rememberUpdatedState(safeVol)
    
    BoxWithConstraints(
        modifier = Modifier
            .width(24.dp)
            .fillMaxHeight()
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { onDragStart() },
                    onDragEnd = { onDragEnd() },
                    onDragCancel = { onDragEnd() }
                ) { change, dragAmount ->
                    change.consume()
                    val totalHeight = size.height.toFloat()
                    if (totalHeight > 0) {
                        val currentY = (1f - (currentVolume / maxVol)) * totalHeight
                        val newY = currentY + dragAmount.y
                        val newVol = ((1f - (newY / totalHeight)) * maxVol).coerceIn(0f, maxVol)
                        onVolumeChange(newVol)
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { onVolumeChange(1.0f) }
                )
            }
    ) {
        val yOffset = maxHeight * faderYPercent
        
        // Fader track
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .width(4.dp)
                .fillMaxHeight()
                .background(LoopixTheme.colors.background)
        )
        
        // 0dB Mark
        val zeroDbY = maxHeight * (1f - (1f / maxVol))
        Box(Modifier.align(Alignment.TopCenter).offset(y=zeroDbY).width(12.dp).height(2.dp).background(LoopixTheme.colors.borderLight))
        
        // Cap
        Box(
            modifier = Modifier
                .offset(y = yOffset - 10.dp)
                .width(28.dp)
                .height(20.dp)
                .clip(RoundedCornerShape(LoopixTheme.dimensions.borderRadiusSmall))
                .background(LoopixTheme.colors.surfaceHeader)
                .border(1.dp, color, RoundedCornerShape(LoopixTheme.dimensions.borderRadiusSmall))
        ) {
            Box(Modifier.align(Alignment.Center).fillMaxWidth().height(2.dp).background(LoopixTheme.colors.textPrimary))
        }
    }
}

@Composable
fun LevelMeter(peak: Float, modifier: Modifier = Modifier) {
    val safePeak = if (peak.isNaN() || peak.isInfinite()) 0f else peak
    var holdPeak by remember { mutableStateOf(0f) }
    var smoothedPeak by remember { mutableStateOf(0f) }

    LaunchedEffect(safePeak) {
        if (safePeak > smoothedPeak) {
            smoothedPeak = safePeak
        }
        if (safePeak >= holdPeak) {
            holdPeak = safePeak
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            smoothedPeak *= 0.85f // Fast decay
            // holdPeak decays very slowly
            holdPeak *= 0.98f
            if (holdPeak < 0.0001f) holdPeak = 0f
            delay(32)
        }
    }

    val finalPeak = maxOf(safePeak, smoothedPeak)

    val db = linearToDb(finalPeak)
    // Scale -60dB to 0dB as 0..1
    var rawNormalized = (db + 60f) / 60f
    if (rawNormalized.isNaN() || rawNormalized.isInfinite()) rawNormalized = 0f
    val normalized = rawNormalized.coerceIn(0f, 1f)

    val holdDb = linearToDb(holdPeak)
    val holdNormalized = ((holdDb + 60f) / 60f).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .background(LoopixTheme.colors.background)
    ) {
        // Segments
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Bottom
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(normalized)
                    .background(
                        when {
                            db >= -1f -> LoopixTheme.colors.errorTitle
                            db >= -6f -> LoopixTheme.colors.warning
                            else -> LoopixTheme.colors.active
                        }
                    )
            )
        }

        // Peak Hold Marker
        if (holdNormalized > 0.02f && !holdNormalized.isNaN()) {
            Box(
                 modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(holdNormalized)
            ) {
                 Box(
                     modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().height(1.dp).background(LoopixTheme.colors.textPrimary.copy(alpha = 0.8f))
                 )
            }
        }
    }
}

@Composable
fun PanKnob(
    pan: Float, 
    color: Color = LoopixTheme.colors.brand, 
    onPanChange: (Float) -> Unit,
    onDragStart: () -> Unit = {},
    onDragEnd: () -> Unit = {}
) {
    val safePan = if (pan.isNaN()) 0f else pan.coerceIn(-1f, 1f)
    val currentPan by androidx.compose.runtime.rememberUpdatedState(safePan)

    Box(
        modifier = Modifier
            .size(32.dp)
            .background(LoopixTheme.colors.background, RoundedCornerShape(16.dp))
            .border(LoopixTheme.dimensions.border, LoopixTheme.colors.borderLight, RoundedCornerShape(16.dp))
            .dawKnobInteraction(
                value = safePan,
                range = -1f..1f,
                onValueChange = onPanChange,
                onDragStateChange = { isDragging -> if (isDragging) onDragStart() else onDragEnd() }
            )
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { onPanChange(0f) }
                )
            }
    ) {
        val angle = safePan * 135f // -135 to 135
        androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2, size.height / 2)
            val radius = size.width / 2f
            
            // Draw track
            drawArc(
                color = LoopixTheme.colors.surfaceHeader,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                style = Stroke(width = 3.dp.toPx())
            )
            
            // Draw value
            val arcColor = if (safePan != 0f) color else LoopixTheme.colors.textPrimary
            drawArc(
                color = arcColor,
                startAngle = 270f, // Center top
                sweepAngle = angle,
                useCenter = false,
                style = Stroke(width = 3.dp.toPx())
            )
            
            // Pointer
            val pAngle = (270f + angle) * Math.PI / 180f
            val px = center.x + Math.cos(pAngle).toFloat() * (radius - 6f)
            val py = center.y + Math.sin(pAngle).toFloat() * (radius - 6f)
            
            drawLine(
                color = LoopixTheme.colors.textPrimary,
                start = center,
                end = Offset(px, py),
                strokeWidth = 2.dp.toPx()
            )
        }
    }
}

@Composable
fun IsolateTrackMeter(trackIdBinding: Int, modifier: Modifier = Modifier) {
    val trackLevels by com.example.audio.NativeAudioEngine.trackLevels.collectAsState()
    val (leftPeak, rightPeak) = trackLevels[trackIdBinding] ?: Pair(0f, 0f)
    Row(modifier = modifier) {
        LevelMeter(peak = leftPeak, modifier = Modifier.weight(1f).fillMaxHeight())
        Spacer(Modifier.width(4.dp))
        LevelMeter(peak = rightPeak, modifier = Modifier.weight(1f).fillMaxHeight())
    }
}
