package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.arrangement.ArrangementEngine
import com.example.arrangement.ArrangementTrack
import com.example.arrangement.DawProject
import com.example.arrangement.TimelineClip
import kotlinx.coroutines.flow.StateFlow

import kotlinx.coroutines.delay

import com.example.ui.theme.LoopixTheme

@Composable
fun ArrangementTimelineView(
    modifier: Modifier = Modifier,
    engine: ArrangementEngine,
    onClipDoubleTap: (TimelineClip) -> Unit = {},
    onOpenMixer: () -> Unit = {}
) {
    val project by engine.project.collectAsState()
    val automationClips by engine.automationEngine.clips.collectAsState()
    
    // Zoom and pan state
    var zoomX by remember { mutableStateOf(100f) } // pixels per beat
    var zoomY by remember { mutableStateOf(64f) } // height per track
    var offsetX by remember { mutableStateOf(0f) } // horizontal scroll in pixels
    var offsetY by remember { mutableStateOf(0f) } // vertical scroll in pixels
    
    // We don't need verticalScrollState since we use a custom offset
    // to strictly bind the header and lane positions.

    val screenWidth = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    val density = androidx.compose.ui.platform.LocalDensity.current
    val screenWidthPx = with(density) { screenWidth.dp.toPx() } - with(density) { LoopixTheme.dimensions.trackHeaderWidth.toPx() }

    val playheadPositionDouble by engine.timelineState.playheadPositionDouble.collectAsState()
    val isPlaying by engine.isPlaying.collectAsState()
    val followPlayhead by engine.timelineState.followPlayhead.collectAsState()

    LaunchedEffect(playheadPositionDouble, followPlayhead, isPlaying) {
        if (followPlayhead && isPlaying) {
            val playheadPx = (playheadPositionDouble * zoomX).toFloat()
            val visibleStartPx = -offsetX
            val visibleEndPx = visibleStartPx + screenWidthPx
            
            if (playheadPx > visibleEndPx - (screenWidthPx * 0.2f)) {
                offsetX = -(playheadPx - (screenWidthPx * 0.2f))
            } else if (playheadPx < visibleStartPx) {
                offsetX = -(playheadPx - (screenWidthPx * 0.1f))
            }
        }
    }

    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            engine.playheadPosition.collect { ph ->
                val playheadPx = (ph * zoomX).toFloat()
                if (playheadPx + offsetX > screenWidthPx * 0.9f) {
                    offsetX -= (screenWidthPx * 0.5f)
                    val maxClipEnd = engine.project.value.tracks.flatMap { it.clips }.maxOfOrNull { it.endBeat } ?: 16.0
                    val maxScrollX = -( ((maxClipEnd + 16.0) * zoomX).toFloat() - screenWidthPx ).coerceAtLeast(0f)
                    offsetX = offsetX.coerceIn(minOf(maxScrollX, 0f), 0f)
                } else if (playheadPx + offsetX < 0) {
                    offsetX = (-playheadPx + (screenWidthPx * 0.1f)).coerceAtMost(0f)
                }
            }
        }
    }

    val punchInBeat by engine.recordingEngine.punchInBeat.collectAsState()
    val isLoopEnabled by engine.timelineState.isLoopEnabled.collectAsState()
    val loopStartLong by engine.timelineState.loopStartPosition.collectAsState()
    val loopEndLong by engine.timelineState.loopEndPosition.collectAsState()
    val selectedClipIds by engine.clipInteractionEngine.selectedClipIds.collectAsState()
    
    var showTrackMenuFor by remember { mutableStateOf<String?>(null) }
    var showClipMenuFor by remember { mutableStateOf<String?>(null) }
    var showRenameDialogFor by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }
    
    var selectionRectStart by remember { mutableStateOf<Offset?>(null) }
    var selectionRectEnd by remember { mutableStateOf<Offset?>(null) }
    
    var showColorMenuFor by remember { mutableStateOf<String?>(null) }
    var trackToDeleteId by remember { mutableStateOf<String?>(null) }
    
    var draggedTrackId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableStateOf(0f) }

    val context = androidx.compose.ui.platform.LocalContext.current
    val audioLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        if (uris.isNotEmpty()) {
            engine.addTrack(com.example.arrangement.TrackType.AUDIO, "Audio", Color(0xFF2196F3))
            val newTrack = engine.project.value.tracks.last()
            
            var currentStartBeat = 0.0
            for (uri in uris) {
                // Determine duration loosely, or just default to 4 beats
                val barDuration = project.timeSignature.numerator * (4.0 / project.timeSignature.denominator)
                engine.addClip(newTrack.id, currentStartBeat, barDuration, filePath = uri.toString())
                currentStartBeat += barDuration
            }
        }
    }

    Column(modifier = modifier.fillMaxSize().background(LoopixTheme.colors.background)) {
        // Main Arrangement Area
        Row(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, zoom, rotation ->
                        // Zoom
                        if (!zoom.isNaN() && zoom > 0f && zoom != 1.0f && !centroid.x.isNaN()) {
                            val oldZoomX = zoomX
                            zoomX = (zoomX * zoom).coerceIn(10f, 500f)
                            
                            val ratioX = zoomX / oldZoomX
                            val trackHeaderPx = with(density) { LoopixTheme.dimensions.trackHeaderWidth.toPx() }
                            // Only zoom based on where the touch is relative to the timeline!
                            val effectiveCentroidX = centroid.x - trackHeaderPx
                            // If pinch is on the tracks column, don't jump around wildly
                            if (effectiveCentroidX > 0) {
                                offsetX = (effectiveCentroidX - (effectiveCentroidX - offsetX) * ratioX)
                            }
                        }
                        
                        // Pan
                        if (!pan.x.isNaN() || !pan.y.isNaN()) {
                            if (!pan.x.isNaN()) {
                                offsetX += pan.x
                            }
                            val maxClipEnd = project.tracks.flatMap { it.clips }.maxOfOrNull { it.endBeat } ?: 16.0
                            val contentWidthPx = ((maxClipEnd + 16.0) * zoomX).toFloat() // 16 beats padding
                            val trackHeaderPx = with(density) { LoopixTheme.dimensions.trackHeaderWidth.toPx() }
                            val maxScrollX = -((contentWidthPx - (size.width - trackHeaderPx)).coerceAtLeast(0f))
                            offsetX = if (offsetX.isNaN()) 0f else offsetX.coerceIn(minOf(maxScrollX, 0f), 0f)
                            
                            if (!pan.y.isNaN()) {
                                offsetY += pan.y
                            }
                            var contentHeightPx = 0f
                            val trackHeightPx = with(density) { zoomY.dp.toPx() }
                            val automationLaneHeightPx = with(density) { (zoomY * 0.7f).dp.toPx() }
                            project.tracks.forEach { track ->
                                contentHeightPx += trackHeightPx
                                if (track.showAutomation) {
                                    val targets = automationClips.filter { it.target.trackId == track.id }.map { it.target }.distinctBy { it.targetType.name + it.pluginId }
                                    contentHeightPx += targets.size * automationLaneHeightPx
                                }
                            }
                            contentHeightPx += with(density) { 60.dp.toPx() } // Add Channel height
                            contentHeightPx += with(density) { 120.dp.toPx() } // Bottom padding
                            
                            val maxScroll = -((contentHeightPx - size.height).coerceAtLeast(0f))
                            offsetY = if (offsetY.isNaN()) 0f else offsetY.coerceIn(minOf(maxScroll, 0f), 0f)
                        }
                    }
                }
        ) {
            // Track Headers (Fixed left)
            Column(
                modifier = Modifier
                    .width(LoopixTheme.dimensions.trackHeaderWidth)
                    .fillMaxHeight()
                    .background(LoopixTheme.colors.surfaceHeader)
                    .border(LoopixTheme.dimensions.border, LoopixTheme.colors.border)
            ) {
                // Header spacer to align with timeline ruler
                Box(
                    modifier = Modifier.height(30.dp).fillMaxWidth().background(LoopixTheme.colors.background),
                    contentAlignment = androidx.compose.ui.Alignment.Center
                ) {
                    val isSnapEnabled by engine.snapState.snapEnabled.collectAsState()
                    val snapMode by engine.snapState.snapMode.collectAsState()
                    val gridDivision by engine.snapState.gridDivision.collectAsState()
                    var showSnapMenu by remember { mutableStateOf(false) }
                    var showGridMenu by remember { mutableStateOf(false) }
                    
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "LOOPIX",
                            color = LoopixTheme.colors.textSecondary,
                            style = LoopixTheme.typography.labelSmall,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Black
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            // Grid Button
                            Box {
                                Text(
                                    text = gridDivision.label,
                                    color = LoopixTheme.colors.textPrimary,
                                    style = LoopixTheme.typography.labelSmall,
                                    modifier = Modifier.clickable { showGridMenu = true }
                                )
                                DropdownMenu(
                                    expanded = showGridMenu,
                                    onDismissRequest = { showGridMenu = false },
                                    modifier = Modifier.background(LoopixTheme.colors.surfaceHeader)
                                ) {
                                    com.example.arrangement.GridDivision.values().forEach { div ->
                                        DropdownMenuItem(
                                            text = { Text(div.label, color = if(gridDivision == div) LoopixTheme.colors.accentCyan else LoopixTheme.colors.textPrimary) },
                                            onClick = {
                                                engine.snapState.setGridDivision(div)
                                                showGridMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                            // Snap Button
                            Box {
                                Canvas(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .pointerInput(Unit) {
                                            detectTapGestures(
                                                onLongPress = { showSnapMenu = true },
                                                onTap = { engine.snapState.toggleSnap() }
                                            )
                                        }
                                ) {
                                    val stroke = 2f
                                    val c = if (isSnapEnabled) LoopixTheme.colors.accentCyan else LoopixTheme.colors.textSecondary
                                    // Draw a 3x3 grid
                                    val w = size.width
                                    val h = size.height
                                    val stepX = w / 3
                                    val stepY = h / 3
                                    for (i in 0..3) {
                                        drawLine(c, Offset(i * stepX, 0f), Offset(i * stepX, h), stroke)
                                        drawLine(c, Offset(0f, i * stepY), Offset(w, i * stepY), stroke)
                                    }
                                }
                                
                                DropdownMenu(
                                    expanded = showSnapMenu,
                                    onDismissRequest = { showSnapMenu = false }
                                ) {
                                    com.example.arrangement.SnapMode.values().forEach { mode ->
                                        DropdownMenuItem(
                                            text = { Text(mode.label, color = if(snapMode == mode) LoopixTheme.colors.accentCyan else LoopixTheme.colors.textPrimary) },
                                            onClick = {
                                                engine.snapState.setSnapMode(mode)
                                                showSnapMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                
                Box(
                    modifier = Modifier.fillMaxSize().clipToBounds()
                ) {
                    val activeTrackId by engine.activeTrackId.collectAsState()
                    Column(modifier = Modifier
                        .wrapContentHeight(align = androidx.compose.ui.Alignment.Top, unbounded = true)
                        .offset { androidx.compose.ui.unit.IntOffset(0, offsetY.toInt()) }
                    ) {
                        project.tracks.forEachIndexed { index, track ->
                            val isSelected = track.id == activeTrackId
                            TrackHeader(
                                track = track, 
                                trackHeight = zoomY.dp, 
                                isSelected = isSelected,
                                onSelect = { engine.trackSelectionManager.selectTrack(track.id) },
                                onDoubleTap = { renameText = track.name; showRenameDialogFor = track.id },
                                onLongPress = { engine.trackSelectionManager.selectTrack(track.id); showTrackMenuFor = track.id },
                                onToggleAutomation = { engine.toggleTrackAutomation(track.id) },
                                onToggleArm = { engine.setTrackArmed(track.id, !track.isArmed) },
                                onToggleMonitor = { engine.setTrackMonitoring(track.id, !track.isMonitoring) },
                                onToggleFreeze = { engine.setTrackFrozen(track.id, !track.isFrozen) },
                                onToggleMute = { engine.setTrackMute(track.id, !track.isMuted) },
                                onToggleSolo = { engine.setTrackSolo(track.id, !track.isSoloed) },
                                onPanChange = { newPan -> engine.setTrackPan(track.id, newPan) },
                                onDragReorder = { deltaY ->
                                    if (draggedTrackId != track.id) {
                                        draggedTrackId = track.id
                                        dragOffsetY = 0f
                                    }
                                    dragOffsetY += deltaY
                                    val tracksToSwap = (dragOffsetY / zoomY).toInt()
                                    if (kotlin.math.abs(tracksToSwap) >= 1) {
                                        val newIndex = (index + tracksToSwap).coerceIn(0, project.tracks.size - 1)
                                        if (newIndex != index) {
                                            engine.moveTrack(index, newIndex)
                                            dragOffsetY -= tracksToSwap * zoomY
                                        }
                                    }
                                },
                                onDragEnd = {
                                    draggedTrackId = null
                                    dragOffsetY = 0f
                                }
                            )
                            
                            if (track.showAutomation) {
                                val trackClips = automationClips.filter { it.target.trackId == track.id }
                                val targets = trackClips.map { it.target }.distinctBy { it.targetType.name + it.pluginId }
                                targets.forEach { target ->
                                    AutomationHeader(
                                        target = target, 
                                        trackHeight = (zoomY * 0.7f).dp,
                                        onDelete = {
                                            trackClips.filter { it.target == target }.forEach { engine.automationEngine.removeClip(it.id) }
                                        },
                                        onSetMode = { mode ->
                                            val tension = when(mode) {
                                                com.example.arrangement.InterpolationType.STEP -> -1f
                                                com.example.arrangement.InterpolationType.LINEAR -> 0.5f
                                                com.example.arrangement.InterpolationType.SMOOTH -> 0.8f
                                                else -> 0.5f
                                            }
                                            trackClips.filter { it.target == target }.forEach { clip ->
                                                val newPoints = clip.points.map { it.copy(tension = tension) }
                                                engine.automationEngine.updateClip(clip.copy(points = newPoints))
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        var expandedAdd by remember { mutableStateOf(false) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(60.dp)
                                .clickable { expandedAdd = true }
                                .padding(horizontal = 8.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Add", tint = LoopixTheme.colors.textSecondary)
                            Spacer(Modifier.width(8.dp))
                            Text("Add Channel", color = LoopixTheme.colors.textSecondary, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        }
                        
                        AddTrackMenu(
                            expanded = expandedAdd, 
                            onDismiss = { expandedAdd = false }, 
                            onAddTrack = { type, name, color -> 
                                if (type == com.example.arrangement.TrackType.AUDIO) {
                                    audioLauncher.launch("audio/*")
                                } else {
                                    engine.addTrack(type, name, color)
                                    val newTrack = engine.project.value.tracks.last()
                                    val barDuration = project.timeSignature.numerator * (4.0 / project.timeSignature.denominator)
                                    engine.addClip(newTrack.id, 0.0, barDuration)
                                    
                                    if (type == com.example.arrangement.TrackType.DRUM) {
                                        engine.addPlugin(newTrack.id, "Sampler", com.example.arrangement.PluginType.SYNTH, 1)
                                    } else if (type == com.example.arrangement.TrackType.SYNTH) {
                                        engine.addPlugin(newTrack.id, "NovaSynth", com.example.arrangement.PluginType.SYNTH, 0)
                                    }
                                }
                            }
                        )
                    }
                }
            }

            // Timeline & Clips (Scrollable/Zoomable)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .pointerInput(Unit) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { offset ->
                                selectionRectStart = offset
                                selectionRectEnd = offset
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val start = selectionRectStart ?: return@detectDragGesturesAfterLongPress
                                selectionRectEnd = change.position
                                val left = minOf(start.x, change.position.x)
                                val right = maxOf(start.x, change.position.x)
                                val top = minOf(start.y, change.position.y)
                                val bottom = maxOf(start.y, change.position.y)
                                
                                val startBeat = ((left - offsetX) / zoomX).toDouble().coerceAtLeast(0.0)
                                val endBeat = ((right - offsetX) / zoomX).toDouble().coerceAtLeast(0.0)
                                
                                val trackHeightPx = with(density) { zoomY.dp.toPx() }
                                val startTrackIdx = ((top - offsetY - with(density) { 30.dp.toPx() }) / trackHeightPx).toInt().coerceAtLeast(0)
                                val endTrackIdx = ((bottom - offsetY - with(density) { 30.dp.toPx() }) / trackHeightPx).toInt().coerceAtLeast(0)
                                
                                engine.clipInteractionEngine.selectClipsInRect(startBeat, endBeat, startTrackIdx, endTrackIdx)
                            },
                            onDragEnd = {
                                selectionRectStart = null
                                selectionRectEnd = null
                            },
                            onDragCancel = {
                                selectionRectStart = null
                                selectionRectEnd = null
                            }
                        )
                    }
                    .clipToBounds()
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Timeline Ruler
                    TimelineRuler(
                        modifier = Modifier.height(30.dp).fillMaxWidth(),
                        zoomX = zoomX,
                        offsetX = offsetX,
                        punchInBeat = punchInBeat,
                        isLoopEnabled = isLoopEnabled,
                        loopStartBeat = loopStartLong / 1000.0,
                        loopEndBeat = loopEndLong / 1000.0,
                        timeSignature = project.timeSignature,
                        gridInterval = engine.snapState.getGridIntervalBeats(),
                        onSeek = { 
                            val snapped = engine.snapState.snap(it, zoomX)
                            engine.seekToBeat(snapped)
                        },
                        onScrub = { 
                            val snapped = engine.snapState.snap(it, zoomX)
                            engine.scrubToBeat(snapped)
                        },
                        onToggleLoop = { beat -> 
                            if (!isLoopEnabled) {
                                val snapped = engine.snapState.snap(beat, zoomX)
                                val barDuration = project.timeSignature.numerator * (4.0 / project.timeSignature.denominator)
                                engine.setLoopRegion(snapped, snapped + barDuration)
                                engine.timelineState.setLoopEnabled(true)
                            } else {
                                engine.timelineState.setLoopEnabled(false)
                            }
                        },
                        onLoopChange = { start, end ->
                            val s = engine.snapState.snap(start, zoomX)
                            val e = engine.snapState.snap(end, zoomX).coerceAtLeast(s + 0.0625)
                            engine.setLoopRegion(s, e)
                        }
                    )

                    // Track Lanes
                    val activeTrackId by engine.activeTrackId.collectAsState()
                    Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
                        Column(modifier = Modifier
                            .wrapContentHeight(align = androidx.compose.ui.Alignment.Top, unbounded = true)
                            .offset { androidx.compose.ui.unit.IntOffset(0, offsetY.toInt()) }
                        ) {
                            val isRec by engine.isRecording.collectAsState()
                            val playhead by engine.playheadPosition.collectAsState()
                            
                            project.tracks.forEach { track ->
                                val isSelected = track.id == activeTrackId
                                TrackLane(
                                    track = track,
                                    zoomX = zoomX,
                                    offsetX = offsetX,
                                    isSelected = isSelected,
                                    selectedClipIds = selectedClipIds,
                                    onSelect = { engine.trackSelectionManager.selectTrack(track.id) },
                                    onClearSelection = { engine.clipInteractionEngine.selectClip(null) },
                                    onClipSelect = { clipId -> engine.clipInteractionEngine.toggleClipSelection(clipId) },
                                    onClipDoubleTap = onClipDoubleTap,
                                    onClipLongPress = { clip -> 
                                        if (!selectedClipIds.contains(clip.id)) {
                                            engine.clipInteractionEngine.selectClip(clip.id)
                                        }
                                        showClipMenuFor = clip.id 
                                    },
                                    onCreateClip = { beat ->
                                        engine.clipInteractionEngine.createClipAt(track.id, kotlin.math.floor(beat))
                                    },
                                    onMoveClip = { clipId, newBeat ->
                                        engine.clipInteractionEngine.moveClip(clipId, newBeat)
                                    },
                                    onMoveGroupStart = {
                                        engine.clipInteractionEngine.beginGroupDrag()
                                    },
                                    onMoveGroup = { dxBeats, dyPixels ->
                                        // Calculate track delta logic based on density and zoomY
                                        val trackHeightPx = with(density) { zoomY.dp.toPx() }
                                        val trackDeltas = (dyPixels / trackHeightPx).toInt()
                                        engine.clipInteractionEngine.updateGroupDrag(dxBeats, trackDeltas, zoomX)
                                    },
                                    onMoveGroupEnd = {
                                        engine.clipInteractionEngine.endGroupDrag()
                                    },
                                    onResizeClipLeft = { clipId, newBeat ->
                                        engine.clipInteractionEngine.resizeClipLeft(clipId, newBeat, zoomX)
                                    },
                                    onResizeClipRight = { clipId, newBeat ->
                                        engine.clipInteractionEngine.resizeClipRight(clipId, newBeat, zoomX)
                                    },
                                    onTimeStretchClipRight = { clipId, newBeat ->
                                        engine.clipInteractionEngine.timeStretchClipRight(clipId, newBeat, zoomX)
                                    },
                                    trackHeight = zoomY.dp,
                                    audioClipCache = engine.audioClipCache,
                                    isRecording = isRec && track.isArmed,
                                    recordingStartBeat = engine.recordingEngine.currentRecordStartBeat,
                                    playheadBeat = playhead
                                )
                                
                                if (track.showAutomation) {
                                    val trackClips = automationClips.filter { it.target.trackId == track.id }
                                    val targets = trackClips.map { it.target }.distinctBy { it.targetType.name + it.pluginId }
                                    targets.forEach { target ->
                                        AutomationLane(
                                            trackColor = track.color,
                                            target = target,
                                            clips = trackClips.filter { it.target == target },
                                            zoomX = zoomX,
                                            offsetX = offsetX,
                                            trackHeight = (zoomY * 0.7f).dp,
                                            snapBeat = { engine.snapState.snap(it, zoomX) },
                                            onClipUpdate = { updatedClip ->
                                                engine.automationEngine.updateClip(updatedClip)
                                            }
                                        )
                                    }
                                }
                            }
                        }

 

                        // Playhead overlay
                        PlayheadMarker(
                            engine = engine,
                            zoomX = zoomX,
                            offsetX = offsetX,
                            modifier = Modifier.fillMaxSize()
                        )
                        
                        // Selection Rect Overlay
                        if (selectionRectStart != null && selectionRectEnd != null) {
                            val start = selectionRectStart!!
                            val end = selectionRectEnd!!
                            val left = minOf(start.x, end.x)
                            val right = maxOf(start.x, end.x)
                            val top = minOf(start.y, end.y)
                            val bottom = maxOf(start.y, end.y)
                            val rect = androidx.compose.ui.geometry.Rect(left, top, right, bottom)
                            androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                                drawRect(
                                    color = LoopixTheme.colors.textPrimary.copy(alpha = 0.2f),
                                    topLeft = rect.topLeft,
                                    size = rect.size
                                )
                                drawRect(
                                    color = LoopixTheme.colors.textPrimary,
                                    topLeft = rect.topLeft,
                                    size = rect.size,
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // --- Dialogs ---
        showClipMenuFor?.let { clipId ->
            val clip = project.tracks.flatMap { it.clips }.find { it.id == clipId }
            if (clip != null) {
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { showClipMenuFor = null },
                    title = { Text("Clip Options", color = LoopixTheme.colors.textPrimary) },
                    text = {
                        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                            val btnColors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = LoopixTheme.colors.textPrimary)
                            androidx.compose.material3.TextButton(onClick = { showClipMenuFor = null; onClipDoubleTap(clip) }, colors = btnColors) { Text("Edit") }
                            androidx.compose.material3.TextButton(onClick = { showClipMenuFor = null }, colors = btnColors) { Text("Copy") }
                            androidx.compose.material3.TextButton(onClick = { showClipMenuFor = null }, colors = btnColors) { Text("Paste") }
                            androidx.compose.material3.TextButton(onClick = { showClipMenuFor = null; engine.clipInteractionEngine.cloneSelectedClips() }, colors = btnColors) { Text("Duplicate") }
                            androidx.compose.material3.TextButton(onClick = { showClipMenuFor = null; engine.clipInteractionEngine.splitClip(clip.id, engine.playheadPosition.value) }, colors = btnColors) { Text("Split") }
                            androidx.compose.material3.TextButton(onClick = { showClipMenuFor = null }, colors = btnColors) { Text("Merge") }
                            androidx.compose.material3.TextButton(onClick = { showClipMenuFor = null }, colors = btnColors) { Text("Rename") }
                            androidx.compose.material3.TextButton(onClick = { showClipMenuFor = null }, colors = btnColors) { Text("Color") }
                            androidx.compose.material3.TextButton(onClick = { showClipMenuFor = null }, colors = btnColors) { Text("Snap Settings") }
                            androidx.compose.material3.TextButton(onClick = { showClipMenuFor = null; engine.clipInteractionEngine.selectAllClips() }, colors = btnColors) { Text("Select All") }
                            androidx.compose.material3.TextButton(onClick = { showClipMenuFor = null; engine.clipInteractionEngine.deleteSelectedClips() }, colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = LoopixTheme.colors.errorTitle)) { Text("Delete") }

                            if (clip.isAudio && clip.audioTakes.isNotEmpty()) {
                                androidx.compose.material3.HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = LoopixTheme.colors.borderLight)
                                Text("Takes", color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                                
                                val playlist = engine.recordingEngine.playlists.value[clip.trackId]
                                clip.audioTakes.forEach { takeId ->
                                    val take = playlist?.takes?.find { it.id == takeId }
                                    if (take != null) {
                                        val isSelected = clip.activeTakeId == takeId
                                        androidx.compose.material3.TextButton(
                                            onClick = { 
                                                // Switch take
                                                engine.clipInteractionEngine.switchClipTake(clip.id, takeId, take.filePath)
                                                showClipMenuFor = null 
                                            }, 
                                            colors = btnColors
                                        ) { 
                                            Text(if (isSelected) "★ ${take.name}" else take.name, color = if (isSelected) LoopixTheme.colors.brand else Color.Unspecified) 
                                        }
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        androidx.compose.material3.TextButton(onClick = { showClipMenuFor = null }) { Text("Close") }
                    },
                    containerColor = LoopixTheme.colors.panelBackground
                )
            }
        }
        showTrackMenuFor?.let { trackId ->
            val track = project.tracks.find { it.id == trackId }
            if (track != null) {
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { showTrackMenuFor = null },
                    title = { Text("Track: ${track.name}", color = LoopixTheme.colors.textPrimary) },
                    text = {
                        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                            val trackIndex = project.tracks.indexOfFirst { it.id == trackId }
                            val btnColors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = LoopixTheme.colors.textPrimary)
                            androidx.compose.material3.TextButton(onClick = { showTrackMenuFor = null; renameText = track.name; showRenameDialogFor = track.id }, colors = btnColors) { Text("Rename Channel") }
                            androidx.compose.material3.TextButton(onClick = { showTrackMenuFor = null; showColorMenuFor = track.id }, colors = btnColors) { Text("Change Color") }
                            androidx.compose.material3.TextButton(onClick = { showTrackMenuFor = null; engine.cloneTrack(track.id) }, colors = btnColors) { Text("Clone Channel") }
                            androidx.compose.material3.TextButton(onClick = { showTrackMenuFor = null; engine.insertTrackAbove(track.id, com.example.arrangement.TrackType.SYNTH, "New Synth", Color(0xFF4CAF50)) }, colors = btnColors) { Text("Insert Channel Above") }
                            androidx.compose.material3.TextButton(onClick = { showTrackMenuFor = null; engine.insertTrackBelow(track.id, com.example.arrangement.TrackType.SYNTH, "New Synth", Color(0xFF4CAF50)) }, colors = btnColors) { Text("Insert Channel Below") }

                            // Input Configuration
                            Text("Input Config", color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp, start = 12.dp))
                            androidx.compose.material3.TextButton(onClick = { 
                                val nextSource = com.example.arrangement.InputSource.values()[(track.inputSource.ordinal + 1) % com.example.arrangement.InputSource.values().size]
                                engine.setTrackInputSource(track.id, nextSource) 
                            }, colors = btnColors) { Text("Source: ${track.inputSource.name}") }
                            androidx.compose.material3.TextButton(onClick = { 
                                val nextMode = com.example.arrangement.MonitoringMode.values()[(track.monitoringMode.ordinal + 1) % com.example.arrangement.MonitoringMode.values().size]
                                engine.setTrackMonitoringMode(track.id, nextMode) 
                            }, colors = btnColors) { Text("Monitor: ${track.monitoringMode.name}") }
                            
                            androidx.compose.material3.TextButton(onClick = { showTrackMenuFor = null; engine.setTrackArmed(track.id, !track.isArmed) }, colors = btnColors) { Text(if (track.isArmed) "Disarm Recording" else "Arm Recording") }
                            androidx.compose.material3.TextButton(onClick = { showTrackMenuFor = null; engine.setTrackFrozen(track.id, !track.isFrozen) }, colors = btnColors) { Text(if (track.isFrozen) "Unfreeze Track" else "Freeze Track") }
                            androidx.compose.material3.TextButton(onClick = { showTrackMenuFor = null; /* Bounce To Audio not implemented yet */ }, colors = btnColors) { Text("Bounce To Audio") }
                            androidx.compose.material3.TextButton(onClick = { showTrackMenuFor = null; /* Route To Bus not implemented yet */ }, colors = btnColors) { Text("Route To Bus") }
                            androidx.compose.material3.TextButton(onClick = { showTrackMenuFor = null; engine.setTrackMute(track.id, !track.isMuted) }, colors = btnColors) { Text(if (track.isMuted) "Unmute" else "Mute") }
                            androidx.compose.material3.TextButton(onClick = { showTrackMenuFor = null; engine.setTrackSolo(track.id, !track.isSoloed) }, colors = btnColors) { Text(if (track.isSoloed) "Unsolo" else "Solo") }
                            
                            if (trackIndex > 0) {
                                androidx.compose.material3.TextButton(onClick = { showTrackMenuFor = null; engine.moveTrack(trackIndex, trackIndex - 1) }, colors = btnColors) { Text("Move Up") }
                            }
                            if (trackIndex < project.tracks.size - 1) {
                                androidx.compose.material3.TextButton(onClick = { showTrackMenuFor = null; engine.moveTrack(trackIndex, trackIndex + 1) }, colors = btnColors) { Text("Move Down") }
                            }
                            androidx.compose.material3.TextButton(onClick = { showTrackMenuFor = null; trackToDeleteId = track.id }, colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = LoopixTheme.colors.errorTitle)) { Text("Delete Channel") }
                        }
                    },
                    confirmButton = {
                        androidx.compose.material3.TextButton(onClick = { showTrackMenuFor = null }) { Text("Close") }
                    },
                    containerColor = LoopixTheme.colors.panelBackground
                )
            }
        }

        trackToDeleteId?.let { trackId ->
            val track = project.tracks.find { it.id == trackId }
            if (track != null) {
                if (track.type == com.example.arrangement.TrackType.MASTER) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { trackToDeleteId = null },
                        title = { Text("Error", color = LoopixTheme.colors.textPrimary) },
                        text = { 
                            Text("Master Channel cannot be deleted.", color = LoopixTheme.colors.textSecondary)
                        },
                        confirmButton = {
                            androidx.compose.material3.TextButton(onClick = { trackToDeleteId = null }) { Text("OK", color = LoopixTheme.colors.textPrimary) }
                        },
                        containerColor = LoopixTheme.colors.panelBackground
                    )
                } else {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { trackToDeleteId = null },
                        title = { Text("Delete Channel?", color = LoopixTheme.colors.textPrimary) },
                        text = { 
                            Text("This will permanently remove:\n\n✓ Channel\n✓ Clips\n✓ Automation\n✓ Plugin Rack\n✓ Mixer Strip Assignments", color = LoopixTheme.colors.textSecondary)
                        },
                        confirmButton = {
                            androidx.compose.material3.TextButton(onClick = { 
                                trackToDeleteId = null
                                engine.removeTrack(track.id) 
                            }) { Text("Delete", color = LoopixTheme.colors.errorTitle) }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(onClick = { trackToDeleteId = null }) { Text("Cancel") }
                        },
                        containerColor = LoopixTheme.colors.panelBackground
                    )
                }
            }
        }

        showRenameDialogFor?.let { trackId ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showRenameDialogFor = null },
                title = { Text("Rename Track", color = LoopixTheme.colors.textPrimary) },
                text = {
                    androidx.compose.material3.OutlinedTextField(
                        value = renameText,
                        onValueChange = { renameText = it },
                        singleLine = true,
                        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                            focusedTextColor = LoopixTheme.colors.textPrimary,
                            unfocusedTextColor = LoopixTheme.colors.textPrimary
                        )
                    )
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = { 
                        engine.renameTrack(trackId, renameText)
                        showRenameDialogFor = null 
                    }) { Text("Save") }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(onClick = { showRenameDialogFor = null }) { Text("Cancel") }
                },
                containerColor = LoopixTheme.colors.panelBackground
            )
        }

        showColorMenuFor?.let { trackId ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showColorMenuFor = null },
                title = { Text("Choose Color", color = LoopixTheme.colors.textPrimary) },
                text = {
                    val colors = listOf(
                        Color(0xFF4CAF50), Color(0xFF2196F3), Color(0xFFFF9800),
                        Color(0xFF9C27B0), Color(0xFFE91E63), Color(0xFF00BCD4),
                        Color(0xFFFFC107), Color(0xFF8BC34A), Color(0xFF3F51B5)
                    )
                    androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                        columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(3),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(colors.size) { i ->
                            Box(modifier = Modifier.size(40.dp).background(colors[i], androidx.compose.foundation.shape.CircleShape).clickable {
                                engine.changeTrackColor(trackId, colors[i])
                                showColorMenuFor = null
                            })
                        }
                    }
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = { showColorMenuFor = null }) { Text("Cancel") }
                },
                containerColor = LoopixTheme.colors.panelBackground
            )
        }
    }
}

@Composable
fun ArrangementToolbar(engine: ArrangementEngine, project: DawProject, onOpenMixer: () -> Unit = {}) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .background(Color(0xFF333333))
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
    ) {
        val isPlaying by engine.isPlaying.collectAsState()
        val isRecording by engine.isRecording.collectAsState()
        val punchIn by engine.recordingEngine.punchInBeat.collectAsState()
        
        Button(onClick = { engine.toggleRecord() }) {
            Text(if (isRecording) "Stop Rec" else "Record", color = if (isRecording) Color.Red else Color.Unspecified)
        }
        
        Button(onClick = { 
            if (punchIn == null) {
                engine.recordingEngine.setPunchIn(engine.playheadPosition.value)
            } else {
                engine.recordingEngine.setPunchIn(null)
            }
        }) {
            Text(if (punchIn == null) "Punch" else "Clear Punch", color = if (punchIn != null) Color.Red else Color.Unspecified)
        }
        
        Button(onClick = { if (isPlaying) engine.pause() else engine.play() }) {
            Text(if (isPlaying) "Pause" else "Play")
        }
        Button(onClick = { engine.stop() }) {
            Text("Stop")
        }
        
        val isLoopEnabled by engine.timelineState.isLoopEnabled.collectAsState()
        Button(onClick = { engine.toggleLoop() }) {
            Text(if (isLoopEnabled) "Loop ON" else "Loop OFF")
        }
        
        val isMetronomeEnabled by engine.metronomeEngine.isEnabled.collectAsState()
        Button(onClick = { engine.metronomeEngine.setEnabled(!isMetronomeEnabled) }) {
            Text(if (isMetronomeEnabled) "CLICK ON" else "CLICK OFF", color = if (isMetronomeEnabled) Color.Green else Color.Unspecified)
        }
        
        val countInBars by engine.metronomeEngine.countInBars.collectAsState()
        Button(onClick = { 
            val next = when (countInBars) {
                0 -> 1
                1 -> 2
                2 -> 4
                else -> 0
            }
            engine.metronomeEngine.setCountInBars(next)
        }) {
            Text(if (countInBars == 0) "Count: OFF" else "Count: $countInBars bar")
        }
        
        Spacer(modifier = Modifier.width(16.dp))
        
        var expanded by remember { mutableStateOf(false) }
        Box {
            Button(onClick = { expanded = true }) {
                Text("+ Track")
            }
            AddTrackMenu(
                expanded = expanded, 
                onDismiss = { expanded = false }, 
                onAddTrack = { type, name, color -> 
                    engine.addTrack(type, name, color)
                    val newTrack = engine.project.value.tracks.last()
                    val barDuration = project.timeSignature.numerator * (4.0 / project.timeSignature.denominator)
                    engine.addClip(newTrack.id, 0.0, barDuration) // Create initial clip
                    
                    // Auto load default instruments
                    if (type == com.example.arrangement.TrackType.DRUM) {
                        engine.addPlugin(newTrack.id, "Sampler", com.example.arrangement.PluginType.SYNTH, 1)
                    } else if (type == com.example.arrangement.TrackType.SYNTH) {
                        engine.addPlugin(newTrack.id, "NovaSynth", com.example.arrangement.PluginType.SYNTH, 0)
                    }
                }
            )
        }
        
        Button(onClick = {
            if (project.tracks.isNotEmpty()) {
                val barDuration = project.timeSignature.numerator * (4.0 / project.timeSignature.denominator)
                engine.addClip(project.tracks.last().id, 0.0, barDuration)
            }
        }) {
            Text("+ Add Clip")
        }

        Spacer(modifier = Modifier.weight(1f))

        Button(onClick = onOpenMixer) {
            Text("MIXER")
        }
    }
}

