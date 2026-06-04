package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.audio.NativeAudioEngine
import com.example.ui.theme.LoopixTheme

@Composable
fun FullscreenKeyboardPanel(modifier: Modifier = Modifier, trackId: Int = 1, arrangementEngine: com.example.arrangement.ArrangementEngine? = null) {
    // Zoom and Pan states
    var octavesVisible by remember { mutableFloatStateOf(2f) } // 1..6
    var startWhiteKey by remember { mutableFloatStateOf(28f) } // Start at C4 (4 octaves * 7 white keys)
    
    // Slider interaction states
    var sliderDragAccum by remember { mutableFloatStateOf(0f) }
    var isDraggingSlider by remember { mutableStateOf(false) }

    var pitchBend by remember { mutableStateOf(0f) } // -1f to +1f
    var modWheel by remember { mutableStateOf(0f) }  // 0f to 1f

    // Track active performance touch notes to highlight keys
    val activePressedNotes = remember { mutableStateMapOf<Int, Float>() } // MidiNote -> Velocity

    // Observe arrangement engine for playback notes
    val isPlaying = arrangementEngine?.isPlaying?.collectAsState()?.value ?: false
    val playhead = arrangementEngine?.playheadPosition?.collectAsState()?.value ?: 0.0
    val activeTrackId = arrangementEngine?.activeTrackId?.collectAsState()?.value
    val project = arrangementEngine?.project?.collectAsState()?.value
    
    val playbackNotes = remember(isPlaying, playhead, activeTrackId, project) {
        if (!isPlaying || project == null || activeTrackId == null) return@remember emptySet<Int>()
        
        val activeTrack = project.tracks.find { it.id == activeTrackId } ?: return@remember emptySet<Int>()
        val notes = mutableSetOf<Int>()
        for (clip in activeTrack.clips) {
            val localPlayhead = playhead - clip.startBeat
            val clipDuration = clip.endBeat - clip.startBeat
            if (localPlayhead >= 0 && localPlayhead <= clipDuration) {
                // Find notes playing
                for (note in clip.notes) {
                    if (note.startBeat <= localPlayhead && note.endBeat >= localPlayhead) {
                        notes.add(note.pitch)
                    }
                }
            }
        }
        notes
    }

    LaunchedEffect(pitchBend) {
        NativeAudioEngine.setSynthGlideTime(trackId, pitchBend) 
    }
    LaunchedEffect(modWheel) {
        NativeAudioEngine.setSynthLfoDepth(trackId, modWheel)
    }

    val activeAccent = com.example.ui.theme.LocalTrackAccentColor.current

    Row(
        modifier = modifier
            .fillMaxSize()
            .background(LoopixTheme.colors.background)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // --- COLUMN 1: CONTROLS & STRIPS ---
        Column(
            modifier = Modifier
                .width(130.dp)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Spacer to replace Octave Buttons, pushing strips down. Or we can make strips take full height.
            // Let's just make strips take full height.
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Pitch Bend Strip
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(LoopixTheme.colors.surfaceHeader, RoundedCornerShape(8.dp))
                        .border(1.dp, LoopixTheme.colors.border, RoundedCornerShape(8.dp))
                        .clipToBounds()
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    val localY = offset.y.coerceIn(0f, size.height.toFloat())
                                    pitchBend = (1f - (localY / size.height) * 2f).coerceIn(-1f, 1f)
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val localY = change.position.y.coerceIn(0f, size.height.toFloat())
                                    pitchBend = (1f - (localY / size.height) * 2f).coerceIn(-1f, 1f)
                                },
                                onDragEnd = { pitchBend = 0f },
                                onDragCancel = { pitchBend = 0f }
                            )
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val pbY = size.height * (1f - (pitchBend + 1f) / 2f)
                        drawRect(
                            color = activeAccent.copy(alpha = 0.25f),
                            topLeft = Offset(0f, size.height / 2f),
                            size = Size(size.width, pbY - size.height / 2f)
                        )
                        drawLine(
                            color = activeAccent,
                            start = Offset(0f, pbY),
                            end = Offset(size.width, pbY),
                            strokeWidth = 3f
                        )
                        drawLine(
                            color = LoopixTheme.colors.border.copy(alpha = 0.6f),
                            start = Offset(0f, size.height / 2f),
                            end = Offset(size.width, size.height / 2f),
                            strokeWidth = 1f
                        )
                    }
                    Text(
                        text = "PITCH",
                        color = LoopixTheme.colors.textSecondary.copy(alpha = 0.6f),
                        style = LoopixTheme.typography.labelSmall,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)
                    )
                }

                // Modulation Wheel Strip
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(LoopixTheme.colors.surfaceHeader, RoundedCornerShape(8.dp))
                        .border(1.dp, LoopixTheme.colors.border, RoundedCornerShape(8.dp))
                        .clipToBounds()
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    val localY = offset.y.coerceIn(0f, size.height.toFloat())
                                    modWheel = (1f - (localY / size.height)).coerceIn(0f, 1f)
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val localY = change.position.y.coerceIn(0f, size.height.toFloat())
                                    modWheel = (1f - (localY / size.height)).coerceIn(0f, 1f)
                                }
                            )
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val modY = size.height * (1f - modWheel)
                        drawRect(
                            color = activeAccent.copy(alpha = 0.25f),
                            topLeft = Offset(0f, modY),
                            size = Size(size.width, size.height - modY)
                        )
                        drawLine(
                            color = activeAccent,
                            start = Offset(0f, modY),
                            end = Offset(size.width, modY),
                            strokeWidth = 3f
                        )
                    }
                    Text(
                        text = "MOD",
                        color = LoopixTheme.colors.textSecondary.copy(alpha = 0.6f),
                        style = LoopixTheme.typography.labelSmall,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)
                    )
                }
            }
        }

        // --- COLUMN 2: NAV SLIDER & MULTITOUCH PIANO GRID ---
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Horizontal Navigation Slider
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(LoopixTheme.colors.surfaceHeader, RoundedCornerShape(8.dp))
                    .border(1.dp, LoopixTheme.colors.border, RoundedCornerShape(8.dp))
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            if (zoom != 1f) {
                                val zoomFactor = 1f / zoom
                                octavesVisible = (octavesVisible * zoomFactor).coerceIn(1f, 6f)
                            }
                            if (pan.x != 0f) {
                                isDraggingSlider = true
                                sliderDragAccum += pan.x
                                // Moving right means lower octaves (shifting view left)
                                // Standard touch: pan right moves view left.
                                val noteDelta = -(pan.x / size.width.toFloat()) * (octavesVisible * 7f)
                                startWhiteKey = (startWhiteKey + noteDelta).coerceIn(0f, 56f - octavesVisible * 7f)
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                if (event.changes.all { !it.pressed }) {
                                    isDraggingSlider = false
                                    sliderDragAccum = 0f
                                }
                            }
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val centerY = size.height / 2f
                    // Draw line
                    drawLine(
                        color = LoopixTheme.colors.borderLight,
                        start = Offset(30f, centerY),
                        end = Offset(size.width - 30f, centerY),
                        strokeWidth = 2f
                    )
                    
                    // Draw Handle
                    val handleBaseX = size.width / 2f
                    // Add spring visual feel - only offsets handle, not underlying keys
                    val visualHandleX = if (isDraggingSlider) {
                        (handleBaseX + sliderDragAccum).coerceIn(40f, size.width - 40f)
                    } else {
                        handleBaseX
                    }
                    drawCircle(
                        color = activeAccent,
                        radius = 8.dp.toPx(),
                        center = Offset(visualHandleX, centerY)
                    )
                    
                    // Draw Text Labels
                    val textPaint = android.graphics.Paint().apply {
                        color = android.graphics.Color.LTGRAY
                        textSize = 10.dp.toPx()
                        textAlign = android.graphics.Paint.Align.LEFT
                    }
                    drawContext.canvas.nativeCanvas.drawText("← Lower Octaves", 24f, centerY - 12f, textPaint)
                    
                    textPaint.textAlign = android.graphics.Paint.Align.RIGHT
                    drawContext.canvas.nativeCanvas.drawText("Higher Octaves →", size.width - 24f, centerY - 12f, textPaint)
                }
            }

            // Piano Grid
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(LoopixTheme.colors.background, RoundedCornerShape(8.dp))
                    .border(1.dp, LoopixTheme.colors.border, RoundedCornerShape(8.dp))
                    .clipToBounds()
                    .pointerInput(startWhiteKey, octavesVisible) { // re-bind when view scales so keys update properly
                        awaitPointerEventScope {
                            val activePointerNotes = HashMap<PointerId, Int>()

                            while (true) {
                                val event = awaitPointerEvent()
                                val changes = event.changes
                                val canvasW = size.width.toFloat()
                                val canvasH = size.height.toFloat()

                                if (canvasW <= 0f || canvasH <= 0f) continue

                                val currentPointers = changes.filter { it.pressed }
                                val targetPointerNotes = HashMap<PointerId, Pair<Int, Float>>()
                                
                                val visibleWhiteKeys = octavesVisible * 7f
                                val whiteKeyWidth = canvasW / visibleWhiteKeys

                                for (change in currentPointers) {
                                    val x = change.position.x
                                    val y = change.position.y

                                    val vScale = (0.25f + 0.75f * (y / canvasH)).coerceIn(0.1f, 1.0f)
                                    val relativeX = x + (startWhiteKey * whiteKeyWidth)
                                    val hitWhiteInt = kotlin.math.floor(relativeX / whiteKeyWidth).toInt().coerceIn(0, 55)

                                    var resolvedNote = -1

                                    if (y < canvasH * 0.6f) {
                                        // Check black key to right
                                        val noteInOctRight = hitWhiteInt % 7
                                        val rightHasBlack = noteInOctRight != 2 && noteInOctRight != 6
                                        if (rightHasBlack) {
                                            val rightBlackLeft = (hitWhiteInt + 1) * whiteKeyWidth - (whiteKeyWidth * 0.55f / 2f)
                                            val rightBlackRight = rightBlackLeft + (whiteKeyWidth * 0.55f)
                                            if (relativeX in rightBlackLeft..rightBlackRight) {
                                                val oct = hitWhiteInt / 7
                                                resolvedNote = 12 + oct * 12 + intArrayOf(0, 2, 4, 5, 7, 9, 11)[noteInOctRight] + 1
                                            }
                                        }
                                        
                                        // Check black key to left
                                        if (resolvedNote == -1) {
                                            val noteInOctLeft = (hitWhiteInt - 1) % 7
                                            val leftHasBlack = hitWhiteInt > 0 && noteInOctLeft != 2 && noteInOctLeft != 6
                                            if (leftHasBlack) {
                                                val leftBlackLeft = hitWhiteInt * whiteKeyWidth - (whiteKeyWidth * 0.55f / 2f)
                                                val leftBlackRight = leftBlackLeft + (whiteKeyWidth * 0.55f)
                                                if (relativeX in leftBlackLeft..leftBlackRight) {
                                                    val oct = (hitWhiteInt - 1) / 7
                                                    resolvedNote = 12 + oct * 12 + intArrayOf(0, 2, 4, 5, 7, 9, 11)[noteInOctLeft] + 1
                                                }
                                            }
                                        }
                                    }

                                    if (resolvedNote == -1) {
                                        val oct = hitWhiteInt / 7
                                        val noteInOct = hitWhiteInt % 7
                                        resolvedNote = 12 + oct * 12 + intArrayOf(0, 2, 4, 5, 7, 9, 11)[noteInOct]
                                    }

                                    targetPointerNotes[change.id] = Pair(resolvedNote, vScale)
                                }

                                val iter = activePointerNotes.entries.iterator()
                                while (iter.hasNext()) {
                                    val entry = iter.next()
                                    val pointerId = entry.key
                                    val note = entry.value

                                    val currentTarget = targetPointerNotes[pointerId]
                                    if (currentTarget == null || currentTarget.first != note) {
                                        iter.remove()
                                        
                                        // Only trigger note off if no other pointer is pressing this note
                                        if (activePointerNotes.values.none { it == note } && targetPointerNotes.values.none { it.first == note }) {
                                            NativeAudioEngine.noteOff(trackId, note)
                                            activePressedNotes.remove(note)
                                            com.example.ui.GlobalKeyboardState.setPerfKey(note, false)
                                        }
                                    }
                                }

                                for ((pointerId, target) in targetPointerNotes) {
                                    val targetNote = target.first
                                    val targetVel = target.second
                                    val activeNote = activePointerNotes[pointerId]

                                    if (activeNote != targetNote) {
                                        // Only trigger note on if no other active pointer is already holding this note
                                        if (activePointerNotes.values.none { it == targetNote }) {
                                            NativeAudioEngine.noteOn(trackId, targetNote, targetVel)
                                            activePressedNotes[targetNote] = targetVel
                                            com.example.ui.GlobalKeyboardState.setPerfKey(targetNote, true)
                                        }
                                        activePointerNotes[pointerId] = targetNote
                                    }
                                }

                                changes.forEach { it.consume() }
                            }
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    
                    val visibleWhiteKeys = octavesVisible * 7f
                    val whiteKeyWidth = w / visibleWhiteKeys
                    
                    val startWhiteInt = kotlin.math.floor(startWhiteKey).toInt()
                    val endWhiteInt = kotlin.math.ceil(startWhiteKey + visibleWhiteKeys).toInt().coerceAtMost(56)
                    val startOffsetX = -(startWhiteKey - startWhiteInt) * whiteKeyWidth

                    // Draw White Keys
                    for (i in startWhiteInt..endWhiteInt) {
                        val octave = i / 7
                        val noteInOct = i % 7
                        val midiNote = 12 + octave * 12 + intArrayOf(0, 2, 4, 5, 7, 9, 11)[noteInOct]
                        
                        val isPressed = activePressedNotes.containsKey(midiNote) || playbackNotes.contains(midiNote)
                        val keyLeft = startOffsetX + (i - startWhiteInt) * whiteKeyWidth

                        val keyColor = if (isPressed) {
                            activeAccent.copy(alpha = 0.85f)
                        } else {
                            Color.White
                        }

                        drawRoundRect(
                            color = keyColor,
                            topLeft = Offset(keyLeft + 1f, 1f),
                            size = Size(whiteKeyWidth - 2f, h - 2f),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )

                        // Label C notes
                        if (noteInOct == 0) {
                            drawContext.canvas.nativeCanvas.drawText(
                                "C$octave",
                                keyLeft + 8f,
                                h - 12f,
                                android.graphics.Paint().apply {
                                    color = if (isPressed) android.graphics.Color.BLACK else android.graphics.Color.DKGRAY
                                    textSize = 10.dp.toPx()
                                    isFakeBoldText = true
                                }
                            )
                        }
                    }

                    // Draw Black Keys
                    for (i in startWhiteInt..endWhiteInt) {
                        val octave = i / 7
                        val noteInOct = i % 7
                        val hasBlackKey = noteInOct != 2 && noteInOct != 6
                        
                        if (hasBlackKey) {
                            val midiNote = 12 + octave * 12 + intArrayOf(0, 2, 4, 5, 7, 9, 11)[noteInOct] + 1
                            val isPressed = activePressedNotes.containsKey(midiNote) || playbackNotes.contains(midiNote)
                            
                            val keyLeft = startOffsetX + (i - startWhiteInt) * whiteKeyWidth
                            val blackW = whiteKeyWidth * 0.55f
                            val blackLeft = keyLeft + whiteKeyWidth - (blackW / 2f)
                            val blackH = h * 0.6f

                            val bColor = if (isPressed) {
                                activeAccent
                            } else {
                                Color(0xFF2C2E2A)
                            }

                            drawRoundRect(
                                color = bColor,
                                topLeft = Offset(blackLeft, 1f),
                                size = Size(blackW, blackH),
                                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                            )
                        }
                    }
                }
            }
        }
    }
}
