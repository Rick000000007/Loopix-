package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.arrangement.ArrangementEngine
import com.example.arrangement.MidiNote
import com.example.midi.PianoRollEngine
import com.example.midi.PianoRollTool
import kotlinx.coroutines.flow.StateFlow

import com.example.ui.theme.LoopixTheme
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay

@Composable
fun PianoRollView(
    modifier: Modifier = Modifier,
    pianoRollEngine: PianoRollEngine,
    arrangementEngine: ArrangementEngine,
    onClose: () -> Unit
) {
    val notes by pianoRollEngine.notes.collectAsState()
    val activeClipId by pianoRollEngine.activeClipId.collectAsState()
    val currentTool by pianoRollEngine.currentTool.collectAsState()
    val playhead by arrangementEngine.playheadPosition.collectAsState()

    var zoomX by remember { mutableStateOf(100f) } // pixels per beat
        var zoomY by remember { mutableStateOf(28f) } // note height in pixels
    var offsetX by remember { mutableStateOf(0f) } // horizontal scroll in pixels
    var offsetY by remember { mutableStateOf(-3000f) } // vertical scroll (starts around C4)

    val noteHeight = zoomY

    var draggingNoteId by remember { mutableStateOf<String?>(null) }
    var resizingNoteId by remember { mutableStateOf<String?>(null) }
    var isRightEdgeResize by remember { mutableStateOf(true) }
    var dragStartPitch by remember { mutableStateOf(0) }
    var dragStartBeat by remember { mutableStateOf(0.0) }
    var dragStartPointerBeat by remember { mutableStateOf(0.0) }
    var dragStartLength by remember { mutableStateOf(0.0) }
    var dragOriginalNotes by remember { mutableStateOf<List<MidiNote>>(emptyList()) }
    var selectionRectStart by remember { mutableStateOf<Offset?>(null) }
    var selectionRectEnd by remember { mutableStateOf<Offset?>(null) }
    var stretchingNotes by remember { mutableStateOf(false) }
    var scalingNotes by remember { mutableStateOf(false) }
    var dragStartAnchorBeat by remember { mutableStateOf(0.0) }
    
    var showContextMenu by remember { mutableStateOf(false) }
    var contextMenuOffset by remember { mutableStateOf(Offset.Zero) }
    
    var lastAuditionPitch by remember { mutableStateOf<Int?>(null) }

    val gridDivision by arrangementEngine.snapState.gridDivision.collectAsState()
    val gridInterval = arrangementEngine.snapState.getGridIntervalBeats()

    if (activeClipId == null) {
        Box(modifier = modifier.fillMaxSize().background(LoopixTheme.colors.background), contentAlignment = Alignment.Center) {
            Text("No Clip Selected", color = LoopixTheme.colors.textSecondary)
        }
        return
    }

    val currentToolState by androidx.compose.runtime.rememberUpdatedState(currentTool)
    val currentNotesState by androidx.compose.runtime.rememberUpdatedState(notes)
    val currentZoomXState by androidx.compose.runtime.rememberUpdatedState(zoomX)
    val currentOffsetXState by androidx.compose.runtime.rememberUpdatedState(offsetX)
    val currentOffsetYState by androidx.compose.runtime.rememberUpdatedState(offsetY)
    val currentNoteHeightState by androidx.compose.runtime.rememberUpdatedState(noteHeight)

    val isPlaying by arrangementEngine.isPlaying.collectAsState()
    val activeTrackId by arrangementEngine.activeTrackId.collectAsState()
    val project by arrangementEngine.project.collectAsState()
    val timeSignature = project.timeSignature
    val activeTrack = project.tracks.find { it.id == activeTrackId }
    val hasInstrument = activeTrack?.synths?.isNotEmpty() == true
    val isAudioTrack = activeTrack?.type == com.example.arrangement.TrackType.AUDIO

    val perfKeys by com.example.ui.GlobalKeyboardState.perfActiveKeys.collectAsState()
    
    val activeClip = activeTrack?.clips?.find { it.id == activeClipId }
    val localPlayhead = if (activeClip != null) playhead - activeClip.startBeat else 0.0
    val playbackNotes = remember(localPlayhead, notes, isPlaying) {
        if (isPlaying) {
            notes.filter { it.startBeat <= localPlayhead && it.endBeat >= localPlayhead }.map { it.pitch }.toSet()
        } else {
            emptySet()
        }
    }

    val activeKeys = remember(perfKeys, playbackNotes, lastAuditionPitch) {
        val keys = perfKeys.toMutableSet()
        keys.addAll(playbackNotes)
        lastAuditionPitch?.let { keys.add(it) }
        keys
    }

    val followPlayhead by arrangementEngine.timelineState.followPlayhead.collectAsState()
    
    val screenWidth = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    val density = androidx.compose.ui.platform.LocalDensity.current
    val screenWidthPx = with(density) { screenWidth.dp.toPx() } - with(density) { 80.dp.toPx() } // Subtract keyboard width

    LaunchedEffect(localPlayhead, followPlayhead, isPlaying) {
        if (followPlayhead && isPlaying) {
            val playheadPx = (localPlayhead * zoomX).toFloat()
            val visibleStartPx = -offsetX
            val visibleEndPx = visibleStartPx + screenWidthPx
            
            if (playheadPx > visibleEndPx - (screenWidthPx * 0.2f)) {
                offsetX = -(playheadPx - (screenWidthPx * 0.2f))
            } else if (playheadPx < visibleStartPx) {
                offsetX = -(playheadPx - (screenWidthPx * 0.1f))
            }
        }
    }

    var velocityFolded by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize().background(LoopixTheme.colors.surface)) {
        Box(modifier = Modifier.weight(1f)) {
            // Piano Roll Area
            Row(modifier = Modifier.fillMaxSize()) {
                // Piano Keyboard
                Box(modifier = Modifier
                    .width(80.dp)
                    .fillMaxHeight()
                    .clipToBounds()
                    .pointerInput(currentNotesState, activeTrack?.id) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                val activePointers = event.changes.filter { it.pressed }
                                if (activePointers.size == 2) {
                                    val p1 = activePointers[0]
                                    val p2 = activePointers[1]
                                    
                                    val dyPrev = kotlin.math.abs(p1.previousPosition.y - p2.previousPosition.y)
                                    val dyCurr = kotlin.math.abs(p1.position.y - p2.position.y)
                                    val zoomYDelta = if (dyPrev > 10f) dyCurr / dyPrev else 1f
                                    
                                    val centroidY = (p1.position.y + p2.position.y) / 2f
                                    val prevCentroidY = (p1.previousPosition.y + p2.previousPosition.y) / 2f
                                    val panY = centroidY - prevCentroidY

                                    if (zoomYDelta > 0f && zoomYDelta != 1f) {
                                        val oldZoomY = zoomY
                                        zoomY = (zoomY * zoomYDelta).coerceIn(15f, 100f)
                                        val ratioY = zoomY / oldZoomY
                                        offsetY = (offsetY - centroidY) * ratioY + centroidY
                                    }

                                    offsetY += panY

                                    val maxOffsetY = -((127 - 108) * zoomY)
                                    val minOffsetY = size.height - (116 * zoomY)
                                    offsetY = if (offsetY.isNaN()) maxOffsetY else offsetY.coerceIn(minOf(minOffsetY, maxOffsetY), maxOf(minOffsetY, maxOffsetY))
                                    
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                    }
                    .pointerInput(currentNotesState, activeTrack?.id) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                val pitch = 127 - ((offset.y - currentOffsetYState) / currentNoteHeightState).toInt()
                                activeTrack?.mixerChannelBinding?.let { trackId ->
                                    if (trackId != -1 && pitch in 0..127) {
                                        com.example.audio.NativeAudioEngine.noteOn(trackId, pitch, 0.8f)
                                        lastAuditionPitch = pitch
                                    }
                                }
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val pitch = 127 - ((change.position.y - currentOffsetYState) / currentNoteHeightState).toInt()
                                if (pitch != lastAuditionPitch && pitch in 0..127) {
                                    activeTrack?.mixerChannelBinding?.let { trackId ->
                                        if (trackId != -1) {
                                            lastAuditionPitch?.let { com.example.audio.NativeAudioEngine.noteOff(trackId, it) }
                                            com.example.audio.NativeAudioEngine.noteOn(trackId, pitch, 0.8f)
                                            lastAuditionPitch = pitch
                                        }
                                    }
                                }
                            },
                            onDragEnd = {
                                activeTrack?.mixerChannelBinding?.let { trackId ->
                                    if (trackId != -1) {
                                        lastAuditionPitch?.let { com.example.audio.NativeAudioEngine.noteOff(trackId, it) }
                                    }
                                }
                                lastAuditionPitch = null
                            },
                            onDragCancel = {
                                activeTrack?.mixerChannelBinding?.let { trackId ->
                                    if (trackId != -1) {
                                        lastAuditionPitch?.let { com.example.audio.NativeAudioEngine.noteOff(trackId, it) }
                                    }
                                }
                                lastAuditionPitch = null
                            }
                        )
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onPress = { offset ->
                                val pitch = 127 - ((offset.y - currentOffsetYState) / currentNoteHeightState).toInt()
                                activeTrack?.mixerChannelBinding?.let { trackId ->
                                    if (trackId != -1 && pitch in 0..127) {
                                        com.example.audio.NativeAudioEngine.noteOn(trackId, pitch, 0.8f)
                                        lastAuditionPitch = pitch
                                    }
                                }
                                tryAwaitRelease()
                                activeTrack?.mixerChannelBinding?.let { trackId ->
                                    if (trackId != -1) {
                                        lastAuditionPitch?.let { com.example.audio.NativeAudioEngine.noteOff(trackId, it) }
                                    }
                                }
                                lastAuditionPitch = null
                            }
                        )
                    }
                ) {
                    PianoKeyboard(offsetY = offsetY, noteHeight = noteHeight, activeKeys = activeKeys)
                }

            // Note Grid
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clipToBounds()
                    .pointerInput(currentNotesState, activeTrack?.id) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                val activePointers = event.changes.filter { it.pressed }
                                if (activePointers.size == 2) {
                                    val p1 = activePointers[0]
                                    val p2 = activePointers[1]
                                    
                                    val dxPrev = kotlin.math.abs(p1.previousPosition.x - p2.previousPosition.x)
                                    val dxCurr = kotlin.math.abs(p1.position.x - p2.position.x)
                                    val zoomXDelta = if (dxPrev > 10f) dxCurr / dxPrev else 1f
                                    
                                    val dyPrev = kotlin.math.abs(p1.previousPosition.y - p2.previousPosition.y)
                                    val dyCurr = kotlin.math.abs(p1.position.y - p2.position.y)
                                    val zoomYDelta = if (dyPrev > 10f) dyCurr / dyPrev else 1f
                                    
                                    val centroidX = (p1.position.x + p2.position.x) / 2f
                                    val centroidY = (p1.position.y + p2.position.y) / 2f
                                    val prevCentroidX = (p1.previousPosition.x + p2.previousPosition.x) / 2f
                                    val prevCentroidY = (p1.previousPosition.y + p2.previousPosition.y) / 2f
                                    val panX = centroidX - prevCentroidX
                                    val panY = centroidY - prevCentroidY

                                    if (draggingNoteId == null && resizingNoteId == null && selectionRectStart == null) {
                                        if (zoomXDelta > 0f && zoomXDelta != 1f) {
                                            val oldZoomX = zoomX
                                            zoomX = (zoomX * zoomXDelta).coerceIn(20f, 500f)
                                            val ratioX = zoomX / oldZoomX
                                            offsetX = (offsetX - centroidX) * ratioX + centroidX
                                        }
                                        if (zoomYDelta > 0f && zoomYDelta != 1f) {
                                            val oldZoomY = zoomY
                                            zoomY = (zoomY * zoomYDelta).coerceIn(15f, 100f)
                                            val ratioY = zoomY / oldZoomY
                                            offsetY = (offsetY - centroidY) * ratioY + centroidY
                                        }

                                        offsetX += panX
                                        offsetY += panY

                                        val maxNoteEnd = currentNotesState.maxOfOrNull { it.endBeat } ?: 8.0
                                        val contentWidthPx = ((maxNoteEnd + 8.0) * zoomX).toFloat()
                                        val maxScrollX = -((contentWidthPx - size.width).coerceAtLeast(0f))
                                        offsetX = if (offsetX.isNaN()) 0f else offsetX.coerceIn(minOf(maxScrollX, 0f), 0f)
                                        
                                        val maxOffsetY = -((127 - 108) * zoomY)
                                        val minOffsetY = size.height - (116 * zoomY)
                                        offsetY = if (offsetY.isNaN()) maxOffsetY else offsetY.coerceIn(minOf(minOffsetY, maxOffsetY), maxOf(minOffsetY, maxOffsetY))
                                        
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { offset ->
                                val beat = (offset.x - currentOffsetXState) / currentZoomXState
                                val pitch = 127 - ((offset.y - currentOffsetYState) / currentNoteHeightState).toInt()
                                val clickedNote = currentNotesState.reversed().find {
                                    beat >= it.startBeat && beat <= it.endBeat && pitch == it.pitch
                                }

                                if (clickedNote != null) {
                                    pianoRollEngine.deleteNote(clickedNote.id)
                                } else if (pitch in 0..127) {
                                    val startBeat = arrangementEngine.snapState.snap(beat.toDouble(), currentZoomXState)
                                    pianoRollEngine.addNote(pitch, startBeat)
                                    activeTrack?.mixerChannelBinding?.let { trackId ->
                                        if (trackId != -1) {
                                            com.example.audio.NativeAudioEngine.noteOn(trackId, pitch, 0.8f)
                                            CoroutineScope(Dispatchers.Default).launch {
                                                delay(200)
                                                com.example.audio.NativeAudioEngine.noteOff(trackId, pitch) 
                                            }
                                        }
                                    }
                                }
                            },
                            onLongPress = { offset ->
                                contextMenuOffset = offset
                                showContextMenu = true
                            }
                        )
                    }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                val beat = (offset.x - currentOffsetXState) / currentZoomXState
                                val pitch = 127 - ((offset.y - currentOffsetYState) / currentNoteHeightState).toInt()
                                
                                val selectedNotes = currentNotesState.filter { it.isSelected }
                                if (selectedNotes.size > 1) {
                                    val minBeat = selectedNotes.minOf { it.startBeat }
                                    val maxBeat = selectedNotes.maxOf { it.endBeat }
                                    val minPitch = selectedNotes.minOf { it.pitch }
                                    val maxPitch = selectedNotes.maxOf { it.pitch }
                                    
                                    val x1 = (minBeat * currentZoomXState + currentOffsetXState).toFloat()
                                    val x2 = (maxBeat * currentZoomXState + currentOffsetXState).toFloat()
                                    val y1 = (127 - maxPitch) * currentNoteHeightState + currentOffsetYState
                                    val y2 = (127 - minPitch + 1) * currentNoteHeightState + currentOffsetYState
                                    
                                    val distStretch = kotlin.math.hypot(offset.x - x2, offset.y - y1)
                                    if (distStretch < 40f) {
                                        pianoRollEngine.pushUndoState()
                                        stretchingNotes = true
                                        dragOriginalNotes = selectedNotes
                                        dragStartPointerBeat = beat.toDouble()
                                        dragStartAnchorBeat = minBeat
                                        return@detectDragGestures
                                    }
                                    
                                    val distScale = kotlin.math.hypot(offset.x - x2, offset.y - (y1 + y2) / 2f)
                                    if (distScale < 40f) {
                                        pianoRollEngine.pushUndoState()
                                        scalingNotes = true
                                        dragOriginalNotes = selectedNotes
                                        dragStartPointerBeat = beat.toDouble()
                                        return@detectDragGestures
                                    }
                                }

                                val clickedNote = currentNotesState.reversed().find {
                                    beat >= it.startBeat && beat <= it.endBeat && pitch == it.pitch
                                }
                                
                                if (clickedNote != null) {
                                    if (!clickedNote.isSelected) {
                                        pianoRollEngine.toggleSelection(clickedNote.id, clearOthers = true)
                                    }
                                    dragStartPointerBeat = beat.toDouble()
                                    val activeSelection = currentNotesState.filter { it.isSelected || it.id == clickedNote.id }
                                    dragOriginalNotes = activeSelection
                                    
                                    val rightEdgeBeat = clickedNote.endBeat
                                    // Make resize area a bit bigger if zoom is small
                                    val edgeThreshold = 20.0 / currentZoomXState
                                    if (rightEdgeBeat - beat < edgeThreshold) {
                                        pianoRollEngine.pushUndoState()
                                        resizingNoteId = clickedNote.id
                                        isRightEdgeResize = true
                                        dragStartLength = clickedNote.lengthBeats
                                    } else {
                                        pianoRollEngine.pushUndoState()
                                        draggingNoteId = clickedNote.id
                                        dragStartPitch = clickedNote.pitch
                                        dragStartBeat = clickedNote.startBeat
                                    }
                                } else {
                                    // Drag empty area -> Selection
                                    pianoRollEngine.clearSelection()
                                    selectionRectStart = offset
                                    selectionRectEnd = offset
                                }
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                
                                // Auto-scroll while dragging (Top/Bottom/Left/Right edges)
                                val edgePanThreshold = 40f
                                val moveSpeed = 15f
                                if (draggingNoteId != null || resizingNoteId != null || selectionRectStart != null || stretchingNotes || scalingNotes) {
                                    if (change.position.x < edgePanThreshold) offsetX += moveSpeed
                                    if (change.position.x > size.width - edgePanThreshold) offsetX -= moveSpeed
                                    if (change.position.y < edgePanThreshold) offsetY += moveSpeed
                                    if (change.position.y > size.height - edgePanThreshold) offsetY -= moveSpeed
                                    
                                    val maxNoteEnd = currentNotesState.maxOfOrNull { it.endBeat } ?: 8.0
                                    val contentWidthPx = ((maxNoteEnd + 8.0) * zoomX).toFloat()
                                    val maxScrollX = -((contentWidthPx - size.width).coerceAtLeast(0f))
                                    offsetX = offsetX.coerceIn(minOf(maxScrollX, 0f), 0f)
                                    val maxOffsetY = -((127 - 108) * zoomY)
                                    val minOffsetY = size.height - (116 * zoomY)
                                    offsetY = offsetY.coerceIn(minOf(minOffsetY, maxOffsetY), maxOf(minOffsetY, maxOffsetY))
                                }
                                
                                if (stretchingNotes) {
                                    val currentPointerBeat = ((change.position.x - currentOffsetXState) / currentZoomXState).toDouble()
                                    val origMaxBeat = dragOriginalNotes.maxOf { it.endBeat }
                                    val originalSpan = (origMaxBeat - dragStartAnchorBeat).coerceAtLeast(0.01)
                                    val newSpan = (currentPointerBeat - dragStartAnchorBeat).coerceAtLeast(0.01)
                                    val ratio = newSpan / originalSpan
                                    pianoRollEngine.applyNoteGroupTimeStretch(dragOriginalNotes, dragStartAnchorBeat, ratio)
                                } else if (scalingNotes) {
                                    val currentPointerBeat = ((change.position.x - currentOffsetXState) / currentZoomXState).toDouble()
                                    val origMaxBeat = dragOriginalNotes.maxOf { it.endBeat }
                                    val originalSpan = (origMaxBeat - dragOriginalNotes.minOf { it.startBeat }).coerceAtLeast(0.01)
                                    
                                    val deltaBeat = currentPointerBeat - dragStartPointerBeat
                                    // Scale all lengths equally by ratio. Wait, ratio of length?
                                    // Let's use ratio = (originalSpan + deltaBeat) / originalSpan
                                    val ratio = ((originalSpan + deltaBeat) / originalSpan).coerceAtLeast(0.1)
                                    pianoRollEngine.applyNoteGroupLengthScale(dragOriginalNotes, ratio)
                                } else if (draggingNoteId != null) {
                                    val currentPointerBeat = ((change.position.x - currentOffsetXState) / currentZoomXState).toDouble()
                                    val deltaBeat = currentPointerBeat - dragStartPointerBeat
                                    val currentPitch = 127 - ((change.position.y - currentOffsetYState) / currentNoteHeightState).toInt()
                                    val deltaPitch = currentPitch - dragStartPitch
                                    pianoRollEngine.applyNoteGroupUpdate(dragOriginalNotes, beatDelta = deltaBeat, pitchDelta = deltaPitch, zoomX = currentZoomXState)
                                    
                                    activeTrack?.mixerChannelBinding?.let { trackId ->
                                        if (trackId != -1 && currentPitch != lastAuditionPitch && currentPitch in 0..127) {
                                            lastAuditionPitch?.let { com.example.audio.NativeAudioEngine.noteOff(trackId, it) }
                                            com.example.audio.NativeAudioEngine.noteOn(trackId, currentPitch, dragOriginalNotes.firstOrNull()?.velocity ?: 0.8f)
                                            lastAuditionPitch = currentPitch
                                        }
                                    }
                                } else if (resizingNoteId != null) {
                                    val currentPointerBeat = ((change.position.x - currentOffsetXState) / currentZoomXState).toDouble()
                                    val deltaBeat = currentPointerBeat - dragStartPointerBeat
                                    
                                    if (isRightEdgeResize) {
                                        pianoRollEngine.applyNoteGroupUpdate(dragOriginalNotes, beatDelta = 0.0, pitchDelta = 0, resizeRightDelta = deltaBeat, zoomX = currentZoomXState)
                                    }
                                } else if (selectionRectStart != null) {
                                    selectionRectEnd = change.position
                                    
                                    val minX = minOf(selectionRectStart!!.x, selectionRectEnd!!.x)
                                    val maxX = maxOf(selectionRectStart!!.x, selectionRectEnd!!.x)
                                    val minY = minOf(selectionRectStart!!.y, selectionRectEnd!!.y)
                                    val maxY = maxOf(selectionRectStart!!.y, selectionRectEnd!!.y)
                                    
                                    val startB = (minX - currentOffsetXState) / currentZoomXState
                                    val endB = (maxX - currentOffsetXState) / currentZoomXState
                                    val minP = 127 - ((maxY - currentOffsetYState) / currentNoteHeightState).toInt()
                                    val maxP = 127 - ((minY - currentOffsetYState) / currentNoteHeightState).toInt()
                                    
                                    pianoRollEngine.selectNotesInRect(startB.toDouble(), endB.toDouble(), minP, maxP)
                                }
                            },
                            onDragEnd = {
                                activeTrack?.mixerChannelBinding?.let { trackId ->
                                    if (trackId != -1) {
                                        lastAuditionPitch?.let { com.example.audio.NativeAudioEngine.noteOff(trackId, it) }
                                    }
                                }
                                lastAuditionPitch = null
                                draggingNoteId = null
                                resizingNoteId = null
                                selectionRectStart = null
                                selectionRectEnd = null
                                stretchingNotes = false
                                scalingNotes = false
                                pianoRollEngine.commitDrag()
                            },
                            onDragCancel = {
                                activeTrack?.mixerChannelBinding?.let { trackId ->
                                    if (trackId != -1) {
                                        lastAuditionPitch?.let { com.example.audio.NativeAudioEngine.noteOff(trackId, it) }
                                    }
                                }
                                lastAuditionPitch = null
                                draggingNoteId = null
                                resizingNoteId = null
                                selectionRectStart = null
                                selectionRectEnd = null
                                stretchingNotes = false
                                scalingNotes = false
                            }
                        )
                    }
                    .background(LoopixTheme.colors.background)
            ) {
                // Draw Grid
                PianoGrid(zoomX = zoomX, offsetX = offsetX, offsetY = offsetY, noteHeight = noteHeight, activeKeys = activeKeys, timeSignature = timeSignature, gridInterval = gridInterval)

                // Draw Notes
                val activeTrackColor = com.example.ui.theme.LocalTrackAccentColor.current
                Canvas(modifier = Modifier.fillMaxSize()) {
                    clipRect {
                        notes.forEach { note ->
                            val x = (note.startBeat * zoomX + offsetX).toFloat()
                            val y = (127 - note.pitch) * noteHeight + offsetY
                            val w = (note.lengthBeats * zoomX).toFloat()
                            val h = noteHeight

                            val baseColor = activeTrackColor

                            drawRoundRect(
                                color = baseColor.copy(alpha = if (note.isSelected) 0.6f else 1.0f),
                                topLeft = Offset(x, y),
                                size = Size(w, h - 1),
                                cornerRadius = CornerRadius(LoopixTheme.dimensions.borderRadiusSmall.toPx(), LoopixTheme.dimensions.borderRadiusSmall.toPx())
                            )
                            
                            if (note.isSelected) {
                                // Draw Selection Outline
                                drawRoundRect(
                                    color = LoopixTheme.colors.textPrimary,
                                    topLeft = Offset(x, y),
                                    size = Size(w, h - 1),
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f),
                                    cornerRadius = CornerRadius(LoopixTheme.dimensions.borderRadiusSmall.toPx(), LoopixTheme.dimensions.borderRadiusSmall.toPx())
                                )
                                
                                // Draw Resize Handles
                                val handleWidth = minOf(w * 0.2f, 10f)
                                drawRoundRect(
                                    color = LoopixTheme.colors.textPrimary,
                                    topLeft = Offset(x, y),
                                    size = Size(handleWidth, h - 1),
                                    cornerRadius = CornerRadius(LoopixTheme.dimensions.borderRadiusSmall.toPx(), 0f)
                                )
                                drawRoundRect(
                                    color = LoopixTheme.colors.textPrimary,
                                    topLeft = Offset(x + w - handleWidth, y),
                                    size = Size(handleWidth, h - 1),
                                    cornerRadius = CornerRadius(0f, LoopixTheme.dimensions.borderRadiusSmall.toPx())
                                )
                            }
                        }

                        // Playhead
                        val phx = (playhead * zoomX + offsetX).toFloat()
                        drawLine(
                            color = activeTrackColor,
                            start = Offset(phx, 0f),
                            end = Offset(phx, size.height),
                            strokeWidth = 2f
                        )

                        // Selection Rectangle
                        if (selectionRectStart != null && selectionRectEnd != null) {
                            val rect = androidx.compose.ui.geometry.Rect(selectionRectStart!!, selectionRectEnd!!)
                            drawRect(
                                color = activeTrackColor.copy(alpha = 0.2f),
                                topLeft = rect.topLeft,
                                size = rect.size
                            )
                            drawRect(
                                color = activeTrackColor,
                                topLeft = rect.topLeft,
                                size = rect.size,
                                style = androidx.compose.ui.graphics.drawscope.Stroke(1f)
                            )
                        }

                        val selectedNotes = notes.filter { it.isSelected }
                        if (selectedNotes.isNotEmpty()) {
                            val minBeat = selectedNotes.minOf { it.startBeat }
                            val maxBeat = selectedNotes.maxOf { it.endBeat }
                            val minPitch = selectedNotes.minOf { it.pitch }
                            val maxPitch = selectedNotes.maxOf { it.pitch }

                            val x1 = (minBeat * zoomX + offsetX).toFloat()
                            val x2 = (maxBeat * zoomX + offsetX).toFloat()
                            val y1 = (127 - maxPitch) * noteHeight + offsetY
                            val y2 = (127 - minPitch + 1) * noteHeight + offsetY

                            if (selectedNotes.size > 1) {
                                // Draw bounding box
                                drawRect(
                                    color = activeTrackColor.copy(alpha = 0.3f),
                                    topLeft = Offset(x1, y1),
                                    size = Size(x2 - x1, y2 - y1),
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(2f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 10f)))
                                )
                                
                                // Time Stretch Handle (Top-Right)
                                drawCircle(
                                    color = LoopixTheme.colors.brand,
                                    radius = 16f,
                                    center = Offset(x2, y1)
                                )
                                // Length Scale Handle (Right Center)
                                drawCircle(
                                    color = LoopixTheme.colors.active,
                                    radius = 16f,
                                    center = Offset(x2, (y1 + y2) / 2f)
                                )
                            }
                        }
                    }
                }
                
                if (showContextMenu) {
                    androidx.compose.ui.window.Popup(
                        alignment = Alignment.TopStart,
                        offset = androidx.compose.ui.unit.IntOffset(contextMenuOffset.x.toInt(), contextMenuOffset.y.toInt()),
                        onDismissRequest = { showContextMenu = false }
                    ) {
                        MidiContextMenu(
                            onLegato = { pianoRollEngine.applyLegato(); showContextMenu = false },
                            onSetLength = { len -> pianoRollEngine.setLength(len); showContextMenu = false },
                            onSnapToScale = { pianoRollEngine.snapToScale(); showContextMenu = false },
                            onQuantize = { pianoRollEngine.quantizeSelectedNotes(1f); showContextMenu = false },
                            onHumanize = { pianoRollEngine.humanize(); showContextMenu = false },
                            onSplit = { pianoRollEngine.splitSelectedNotes(); showContextMenu = false },
                            onSelectAll = { pianoRollEngine.selectAll(); showContextMenu = false },
                            onTranspose = { amount -> pianoRollEngine.transposeSelected(amount); showContextMenu = false },
                            onCopy = { pianoRollEngine.copy(); showContextMenu = false },
                            onPaste = { pianoRollEngine.paste(); showContextMenu = false },
                            onDuplicate = { pianoRollEngine.duplicate(); showContextMenu = false },
                            onDelete = { pianoRollEngine.deleteSelected(); showContextMenu = false },
                            onUndo = { pianoRollEngine.undo(); showContextMenu = false },
                            onRedo = { pianoRollEngine.redo(); showContextMenu = false },
                        )
                    }
                }
            } // Close Note Grid Box
        } // Close Row
        
        if (!hasInstrument && !isAudioTrack) {
                Box(
                    modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)).pointerInput(Unit) {},
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("No Instrument Loaded", style = MaterialTheme.typography.titleLarge, color = Color.White)
                        Button(onClick = { activeTrack?.let { arrangementEngine.addPlugin(it.id, "NovaSynth", com.example.arrangement.PluginType.SYNTH, 1) } }) {
                            Text("Add Synth")
                        }
                    }
                }
            }
        } // Close Box
        
        // Velocity Editor
        val activeTrackColor = com.example.ui.theme.LocalTrackAccentColor.current
        val velLaneHeight = if (velocityFolded) 24.dp else 80.dp
        Row(modifier = Modifier.fillMaxWidth().height(velLaneHeight).background(LoopixTheme.colors.panelBackground).border(LoopixTheme.dimensions.thinBorder, LoopixTheme.colors.border)) {
            Box(Modifier.width(60.dp).fillMaxHeight().background(LoopixTheme.colors.surfaceHeader).clickable { velocityFolded = !velocityFolded }, contentAlignment = Alignment.Center) {
                Text(if (velocityFolded) "▶ Vel" else "▼ Vel", color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelSmall)
            }
            if (!velocityFolded) {
                Canvas(
                    // ... the canvas for Velocity ...
                    modifier = Modifier
                        .fillMaxSize()
                        .clipToBounds()
                        .pointerInput(currentNotesState) {
                            detectDragGestures(
                                onDragStart = { pianoRollEngine.pushUndoState() },
                                onDragEnd = { pianoRollEngine.commitDrag() },
                                onDrag = { change, _ ->
                                    if(size.height <= 0) return@detectDragGestures
                                    change.consume()
                                    val beat = (change.position.x - currentOffsetXState) / currentZoomXState
                                    val newVel = (1f - (change.position.y / size.height)).coerceIn(0f, 1f)
                                    
                                    val clickedNote = currentNotesState.reversed().find {
                                        beat >= it.startBeat && beat <= it.endBeat
                                    }
                                    
                                    if (clickedNote != null) {
                                        if (clickedNote.isSelected) {
                                            pianoRollEngine.updateSelectedVelocities(newVel)
                                        } else {
                                            pianoRollEngine.updateNote(clickedNote.id, velocity = newVel)
                                        }
                                    }
                                }
                            )
                        }
                        .pointerInput(currentNotesState) {
                            detectTapGestures { offset ->
                                if(size.height <= 0) return@detectTapGestures
                                pianoRollEngine.pushUndoState()
                                val beat = (offset.x - currentOffsetXState) / currentZoomXState
                                val newVel = (1f - (offset.y / size.height)).coerceIn(0f, 1f)
                                
                                val clickedNote = currentNotesState.reversed().find {
                                    beat >= it.startBeat && beat <= it.endBeat
                                }
                                
                                if (clickedNote != null) {
                                    if (clickedNote.isSelected) {
                                        pianoRollEngine.updateSelectedVelocities(newVel)
                                    } else {
                                        pianoRollEngine.updateNote(clickedNote.id, velocity = newVel)
                                    }
                                }
                            }
                        }
                ) {
                    clipRect {
                        // Draw velocity bars
                        notes.forEach { note ->
                            val x = (note.startBeat * zoomX + offsetX).toFloat()
                            val h = note.velocity * size.height
                            val y = size.height - h
                            
                            val color = if (note.isSelected) LoopixTheme.colors.textPrimary else activeTrackColor
                            
                            // Compact Vertical Stem Line
                            drawLine(
                                color = color.copy(alpha = 0.5f),
                                start = Offset(x, size.height),
                                end = Offset(x, y),
                                strokeWidth = 2f
                            )
                            
                            // Compact Velocity Head
                            drawLine(
                                color = color,
                                start = Offset(x - 3f, y),
                                end = Offset(x + 3f, y),
                                strokeWidth = 2f
                            )
                        }
                    }
                }
            }
        }
        
        var panFolded by remember { mutableStateOf(true) }
        val panLaneHeight = if (panFolded) 24.dp else 80.dp
        Row(modifier = Modifier.fillMaxWidth().height(panLaneHeight).background(LoopixTheme.colors.panelBackground).border(LoopixTheme.dimensions.thinBorder, LoopixTheme.colors.border)) {
            Box(Modifier.width(60.dp).fillMaxHeight().background(LoopixTheme.colors.surfaceHeader).clickable { panFolded = !panFolded }, contentAlignment = Alignment.Center) {
                Text(if (panFolded) "▶ Pan" else "▼ Pan", color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelSmall)
            }
            if (!panFolded) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .clipToBounds()
                        .pointerInput(currentNotesState) {
                            detectDragGestures(
                                onDragStart = { pianoRollEngine.pushUndoState() },
                                onDragEnd = { pianoRollEngine.commitDrag() },
                                onDrag = { change, _ ->
                                    if(size.height <= 0) return@detectDragGestures
                                    change.consume()
                                    val beat = (change.position.x - currentOffsetXState) / currentZoomXState
                                    val newPan = (1f - (change.position.y / size.height)).coerceIn(0f, 1f)
                                    
                                    val clickedNote = currentNotesState.reversed().find {
                                        beat >= it.startBeat && beat <= it.endBeat
                                    }
                                    
                                    if (clickedNote != null) {
                                        if (clickedNote.isSelected) {
                                            pianoRollEngine.updateSelectedPan(newPan)
                                        } else {
                                            pianoRollEngine.updateNote(clickedNote.id, pan = newPan)
                                        }
                                    }
                                }
                            )
                        }
                        .pointerInput(currentNotesState) {
                            detectTapGestures { offset ->
                                if(size.height <= 0) return@detectTapGestures
                                pianoRollEngine.pushUndoState()
                                val beat = (offset.x - currentOffsetXState) / currentZoomXState
                                val newPan = (1f - (offset.y / size.height)).coerceIn(0f, 1f)
                                
                                val clickedNote = currentNotesState.reversed().find {
                                    beat >= it.startBeat && beat <= it.endBeat
                                }
                                
                                if (clickedNote != null) {
                                    if (clickedNote.isSelected) {
                                        pianoRollEngine.updateSelectedPan(newPan)
                                    } else {
                                        pianoRollEngine.updateNote(clickedNote.id, pan = newPan)
                                    }
                                }
                            }
                        }
                ) {
                    clipRect {
                        val midY = size.height / 2f
                        drawLine(color = LoopixTheme.colors.borderLight.copy(alpha=0.5f), start = Offset(0f, midY), end = Offset(size.width, midY), strokeWidth = 1f)
                        
                        notes.forEach { note ->
                            val x = (note.startBeat * zoomX + offsetX).toFloat()
                            val h = note.pan * size.height
                            val y = size.height - h
                            
                            val color = if (note.isSelected) LoopixTheme.colors.textPrimary else activeTrackColor
                            
                            drawLine(
                                color = color.copy(alpha = 0.5f),
                                start = Offset(x, midY),
                                end = Offset(x, y),
                                strokeWidth = 2f
                            )
                            
                            drawLine(
                                color = color,
                                start = Offset(x - 3f, y),
                                end = Offset(x + 3f, y),
                                strokeWidth = 2f
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ToolButton(text: String, isSelected: Boolean, onClick: () -> Unit) {
    val activeTrackColor = com.example.ui.theme.LocalTrackAccentColor.current
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (isSelected) activeTrackColor else LoopixTheme.colors.panelBackground,
            contentColor = if (isSelected) Color.Black else LoopixTheme.colors.textPrimary
        ),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(LoopixTheme.dimensions.borderRadiusSmall)
    ) {
        Text(text)
    }
}

@Composable
fun PianoKeyboard(offsetY: Float, noteHeight: Float, activeKeys: Set<Int>) {
    val activeTrackColor = com.example.ui.theme.LocalTrackAccentColor.current
    Canvas(modifier = Modifier.fillMaxSize().background(LoopixTheme.colors.surfaceHeader)) {
        val width = size.width
        val startPitch = 127 - (-offsetY / noteHeight).toInt()
        val endPitch = 127 - ((size.height - offsetY) / noteHeight).toInt()
        
        for (pitch in endPitch..startPitch) {
            if (pitch !in 0..127) continue
            val y = (127 - pitch) * noteHeight + offsetY
            val isBlack = isBlackKey(pitch)
            val isActive = activeKeys.contains(pitch)
            
            val baseColor = if (isBlack) LoopixTheme.colors.panelBackground else LoopixTheme.colors.textPrimary
            
            // Subtle glow for active key
            if (isActive) {
                drawRect(
                    color = activeTrackColor.copy(alpha = 0.4f),
                    topLeft = Offset(0f, y - 2f),
                    size = Size(if (isBlack) width * 0.6f else width, noteHeight + 4f)
                )
            }
            
            val keyColor = if (isActive) activeTrackColor.copy(alpha = 0.6f) else baseColor
            
            drawRect(
                color = keyColor,
                topLeft = Offset(0f, y),
                size = Size(if (isBlack) width * 0.6f else width, noteHeight)
            )
            
            // Labels for C notes
            if (pitch % 12 == 0) {
                drawContext.canvas.nativeCanvas.drawText(
                    "C${(pitch / 12) - 1}",
                    width - 24f,
                    y + noteHeight - 4f,
                    android.graphics.Paint().apply {
                        color = if (isBlack) android.graphics.Color.WHITE else android.graphics.Color.DKGRAY
                        textSize = 10.dp.toPx()
                    }
                )
            }
            
            drawLine(
                color = LoopixTheme.colors.background,
                start = Offset(0f, y + noteHeight),
                end = Offset(width, y + noteHeight),
                strokeWidth = 1f
            )
        }
    }
}

@Composable
fun PianoGrid(zoomX: Float, offsetX: Float, offsetY: Float, noteHeight: Float, activeKeys: Set<Int>, timeSignature: com.example.arrangement.TimeSignature = com.example.arrangement.TimeSignature(4, 4), gridInterval: Double = 0.25) {
    val activeTrackColor = com.example.ui.theme.LocalTrackAccentColor.current
    Canvas(modifier = Modifier.fillMaxSize()) {
        clipRect {
            val width = size.width
            val height = size.height

            // Horizontal lines (pitches)
            val startPitch = 127 - (-offsetY / noteHeight).toInt()
            val endPitch = 127 - ((height - offsetY) / noteHeight).coerceAtLeast(0f).toInt()
            
            for (pitch in endPitch..startPitch) {
                if (pitch !in 0..127) continue
                val y = (127 - pitch) * noteHeight + offsetY
                val isBlack = isBlackKey(pitch)
                val isActive = activeKeys.contains(pitch)
                
                val bgColor = if (isActive) {
                    activeTrackColor.copy(alpha = 0.2f)
                } else if (isBlack) {
                    LoopixTheme.colors.surfaceHeader
                } else {
                    LoopixTheme.colors.background
                }
                
                // Highlight track
                drawRect(
                    color = bgColor,
                    topLeft = Offset(0f, y),
                    size = Size(width, noteHeight)
                )
                
                drawLine(
                    color = LoopixTheme.colors.borderLight.copy(alpha = 0.5f),
                    start = Offset(0f, y + noteHeight),
                    end = Offset(width, y + noteHeight),
                    strokeWidth = 1f
                )
            }

            // Vertical lines (beats)
            val startBeat = (-offsetX / zoomX).coerceAtLeast(0f).toDouble()
            val endBeat = ((width - offsetX) / zoomX).coerceAtLeast(0f).toDouble()
            
            val barBeats = timeSignature.numerator * (4.0 / timeSignature.denominator)

            val safeInterval = gridInterval.coerceAtLeast(0.0625)
            val startGrid = kotlin.math.floor(startBeat / safeInterval).toInt()
            val endGrid = kotlin.math.ceil(endBeat / safeInterval).toInt()
            
            for (i in startGrid..endGrid) {
                val currentBeat = i * safeInterval
                val x = (currentBeat * zoomX).toFloat() + offsetX
                
                // Avoid floating point precision issues
                val isBar = kotlin.math.abs(currentBeat % barBeats) < 0.001
                val isBeat = kotlin.math.abs(currentBeat % (4.0 / timeSignature.denominator)) < 0.001
                
                val color = if (isBar) LoopixTheme.colors.borderLight else if (isBeat) LoopixTheme.colors.border else LoopixTheme.colors.border.copy(alpha = 0.3f)
                
                drawLine(
                    color = color,
                    start = Offset(x, 0f),
                    end = Offset(x, height),
                    strokeWidth = if (isBar) 2f else 1f
                )
            }
        }
    }
}

private fun isBlackKey(pitch: Int): Boolean {
    val noteInOctave = pitch % 12
    return noteInOctave in intArrayOf(1, 3, 6, 8, 10)
}