@Composable
fun TrackHeader(
    track: ArrangementTrack, 
    trackHeight: androidx.compose.ui.unit.Dp = 60.dp, 
    isSelected: Boolean = false,
    onSelect: () -> Unit = {},
    onDoubleTap: () -> Unit = {},
    onLongPress: () -> Unit = {},
    onToggleAutomation: () -> Unit = {},
    onToggleArm: () -> Unit = {},
    onToggleMonitor: () -> Unit = {},
    onToggleFreeze: () -> Unit = {},
    onToggleMute: () -> Unit = {},
    onToggleSolo: () -> Unit = {},
    onPanChange: (Float) -> Unit = {},
    onDragReorder: (Float) -> Unit = {},
    onDragEnd: () -> Unit = {}
) {
    val trackAccent = com.example.ui.theme.TrackAccentManager.harmonizeTrackColor(track.color)
    val levels by com.example.audio.NativeAudioEngine.trackLevels.collectAsState()
    val (meterL, meterR) = levels[track.mixerChannelBinding] ?: Pair(0f, 0f)
    
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(trackHeight)
            .background(
                if (isSelected) trackAccent.copy(alpha = 0.12f) 
                else if (track.isArmed) LoopixTheme.colors.errorTitle.copy(alpha = 0.08f) 
                else LoopixTheme.colors.panelBackground
            )
            .border(
                if (isSelected) LoopixTheme.dimensions.thickBorder else LoopixTheme.dimensions.thinBorder,
                if (isSelected) trackAccent else LoopixTheme.colors.border
            )
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onSelect() },
                    onDoubleTap = { onDoubleTap() },
                    onLongPress = { onLongPress() }
                )
            }
            .padding(4.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
    ) {
        // Drag Handle
        Box(
            modifier = Modifier
                .width(20.dp)
                .fillMaxHeight()
                .pointerInput(track.id) {
                    detectDragGestures(
                        onDragStart = { },
                        onDrag = { change, dragAmount -> 
                            change.consume()
                            onDragReorder(dragAmount.y)
                        },
                        onDragEnd = { onDragEnd() },
                        onDragCancel = { onDragEnd() }
                    )
                },
            contentAlignment = androidx.compose.ui.Alignment.Center
        ) {
            Text("⋮⋮", color = LoopixTheme.colors.textSecondary, fontSize = 16.sp)
        }

        val animatedMeterL by androidx.compose.animation.core.animateFloatAsState(
            targetValue = meterL,
            animationSpec = androidx.compose.animation.core.tween(50, easing = androidx.compose.animation.core.LinearEasing)
        )
        val animatedMeterR by androidx.compose.animation.core.animateFloatAsState(
            targetValue = meterR,
            animationSpec = androidx.compose.animation.core.tween(50, easing = androidx.compose.animation.core.LinearEasing)
        )

        Row(
            modifier = Modifier.padding(start = 2.dp, end = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            MeterBar(level = animatedMeterL, color = trackAccent, height = trackHeight - 16.dp)
            MeterBar(level = animatedMeterR, color = trackAccent, height = trackHeight - 16.dp)
        }
        
        Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = track.name, color = LoopixTheme.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, style = LoopixTheme.typography.bodySmall)
                    Text(text = track.type.name, color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelSmall)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (track.isArmed) LoopixTheme.colors.errorTitle.copy(alpha = 0.8f) else LoopixTheme.colors.surface)
                            .clickable { onToggleArm() },
                        contentAlignment = androidx.compose.ui.Alignment.Center
                    ) {
                        Text("●", color = if (track.isArmed) Color.White else LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelSmall)
                    }
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (track.isMuted) LoopixTheme.colors.errorTitle.copy(alpha = 0.8f) else LoopixTheme.colors.surface)
                            .clickable { onToggleMute() },
                        contentAlignment = androidx.compose.ui.Alignment.Center
                    ) {
                        Text("M", color = if (track.isMuted) Color.White else LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelSmall)
                    }
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (track.isSoloed) LoopixTheme.colors.accentCyan.copy(alpha = 0.8f) else LoopixTheme.colors.surface)
                            .clickable { onToggleSolo() },
                        contentAlignment = androidx.compose.ui.Alignment.Center
                    ) {
                        Text("S", color = if (track.isSoloed) Color.Black else LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelSmall)
                    }
                }
            }
            
            Spacer(Modifier.height(4.dp))
            
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(16.dp)
                    .pointerInput(track.id) {
                        detectDragGestures(
                            onDrag = { change, dragAmount -> 
                                change.consume()
                                val w = size.width
                                val dpChange = (dragAmount.x / w) * 2f
                                val newPan = (track.pan + dpChange).coerceIn(-1f, 1f)
                                onPanChange(newPan)
                            }
                        )
                    },
                contentAlignment = androidx.compose.ui.Alignment.Center
            ) {
                Box(modifier = Modifier.fillMaxWidth(0.9f).height(2.dp).background(LoopixTheme.colors.border))
                
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("◄", color = LoopixTheme.colors.textSecondary, fontSize = 8.sp)
                    Text("►", color = LoopixTheme.colors.textSecondary, fontSize = 8.sp)
                }

                val offset = (track.pan * 0.45f)
                BoxWithConstraints {
                    val halfWidth = maxWidth / 2
                    val pxOffset = (halfWidth.value * offset)
                    Box(
                        modifier = Modifier
                            .offset(x = pxOffset.dp)
                            .size(8.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(trackAccent)
                    )
                }
            }
        }
    }
}

