package com.example.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.example.midi.PianoRollEngine
import com.example.midi.PianoRollTool
import com.example.arrangement.MidiNote

class PianoRollInteractionEngine(val engine: PianoRollEngine) {
    val zoomX = mutableStateOf(100f)
    val zoomY = mutableStateOf(28f)
    val offsetX = mutableStateOf(0f)
    val offsetY = mutableStateOf(-3000f)
    
    val draggingNoteId = mutableStateOf<String?>(null)
    val resizingNoteId = mutableStateOf<String?>(null)
    val isRightEdgeResize = mutableStateOf(true)
    val dragStartPitch = mutableStateOf(0)
    val dragStartBeat = mutableStateOf(0.0)
    val dragStartPointerBeat = mutableStateOf(0.0)
    val dragOriginalNotes = mutableStateOf<List<MidiNote>>(emptyList())
    
    val selectionRectStart = mutableStateOf<Offset?>(null)
    val selectionRectEnd = mutableStateOf<Offset?>(null)
    
    var lastAuditionPitch = mutableStateOf<Int?>(null)

    fun handlePanZoom(centroid: Offset, pan: Offset, zoom: Float, viewportHeight: Float) {
        val oldZoomX = zoomX.value
        val oldZoomY = zoomY.value
        
        if (!zoom.isNaN() && zoom > 0f) {
            zoomX.value = (zoomX.value * zoom).coerceIn(20f, 500f)
            zoomY.value = (zoomY.value * zoom).coerceIn(12f, 80f)
        }
        
        if (!pan.x.isNaN() && !pan.y.isNaN() && !centroid.x.isNaN() && !centroid.y.isNaN()) {
            offsetX.value = (offsetX.value - centroid.x) * (zoomX.value / oldZoomX) + centroid.x + pan.x
            offsetX.value = if (offsetX.value.isNaN()) 0f else offsetX.value.coerceAtMost(0f)
            
            offsetY.value = (offsetY.value - centroid.y) * (zoomY.value / oldZoomY) + centroid.y + pan.y
            val maxScrollY = -127.0f * zoomY.value + viewportHeight
            offsetY.value = if (offsetY.value.isNaN()) 0f else offsetY.value.coerceIn(minOf(maxScrollY, 0f), 0f)
        }
    }

    fun beatForX(x: Float): Double = ((x - offsetX.value) / zoomX.value).coerceAtLeast(0f).toDouble()
    fun pitchForY(y: Float): Int = (127 - ((y - offsetY.value) / zoomY.value)).toInt().coerceIn(0, 127)

    fun handleDragStart(offset: Offset, currentNotes: List<MidiNote>, currentTool: PianoRollTool) {
        val beat = beatForX(offset.x)
        val pitch = pitchForY(offset.y)

        if (currentTool == PianoRollTool.SELECT) {
            val clickedNote = currentNotes.reversed().find { beat >= it.startBeat && beat <= it.endBeat && pitch == it.pitch }
            if (clickedNote != null) {
                dragStartPointerBeat.value = beat
                if (!clickedNote.isSelected) {
                    engine.toggleSelection(clickedNote.id, clearOthers = true)
                }
                dragOriginalNotes.value = currentNotes.filter { it.isSelected || it.id == clickedNote.id }

                val rightEdgeBeat = clickedNote.endBeat
                val leftEdgeBeat = clickedNote.startBeat
                if (rightEdgeBeat - beat < 0.2) {
                    resizingNoteId.value = clickedNote.id
                    isRightEdgeResize.value = true
                } else if (beat - leftEdgeBeat < 0.2) {
                    resizingNoteId.value = clickedNote.id
                    isRightEdgeResize.value = false
                } else {
                    draggingNoteId.value = clickedNote.id
                    dragStartPitch.value = clickedNote.pitch
                    dragStartBeat.value = clickedNote.startBeat
                }
            } else {
                selectionRectStart.value = offset
                selectionRectEnd.value = offset
            }
        }
    }

    fun handleDrag(changePosition: Offset, trackId: Int?, onAuditionNote: (Int, Float) -> Unit, stopAudition: (Int) -> Unit) {
        if (draggingNoteId.value != null) {
            val deltaBeat = beatForX(changePosition.x) - dragStartPointerBeat.value
            val currentPitch = pitchForY(changePosition.y)
            val deltaPitch = currentPitch - dragStartPitch.value
            engine.applyNoteGroupUpdate(dragOriginalNotes.value, beatDelta = deltaBeat, pitchDelta = deltaPitch)
            
            if (trackId != null && trackId != -1 && currentPitch != lastAuditionPitch.value && currentPitch in 0..127) {
                lastAuditionPitch.value?.let { stopAudition(it) }
                onAuditionNote(currentPitch, dragOriginalNotes.value.firstOrNull()?.velocity ?: 0.8f)
                lastAuditionPitch.value = currentPitch
            }
        } else if (resizingNoteId.value != null) {
            val deltaBeat = beatForX(changePosition.x) - dragStartPointerBeat.value
            if (isRightEdgeResize.value) {
                engine.applyNoteGroupUpdate(dragOriginalNotes.value, beatDelta = 0.0, pitchDelta = 0, resizeRightDelta = deltaBeat)
            } else {
                engine.applyNoteGroupUpdate(dragOriginalNotes.value, beatDelta = 0.0, pitchDelta = 0, resizeLeftDelta = deltaBeat)
            }
        } else if (selectionRectStart.value != null) {
            selectionRectEnd.value = changePosition

            val rect = Rect(selectionRectStart.value!!, selectionRectEnd.value!!)
            val startB = beatForX(rect.left)
            val endB = beatForX(rect.right)
            val minP = pitchForY(rect.bottom)
            val maxP = pitchForY(rect.top)

            engine.selectNotesInRect(startB, endB, minP, maxP)
        }
    }

    fun handleDragEnd(trackId: Int?, stopAudition: (Int) -> Unit) {
        if (trackId != null && trackId != -1) {
            lastAuditionPitch.value?.let { stopAudition(it) }
        }
        lastAuditionPitch.value = null
        draggingNoteId.value = null
        resizingNoteId.value = null
        selectionRectStart.value = null
        selectionRectEnd.value = null
    }
}