@Composable
fun MeterBar(level: Float, color: Color, height: androidx.compose.ui.unit.Dp) {
    val mappedLevel = level.coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .width(4.dp)
            .height(height)
            .background(LoopixTheme.colors.surface),
        contentAlignment = androidx.compose.ui.Alignment.BottomCenter
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .fillMaxHeight(mappedLevel)
                .background(color)
        )
    }
}

@Composable
fun AutomationHeader(
    target: com.example.arrangement.AutomationTarget, 
    trackHeight: androidx.compose.ui.unit.Dp,
    onDelete: () -> Unit = {},
    onSetMode: (com.example.arrangement.InterpolationType) -> Unit = {}
) {
    var isEnabled by remember { mutableStateOf(true) }
    
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(trackHeight)
            .border(LoopixTheme.dimensions.thinBorder, LoopixTheme.colors.border)
            .background(LoopixTheme.colors.surface)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
    ) {
        // Enable toggle
        Box(modifier = Modifier
            .size(16.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(if (isEnabled) LoopixTheme.colors.accentCyan else LoopixTheme.colors.panelBackground)
            .border(1.dp, LoopixTheme.colors.borderLight, androidx.compose.foundation.shape.CircleShape)
            .clickable { isEnabled = !isEnabled }
        )
        
        Spacer(Modifier.width(8.dp))
        
        val name = when(target.targetType) {
            com.example.arrangement.TargetType.FX_PARAM -> "FX Param"
            else -> target.targetType.name.lowercase().capitalize()
        }
        Text(text = name, color = if(isEnabled) LoopixTheme.colors.textPrimary else LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelSmall, modifier = Modifier.weight(1f))
        
        var showMenu by remember { mutableStateOf(false) }
        Box {
            androidx.compose.material3.IconButton(onClick = { showMenu = true }, modifier = Modifier.size(24.dp)) {
                androidx.compose.material3.Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = "Menu",
                    tint = LoopixTheme.colors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
            androidx.compose.material3.DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }, modifier = Modifier.background(LoopixTheme.colors.surfaceHeader)) {
                androidx.compose.material3.DropdownMenuItem(text = { Text("Step", color = LoopixTheme.colors.textPrimary) }, onClick = { onSetMode(com.example.arrangement.InterpolationType.STEP); showMenu = false })
                androidx.compose.material3.DropdownMenuItem(text = { Text("Linear", color = LoopixTheme.colors.textPrimary) }, onClick = { onSetMode(com.example.arrangement.InterpolationType.LINEAR); showMenu = false })
                androidx.compose.material3.DropdownMenuItem(text = { Text("Smooth Curve", color = LoopixTheme.colors.textPrimary) }, onClick = { onSetMode(com.example.arrangement.InterpolationType.SMOOTH); showMenu = false })
            }
        }
        
        // Delete button
        androidx.compose.material3.IconButton(onClick = onDelete, modifier = Modifier.size(24.dp)) {
            androidx.compose.material3.Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Delete Automation",
                tint = LoopixTheme.colors.textSecondary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
fun AutomationLane(
    target: com.example.arrangement.AutomationTarget, 
    trackColor: Color,
    clips: List<com.example.arrangement.AutomationClip>, 
    zoomX: Float, offsetX: Float, 
    trackHeight: androidx.compose.ui.unit.Dp,
    snapBeat: (Double) -> Double = { it },
    onClipUpdate: (com.example.arrangement.AutomationClip) -> Unit
) {
    val screenWidth = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    val density = androidx.compose.ui.platform.LocalDensity.current
    val screenWidthPx = with(density) { screenWidth.dp.toPx() }
    
    val startBeat = (-offsetX / zoomX).toDouble().coerceAtLeast(0.0)
    val endBeat = ((screenWidthPx - offsetX) / zoomX).toDouble().coerceAtLeast(0.0)
    val curveColor = com.example.ui.theme.TrackAccentManager.harmonizeTrackColor(trackColor)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(trackHeight)
            .border(LoopixTheme.dimensions.thinBorder, LoopixTheme.colors.border)
            .background(LoopixTheme.colors.surfaceHeader.copy(alpha=0.5f))
    ) {
        val visibleClips = androidx.compose.runtime.remember(clips, startBeat, endBeat) {
            clips.filter { it.endBeat > startBeat && it.startBeat < endBeat }
        }
        
        visibleClips.forEach { clip ->
            androidx.compose.runtime.key(clip.id) {
                val density = androidx.compose.ui.platform.LocalDensity.current
                val xDp = with(density) { (clip.startBeat * zoomX + offsetX).toFloat().toDp() }
                val widthDp = with(density) { ((clip.endBeat - clip.startBeat) * zoomX).toFloat().toDp() }
                
                var localPoints by remember(clip.points) { mutableStateOf(clip.points) }
                var activePointIndex by remember { mutableStateOf<Int?>(null) }
                
                Box(
                modifier = Modifier
                    .offset(x = xDp)
                    .width(widthDp)
                    .fillMaxHeight()
                    .padding(vertical = 4.dp)
                    .clip(RoundedCornerShape(LoopixTheme.dimensions.borderRadius))
                    .background(LoopixTheme.colors.panelBackground.copy(alpha = 0.8f))
                    .border(1.dp, LoopixTheme.colors.borderLight, RoundedCornerShape(LoopixTheme.dimensions.borderRadius))
                    .pointerInput(clip) {
                        detectTapGestures(
                            onDoubleTap = { offset ->
                                if (size.width <= 0 || size.height <= 0) return@detectTapGestures
                                val totalBeats = (clip.endBeat - clip.startBeat).coerceAtLeast(0.01)
                                val beat = (offset.x / size.width) * totalBeats
                                val value = 1f - (offset.y / size.height)
                                val newPoints = localPoints.toMutableList()
                                newPoints.add(com.example.arrangement.AutomationPoint(beat, value.coerceIn(0f, 1f)))
                                localPoints = newPoints
                                onClipUpdate(clip.copy(points = newPoints))
                            }
                        )
                    }
                    .pointerInput(clip) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                if (size.width <= 0 || size.height <= 0) return@detectDragGestures
                                val totalBeats = (clip.endBeat - clip.startBeat).coerceAtLeast(0.01)
                                val beatAtClick = (offset.x / size.width) * totalBeats
                                val valueAtClick = 1f - (offset.y / size.height)
                                // Find closest point
                                val thresholdX = (20f / size.width) * totalBeats // 20px threshold
                                val thresholdY = (20f / size.height)
                                val closest = localPoints.indexOfFirst { pt -> 
                                    java.lang.Math.abs(pt.time - beatAtClick) < thresholdX && java.lang.Math.abs(pt.value - valueAtClick) < thresholdY
                                }
                                activePointIndex = if (closest != -1) closest else null
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                if (size.width <= 0 || size.height <= 0) return@detectDragGestures
                                activePointIndex?.let { i ->
                                    val totalBeats = (clip.endBeat - clip.startBeat).coerceAtLeast(0.01)
                                    val offset = change.position
                                    val newBeatRaw = clip.startBeat + ((offset.x / size.width) * totalBeats)
                                    val snappedBeat = snapBeat(newBeatRaw).coerceIn(clip.startBeat, clip.endBeat)
                                    val newBeat = snappedBeat - clip.startBeat 
                                    val newValue = (1f - (offset.y / size.height)).coerceIn(0f, 1f)
                                    
                                    val newPoints = localPoints.toMutableList()
                                    newPoints[i] = newPoints[i].copy(time = newBeat, value = newValue)
                                    localPoints = newPoints
                                }
                            },
                            onDragEnd = {
                                if (activePointIndex != null) {
                                    onClipUpdate(clip.copy(points = localPoints))
                                    activePointIndex = null
                                }
                            }
                        )
                    }
            ) {
                // Draw curve
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val pW = size.width
                    val pH = size.height
                    val totalBeats = (clip.endBeat - clip.startBeat).coerceAtLeast(0.01)

                    if (localPoints.isNotEmpty()) {
                        val path = androidx.compose.ui.graphics.Path()
                        val sorted = localPoints.sortedBy { it.time }
                        
                        sorted.forEachIndexed { index, pt ->
                            val px = (pt.time / totalBeats).toFloat() * pW
                            val py = (1f - pt.value) * pH
                            
                            if (index == 0) {
                                path.moveTo(px, py)
                            } else {
                                path.lineTo(px, py)
                            }
                        }
                        
                        val lastPx = pW
                        val lastPy = (1f - sorted.last().value) * pH
                        path.lineTo(lastPx, lastPy)
                        
                        drawPath(
                            path = path,
                            color = curveColor,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(
                                width = 1.5.dp.toPx(),
                                cap = androidx.compose.ui.graphics.StrokeCap.Round,
                                join = androidx.compose.ui.graphics.StrokeJoin.Round
                            )
                        )
                        
                        // Draw Points
                        sorted.forEach { pt ->
                            val px = (pt.time / totalBeats).toFloat() * pW
                            val py = (1f - pt.value) * pH
                            drawCircle(color = LoopixTheme.colors.textPrimary, radius = 3.dp.toPx(), center = androidx.compose.ui.geometry.Offset(px, py))
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable
fun TimelineRuler(
    modifier: Modifier = Modifier, 
    zoomX: Float, 
    offsetX: Float,
    isLoopEnabled: Boolean,
    loopStartBeat: Double,
    loopEndBeat: Double,
    punchInBeat: Double? = null,
    timeSignature: com.example.arrangement.TimeSignature = com.example.arrangement.TimeSignature(4, 4),
    gridInterval: Double = 1.0,
    onSeek: (Double) -> Unit = {},
    onScrub: (Double) -> Unit = {},
    onToggleLoop: (Double) -> Unit = {},
    onLoopChange: (Double, Double) -> Unit = { _, _ -> }
) {
    val currentZoomX by androidx.compose.runtime.rememberUpdatedState(zoomX)
    val currentOffsetX by androidx.compose.runtime.rememberUpdatedState(offsetX)
    val currentLoopStart by androidx.compose.runtime.rememberUpdatedState(loopStartBeat)
    val currentLoopEnd by androidx.compose.runtime.rememberUpdatedState(loopEndBeat)

    Box(
        modifier = modifier
            .background(LoopixTheme.colors.surfaceHeader)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { tapOffset ->
                        val beat = ((tapOffset.x - currentOffsetX) / currentZoomX).toDouble().coerceAtLeast(0.0)
                        onSeek(beat)
                    },
                    onLongPress = { tapOffset ->
                        val beat = ((tapOffset.x - currentOffsetX) / currentZoomX).toDouble().coerceAtLeast(0.0)
                        onToggleLoop(beat)
                    }
                )
            }
            .pointerInput(Unit) {
                var lastBeat = 0.0
                detectDragGestures(
                    onDrag = { change, _ ->
                        change.consume()
                        val beat = ((change.position.x - currentOffsetX) / currentZoomX).toDouble().coerceAtLeast(0.0)
                        lastBeat = beat
                        onScrub(beat)
                    },
                    onDragEnd = {
                        onSeek(lastBeat)
                    },
                    onDragCancel = {
                        onSeek(lastBeat)
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            clipRect {
                val width = size.width
                val height = size.height
                
                // Draw ticks for beats
                val startBeat = (-offsetX / zoomX).coerceAtLeast(0f)
                val endBeat = ((width - offsetX) / zoomX).coerceAtLeast(0f)

                val barBeats = timeSignature.numerator * (4.0 / timeSignature.denominator)
                val safeInterval = gridInterval.coerceAtLeast(0.0625)
                val startGrid = kotlin.math.floor(startBeat / safeInterval).toInt()
                val endGrid = kotlin.math.ceil(endBeat / safeInterval).toInt()

                var count = 0
                for (i in startGrid..endGrid) {
                    if (count > 2000) break
                    val currentBeat = i * safeInterval
                    val x = (currentBeat * zoomX).toFloat() + offsetX
                    
                    val isBar = kotlin.math.abs(currentBeat % barBeats) < 0.001
                    val tickHeight = if (isBar) height else height / 2
                    val tickColor = if (isBar) LoopixTheme.colors.textSecondary else LoopixTheme.colors.borderLight
                    
                    drawLine(
                        color = tickColor,
                        start = Offset(x, height - tickHeight),
                        end = Offset(x, height),
                        strokeWidth = if (isBar) 2f else 1f
                    )
                    count++
                }
                
                // Draw punch point
                if (punchInBeat != null) {
                    val punchX = (punchInBeat.toFloat() * zoomX) + offsetX
                    drawLine(
                        color = Color.Red,
                        start = Offset(punchX, 0f),
                        end = Offset(punchX, height),
                        strokeWidth = 3f
                    )
                    // Draw red arrow for punch
                    val path = androidx.compose.ui.graphics.Path().apply {
                        moveTo(punchX - 6f, 0f)
                        lineTo(punchX + 6f, 0f)
                        lineTo(punchX, 10f)
                        close()
                    }
                    drawPath(path, Color.Red)
                }

                // Draw Loop Range
                if (isLoopEnabled) {
                    val lStartX = (loopStartBeat.toFloat() * zoomX) + offsetX
                    val lEndX = (loopEndBeat.toFloat() * zoomX) + offsetX
                    
                    drawRect(
                        color = LoopixTheme.colors.accentCyan.copy(alpha = 0.2f),
                        topLeft = Offset(lStartX, 0f),
                        size = androidx.compose.ui.geometry.Size((lEndX - lStartX).coerceAtLeast(0f), height)
                    )

                    drawLine(
                        color = LoopixTheme.colors.accentCyan,
                        start = Offset(lStartX, 0f),
                        end = Offset(lStartX, height),
                        strokeWidth = 2f
                    )

                    drawLine(
                        color = LoopixTheme.colors.accentCyan,
                        start = Offset(lEndX, 0f),
                        end = Offset(lEndX, height),
                        strokeWidth = 2f
                    )
                }
            }
        }

        if (isLoopEnabled) {
            val density = androidx.compose.ui.platform.LocalDensity.current
            val startDp = with(density) { ((loopStartBeat * zoomX) + offsetX).toFloat().toDp() }
            val widthDp = with(density) { ((loopEndBeat - loopStartBeat) * zoomX).toFloat().coerceAtLeast(0f).toDp() }
            val handleW = 20.dp

            Box(modifier = Modifier.fillMaxHeight().width(widthDp).offset(x = startDp)) {
                // Left Handle
                var accumDrag by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
                var startVal by androidx.compose.runtime.remember { androidx.compose.runtime.mutableDoubleStateOf(0.0) }
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(handleW)
                        .align(androidx.compose.ui.Alignment.CenterStart)
                        .offset(x = (-handleW/2))
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { accumDrag = 0f; startVal = currentLoopStart },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    accumDrag += dragAmount.x
                                    val deltaBeat = (accumDrag / currentZoomX).toDouble()
                                    val safeInterval = gridInterval.coerceAtLeast(0.0625)
                                    val newStart = kotlin.math.round((startVal + deltaBeat) / safeInterval) * safeInterval
                                    val minDist = safeInterval
                                    val finalStart = newStart.coerceAtMost(currentLoopEnd - minDist).coerceAtLeast(0.0)
                                    onLoopChange(finalStart, currentLoopEnd)
                                }
                            )
                        }
                )
                // Right Handle
                var accumDragRight by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
                var endVal by androidx.compose.runtime.remember { androidx.compose.runtime.mutableDoubleStateOf(0.0) }
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(handleW)
                        .align(androidx.compose.ui.Alignment.CenterEnd)
                        .offset(x = (handleW/2))
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { accumDragRight = 0f; endVal = currentLoopEnd },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    accumDragRight += dragAmount.x
                                    val deltaBeat = (accumDragRight / currentZoomX).toDouble()
                                    val safeInterval = gridInterval.coerceAtLeast(0.0625)
                                    val newEnd = kotlin.math.round((endVal + deltaBeat) / safeInterval) * safeInterval
                                    val minDist = safeInterval
                                    val finalEnd = newEnd.coerceAtLeast(currentLoopStart + minDist)
                                    onLoopChange(currentLoopStart, finalEnd)
                                }
                            )
                        }
                )
            }
        }
    }
}

@Composable
fun TrackLane(
    track: ArrangementTrack, 
    zoomX: Float, 
    offsetX: Float, 
    isSelected: Boolean = false,
    selectedClipIds: Set<String> = emptySet(),
    onSelect: () -> Unit = {},
    onClearSelection: () -> Unit = {},
    onClipSelect: (String) -> Unit = {},
    onClipDoubleTap: (TimelineClip) -> Unit = {}, 
    onClipLongPress: (TimelineClip) -> Unit = {},
    onCreateClip: (Double) -> Unit = {},
    onMoveClip: (String, Double) -> Unit = { _, _ -> },
    onResizeClipLeft: (String, Double) -> Unit = { _, _ -> },
    onResizeClipRight: (String, Double) -> Unit = { _, _ -> },
    onTimeStretchClipRight: (String, Double) -> Unit = { _, _ -> },
    onMoveGroupStart: () -> Unit = {},
    onMoveGroup: (Double, Float) -> Unit = { _, _ -> },
    onMoveGroupEnd: () -> Unit = {},
    trackHeight: androidx.compose.ui.unit.Dp = 60.dp,
    audioClipCache: com.example.recording.AudioClipCache? = null,
    isRecording: Boolean = false,
    recordingStartBeat: Double = 0.0,
    playheadBeat: Double = 0.0
) {
    val screenWidth = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    val density = androidx.compose.ui.platform.LocalDensity.current
    val screenWidthPx = with(density) { screenWidth.dp.toPx() }
    
    val startBeat = (-offsetX / zoomX).toDouble().coerceAtLeast(0.0)
    val endBeat = ((screenWidthPx - offsetX) / zoomX).toDouble().coerceAtLeast(0.0)
    val trackAccent = com.example.ui.theme.TrackAccentManager.harmonizeTrackColor(track.color)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(trackHeight)
            .background(LoopixTheme.colors.surface)
            .border(
                LoopixTheme.dimensions.thinBorder,
                LoopixTheme.colors.border
            )
            .pointerInput(track.id, zoomX, offsetX, selectedClipIds) {
                detectTapGestures(
                    onTap = { offset ->
                        if (selectedClipIds.isNotEmpty()) {
                            onClearSelection()
                        } else {
                            onSelect()
                            val beat = ((offset.x - offsetX) / zoomX).toDouble().coerceAtLeast(0.0)
                            onCreateClip(beat)
                        }
                    }
                )
            }
    ) {
        // Render only visible clips
        val visibleClips = androidx.compose.runtime.remember(track.clips, startBeat, endBeat) {
            track.clips.filter { it.endBeat > startBeat && it.startBeat < endBeat }
        }
        
        visibleClips.forEach { clip ->
            ClipItem(
                clip = clip, 
                color = track.color, 
                zoomX = zoomX, 
                offsetX = offsetX, 
                isSelected = selectedClipIds.contains(clip.id),
                onClipSelect = { onClipSelect(clip.id) },
                onClipDoubleTap = { onClipDoubleTap(clip) }, 
                onClipLongPress = { onClipLongPress(clip) },
                onMoveClip = { newBeat -> onMoveClip(clip.id, newBeat) },
                onResizeClipLeft = { newBeat -> onResizeClipLeft(clip.id, newBeat) },
                onResizeClipRight = { newBeat -> onResizeClipRight(clip.id, newBeat) },
                onTimeStretchClipRight = { newBeat -> onTimeStretchClipRight(clip.id, newBeat) },
                onMoveGroupStart = onMoveGroupStart,
                onMoveGroup = onMoveGroup,
                onMoveGroupEnd = onMoveGroupEnd,
                audioClipCache = audioClipCache,
                isDrum = track.type == com.example.arrangement.TrackType.DRUM
            )
        }
        
        // Live Recording Clip representation
        if (isRecording && playheadBeat > recordingStartBeat) {
            val xDp = with(density) { (recordingStartBeat * zoomX + offsetX).toFloat().toDp() }
            val widthDp = with(density) { ((playheadBeat - recordingStartBeat) * zoomX).toFloat().coerceAtLeast(0f).toDp() }
            Box(
                modifier = Modifier
                    .offset(x = xDp)
                    .width(widthDp)
                    .fillMaxHeight()
                    .padding(vertical = 4.dp)
                    .clip(RoundedCornerShape(LoopixTheme.dimensions.borderRadius))
                    .background(Color.Red.copy(alpha = 0.4f))
                    .border(1.dp, Color.Red, RoundedCornerShape(LoopixTheme.dimensions.borderRadius)),
                contentAlignment = androidx.compose.ui.Alignment.Center
            ) {
                Text("Recording...", color = Color.White, style = LoopixTheme.typography.labelSmall)
            }
        }
    }
}

enum class DragMode { MOVE, RESIZE_LEFT, RESIZE_RIGHT, TIME_STRETCH }

@Composable
fun ClipItem(
    clip: TimelineClip, 
    color: Color, 
    zoomX: Float, 
    offsetX: Float, 
    isSelected: Boolean = false,
    onClipSelect: () -> Unit = {},
    onClipDoubleTap: () -> Unit = {}, 
    onClipLongPress: () -> Unit = {},
    onMoveClip: (Double) -> Unit = {},
    onResizeClipLeft: (Double) -> Unit = {},
    onResizeClipRight: (Double) -> Unit = {},
    onTimeStretchClipRight: (Double) -> Unit = {},
    onMoveGroupStart: () -> Unit = {},
    onMoveGroup: (Double, Float) -> Unit = { _, _ -> },
    onMoveGroupEnd: () -> Unit = {},
    audioClipCache: com.example.recording.AudioClipCache? = null,
    isDrum: Boolean = false,
    bpm: Double = 120.0
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    var temporaryStartBeat by remember(clip.startBeat) { mutableStateOf(clip.startBeat) }
    var temporaryEndBeat by remember(clip.endBeat) { mutableStateOf(clip.endBeat) }

    val xDp = with(density) { (temporaryStartBeat * zoomX + offsetX).toFloat().toDp() }
    val widthDp = with(density) { ((temporaryEndBeat - temporaryStartBeat) * zoomX).toFloat().coerceAtLeast(0f).toDp() }
    
    Box(
        modifier = Modifier
            .offset(x = xDp)
            .width(widthDp)
            .fillMaxHeight()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(LoopixTheme.dimensions.borderRadius))
            .background(if (isSelected) color.copy(alpha = 0.5f) else color.copy(alpha = 0.3f))
            .border(if (isSelected) 2.dp else 1.dp, color, RoundedCornerShape(LoopixTheme.dimensions.borderRadius))
            .pointerInput(clip.id) {
                detectTapGestures(
                    onTap = { onClipSelect() },
                    onDoubleTap = { onClipDoubleTap() },
                    onLongPress = { onClipLongPress() }
                )
            }
            .pointerInput(clip.id, zoomX, isSelected) {
                if (isSelected) {
                    var dragMode = DragMode.MOVE
                    var accumDragX = 0f
                    var accumDragY = 0f
                    detectDragGestures(
                        onDragStart = { offset ->
                            val w = size.width
                            if (clip.isAudio && offset.x > w - 40f && offset.y < 40f) {
                                dragMode = DragMode.TIME_STRETCH
                            } else if (offset.x > w - 30f) {
                                dragMode = DragMode.RESIZE_RIGHT
                            } else if (offset.x < 30f) {
                                dragMode = DragMode.RESIZE_LEFT
                            } else {
                                dragMode = DragMode.MOVE
                                onMoveGroupStart()
                            }
                            accumDragX = 0f
                            accumDragY = 0f
                        },
                        onDrag = { _, dragAmount ->
                            accumDragX += dragAmount.x
                            accumDragY += dragAmount.y
                            val dxBeats = (accumDragX / zoomX).toDouble()

                            if (dragMode == DragMode.MOVE) {
                                onMoveGroup(dxBeats, accumDragY)
                            } else if (dragMode == DragMode.RESIZE_RIGHT || dragMode == DragMode.TIME_STRETCH) {
                                temporaryEndBeat = kotlin.math.max(temporaryStartBeat + 0.0625, clip.endBeat + dxBeats)
                            } else if (dragMode == DragMode.RESIZE_LEFT) {
                                temporaryStartBeat = kotlin.math.min(clip.startBeat + dxBeats, temporaryEndBeat - 0.0625).coerceAtLeast(0.0)
                            }
                        },
                        onDragEnd = {
                            if (dragMode == DragMode.MOVE) {
                                onMoveGroupEnd()
                            } else if (dragMode == DragMode.TIME_STRETCH && kotlin.math.abs(temporaryEndBeat - clip.endBeat) > 0.01) {
                                onTimeStretchClipRight(temporaryEndBeat)
                            } else if (dragMode == DragMode.RESIZE_RIGHT && kotlin.math.abs(temporaryEndBeat - clip.endBeat) > 0.01) {
                                onResizeClipRight(temporaryEndBeat)
                            } else if (dragMode == DragMode.RESIZE_LEFT && kotlin.math.abs(temporaryStartBeat - clip.startBeat) > 0.01) {
                                onResizeClipLeft(temporaryStartBeat)
                            }
                        },
                        onDragCancel = {
                            if (dragMode == DragMode.MOVE) {
                                onMoveGroupEnd()
                            } else {
                                temporaryStartBeat = clip.startBeat
                                temporaryEndBeat = clip.endBeat
                            }
                        }
                    )
                }
            }
            .padding(4.dp)
    ) {
        if (isSelected) {
            // Draw resize handles
            Box(
                modifier = Modifier
                    .fillMaxHeight(0.4f)
                    .width(8.dp)
                    .align(androidx.compose.ui.Alignment.CenterStart)
                    .background(LoopixTheme.colors.brand, RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
            )
            Box(
                modifier = Modifier
                    .fillMaxHeight(0.4f)
                    .width(8.dp)
                    .align(androidx.compose.ui.Alignment.CenterEnd)
                    .background(LoopixTheme.colors.brand, RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp))
            )
            if (clip.isAudio) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .offset(x = 8.dp, y = (-8).dp)
                        .align(androidx.compose.ui.Alignment.TopEnd)
                        .background(LoopixTheme.colors.warning, androidx.compose.foundation.shape.CircleShape)
                        .border(1.dp, LoopixTheme.colors.background, androidx.compose.foundation.shape.CircleShape)
                )
            }
        }
        
        if (clip.isAudio) {
            if (clip.filePath != null && audioClipCache != null) {
                var waveformData by androidx.compose.runtime.remember { mutableStateOf<com.example.utils.WaveformData?>(null) }
                LaunchedEffect(clip.id, clip.filePath) {
                    waveformData = audioClipCache.getWaveformAsync(clip.id, clip.filePath!!)
                }
                waveformData?.let { data ->
                    val wf = data.points
                    
                    Canvas(modifier = Modifier.fillMaxSize().padding(top = 16.dp)) {
                        clipRect {
                            val cW = size.width
                            val cH = size.height
                            val mid = cH / 2f
                            
                            val durationSeconds = data.durationUs / 1_000_000.0
                            val totalBeatLength = durationSeconds * (bpm / 60.0)
                            val actualClipLength = (clip.endBeat - clip.startBeat).coerceAtLeast(0.01)
                            
                            val fullW = (totalBeatLength / actualClipLength) * cW * clip.stretchRatio
                            val shiftX = -(clip.clipOffset / actualClipLength) * cW

                            val path = androidx.compose.ui.graphics.Path()
                            if (wf.isNotEmpty()) {
                                var loopIter = 0.0
                                val loopLength = if (clip.isLooping && clip.loopLength > 0) clip.loopLength else actualClipLength
                                
                                while (loopIter < actualClipLength) {
                                    val loopShiftX = (loopIter / actualClipLength) * cW
                                    val startXOffset = shiftX.toFloat() + loopShiftX.toFloat()
                                    val stepX = fullW.toFloat() / wf.size
                                    
                                    path.moveTo(startXOffset, mid)
                                    for (i in wf.indices) {
                                        val x = startXOffset + i * stepX
                                        // only draw if within canvas
                                        if (x < -stepX || x > cW + stepX) continue
                                        val y = wf[i].coerceIn(0f, 1f) * mid
                                        path.lineTo(x, mid - y)
                                    }
                                    for (i in wf.indices.reversed()) {
                                        val x = startXOffset + i * stepX
                                        if (x < -stepX || x > cW + stepX) continue
                                        val y = wf[i].coerceIn(0f, 1f) * mid
                                        path.lineTo(x, mid + y)
                                    }
                                    path.close()
                                    
                                    loopIter += loopLength
                                    if (!clip.isLooping || clip.loopLength <= 0.0) break
                                }
                                drawPath(path, LoopixTheme.colors.textPrimary.copy(alpha = 0.6f))
                            }
                            
                            val length = actualClipLength
                            if (clip.fadeInLengthBeats > 0) {
                                 val fadeW = ((clip.fadeInLengthBeats) / length) * cW
                                 val fadePath = androidx.compose.ui.graphics.Path().apply {
                                     moveTo(0f, cH)
                                     lineTo(0f, 0f)
                                     lineTo(fadeW.toFloat(), cH)
                                     close()
                                 }
                                 drawPath(fadePath, Color.Black.copy(alpha=0.3f))
                            }
                            if (clip.fadeOutLengthBeats > 0) {
                                 val fadeW = ((clip.fadeOutLengthBeats) / length) * cW
                                 val fadePath = androidx.compose.ui.graphics.Path().apply {
                                     moveTo(cW, cH)
                                     lineTo(cW, 0f)
                                     lineTo((cW - fadeW).toFloat(), cH)
                                     close()
                                 }
                                 drawPath(fadePath, Color.Black.copy(alpha=0.3f))
                            }
                        }
                    }
                }
            } else {
                // Fallback rendering
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val pW = size.width
                    val pH = size.height
                    if (pW <= 0f || pH <= 0f) return@Canvas
                    
                    val path = androidx.compose.ui.graphics.Path()
                    val points = 50
                    val step = pW / points
                    path.moveTo(0f, pH / 2f)
                    for (i in 0..points) {
                        val x = i * step
                        val rand = kotlin.math.sin(i * 13.0 + clip.startBeat) * kotlin.math.cos(i * 7.0)
                        val yOff = rand * pH * 0.4f
                        path.lineTo(x, (pH / 2f) + yOff.toFloat())
                        path.lineTo(x, pH / 2f) 
                    }
                    drawPath(path, color.copy(alpha = 0.8f), style = androidx.compose.ui.graphics.drawscope.Stroke(with(density) { 1.dp.toPx() }))
                    
                    val length = (clip.endBeat - clip.startBeat).coerceAtLeast(0.01)
                    if (clip.fadeInLengthBeats > 0) {
                         val fadeW = ((clip.fadeInLengthBeats) / length) * pW
                         val fadePath = androidx.compose.ui.graphics.Path().apply {
                             moveTo(0f, pH)
                             lineTo(0f, 0f)
                             lineTo(fadeW.toFloat(), pH)
                             close()
                         }
                         drawPath(fadePath, Color.Black.copy(alpha=0.3f))
                    }
                    if (clip.fadeOutLengthBeats > 0) {
                         val fadeW = ((clip.fadeOutLengthBeats) / length) * pW
                         val fadePath = androidx.compose.ui.graphics.Path().apply {
                             moveTo(pW, pH)
                             lineTo(pW, 0f)
                             lineTo((pW - fadeW).toFloat(), pH)
                             close()
                         }
                         drawPath(fadePath, Color.Black.copy(alpha=0.3f))
                    }
                }
            }
        } else {
            // MIDI / Drum Clip Visualization
            Canvas(modifier = Modifier.fillMaxSize().padding(top = 16.dp)) {
                clipRect {
                    val pW = size.width
                    val pH = size.height
                    val clipDuration = (clip.endBeat - clip.startBeat).coerceAtLeast(0.01)

                    if (clip.isLooping && clip.loopLength > 0.0) {
                        val loopPixels = (clip.loopLength / clipDuration) * pW
                        var loopX = loopPixels.toFloat()
                        while (loopX < pW) {
                            drawLine(
                                color = LoopixTheme.colors.textPrimary.copy(alpha = 0.2f),
                                start = Offset(loopX, 0f),
                                end = Offset(loopX, pH),
                                strokeWidth = 1f,
                                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5f, 5f))
                            )
                            loopX += loopPixels.toFloat()
                        }
                    }

                    if (isDrum) {
                        val uniquePitches = clip.notes.map { it.pitch }.distinct().sorted()
                        val numRows = uniquePitches.size.coerceAtLeast(4)
                        clip.notes.forEach { note ->
                            var loopIter = 0.0
                            while (loopIter < (if (clip.isLooping) clipDuration else 0.0625)) {
                                val internalStart = note.startBeat - clip.clipOffset + loopIter
                                val internalEnd = note.endBeat - clip.clipOffset + loopIter

                                if (internalEnd > 0 && internalStart < clipDuration) {
                                    val noteX = (internalStart / clipDuration) * pW
                                    val noteW = (0.25 / clipDuration) * pW
                                    val rowIndex = uniquePitches.indexOf(note.pitch).coerceAtLeast(0)
                                    val noteY = pH - ((rowIndex.toFloat() / numRows) * pH) - (pH / numRows)
                                    val noteH = (pH / numRows) * 0.8f
                                    
                                    val finalW = minOf(noteW.toFloat(), (pW - noteX).toFloat())
                                    if (noteX + finalW > 0) {
                                        drawRect(
                                            color = if (loopIter > 0.0) color.copy(alpha = 0.5f) else color,
                                            topLeft = androidx.compose.ui.geometry.Offset(noteX.toFloat().coerceAtLeast(0f), noteY),
                                            size = androidx.compose.ui.geometry.Size(finalW.coerceAtLeast(2f), noteH)
                                        )
                                    }
                                }
                                if (!clip.isLooping || clip.loopLength <= 0.0) break
                                loopIter += clip.loopLength
                            }
                        }
                    } else {
                        val minNote = clip.notes.minOfOrNull { it.pitch }?.minus(2) ?: 60
                        val maxNote = clip.notes.maxOfOrNull { it.pitch }?.plus(2) ?: 72
                        val noteRange = (maxNote - minNote).coerceAtLeast(12)

                        clip.notes.forEach { note ->
                            var loopIter = 0.0
                            while (loopIter < (if (clip.isLooping) clipDuration else 0.0625)) {
                                val internalStart = note.startBeat - clip.clipOffset + loopIter
                                val internalEnd = note.endBeat - clip.clipOffset + loopIter

                                if (internalEnd > 0 && internalStart < clipDuration) {
                                    val noteX = (internalStart / clipDuration) * pW
                                    val noteW = ((internalEnd - internalStart) / clipDuration) * pW
                                    val normalizedPitch = (note.pitch - minNote).toFloat() / noteRange
                                    val noteY = pH - (normalizedPitch * pH)
                                    val noteH = (pH / noteRange).coerceAtLeast(2f).coerceAtMost(pH / 4f)
                                    
                                    val alphaForVelocity = 0.4f + (note.velocity * 0.6f)
                                    val finalColor = if (loopIter > 0.0) color.copy(alpha = alphaForVelocity * 0.5f) else color.copy(alpha = alphaForVelocity)
                                    
                                    val finalStart = maxOf(0f, noteX.toFloat())
                                    val finalEnd = minOf(pW, (noteX + noteW).toFloat())
                                    val finalW = finalEnd - finalStart
                                    
                                    if (finalW > 0) {
                                        drawRect(
                                            color = finalColor,
                                            topLeft = androidx.compose.ui.geometry.Offset(finalStart, noteY - noteH),
                                            size = androidx.compose.ui.geometry.Size(finalW.coerceAtLeast(2f), noteH)
                                        )
                                    }
                                }
                                if (!clip.isLooping || clip.loopLength <= 0.0) break
                                loopIter += clip.loopLength
                            }
                        }
                    }
                }
            }
        }
        Text(
            text = if (clip.isAudio) "${clip.name} [Audio]" else clip.name, 
            color = LoopixTheme.colors.textPrimary, 
            style = LoopixTheme.typography.labelSmall, 
            maxLines = 1, 
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun PlayheadMarker(engine: ArrangementEngine, zoomX: Float, offsetX: Float, modifier: Modifier = Modifier) {
    val playheadBeat by engine.playheadPosition.collectAsState()
    val isRecording by engine.recordingEngine.isRecording.collectAsState()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val xDp = with(density) { (playheadBeat * zoomX + offsetX).toFloat().toDp() }
    
    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .offset(x = xDp)
                .width(2.dp)
                .fillMaxHeight()
                .background(if (isRecording) Color.Red else Color.Black)
        )
    }
}

@Composable
fun AddTrackMenu(expanded: Boolean, onDismiss: () -> Unit, onAddTrack: (com.example.arrangement.TrackType, String, Color) -> Unit) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.background(LoopixTheme.colors.panelBackground).width(240.dp)
    ) {
        androidx.compose.material3.Text("INSTRUMENTS", style = LoopixTheme.typography.labelSmall, color = LoopixTheme.colors.textSecondary, modifier = Modifier.padding(12.dp, 8.dp))
        DropdownMenuItem(
            text = { Text("Instrument Track", color = LoopixTheme.colors.textPrimary, style = LoopixTheme.typography.bodyMedium) },
            leadingIcon = { Box(modifier = Modifier.size(12.dp).background(Color(0xFF4CAF50), RoundedCornerShape(2.dp))) },
            onClick = { onAddTrack(com.example.arrangement.TrackType.SYNTH, "Instrument", Color(0xFF4CAF50)); onDismiss() }
        )
        DropdownMenuItem(
            text = { Text("Drum Sequencer Track", color = LoopixTheme.colors.textPrimary, style = LoopixTheme.typography.bodyMedium) },
            leadingIcon = { Box(modifier = Modifier.size(12.dp).background(Color(0xFFFF9800), RoundedCornerShape(2.dp))) },
            onClick = { 
                onAddTrack(com.example.arrangement.TrackType.DRUM, "Drums", Color(0xFFFF9800))
                onDismiss() 
            }
        )
        androidx.compose.material3.HorizontalDivider(color = LoopixTheme.colors.borderLight)
        
        androidx.compose.material3.Text("RECORDING", style = LoopixTheme.typography.labelSmall, color = LoopixTheme.colors.textSecondary, modifier = Modifier.padding(12.dp, 8.dp))
        DropdownMenuItem(
            text = { Text("Audio Track", color = LoopixTheme.colors.textPrimary, style = LoopixTheme.typography.bodyMedium) },
            leadingIcon = { Box(modifier = Modifier.size(12.dp).background(Color(0xFF2196F3), RoundedCornerShape(2.dp))) },
            onClick = { onAddTrack(com.example.arrangement.TrackType.AUDIO, "Audio", Color(0xFF2196F3)); onDismiss() }
        )
        androidx.compose.material3.HorizontalDivider(color = LoopixTheme.colors.borderLight)
        
        androidx.compose.material3.Text("ROUTING", style = LoopixTheme.typography.labelSmall, color = LoopixTheme.colors.textSecondary, modifier = Modifier.padding(12.dp, 8.dp))
        DropdownMenuItem(
            text = { Text("Group Bus", color = LoopixTheme.colors.textPrimary, style = LoopixTheme.typography.bodyMedium) },
            leadingIcon = { Box(modifier = Modifier.size(12.dp).background(Color(0xFF9C27B0), RoundedCornerShape(2.dp))) },
            onClick = { onAddTrack(com.example.arrangement.TrackType.GROUP, "Bus", Color(0xFF9C27B0)); onDismiss() }
        )
        DropdownMenuItem(
            text = { Text("FX Return", color = LoopixTheme.colors.textPrimary, style = LoopixTheme.typography.bodyMedium) },
            leadingIcon = { Box(modifier = Modifier.size(12.dp).background(Color(0xFFE91E63), RoundedCornerShape(2.dp))) },
            onClick = { onAddTrack(com.example.arrangement.TrackType.RETURN, "Return", Color(0xFFE91E63)); onDismiss() }
        )
    }
}

