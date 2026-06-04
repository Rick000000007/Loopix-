package com.example.midi

import com.example.arrangement.ArrangementEngine
import com.example.arrangement.MidiNote
import com.example.arrangement.TimelineClip
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class PianoRollTool {
    DRAW, SELECT, ERASE
}

class PianoRollEngine(private val arrangementEngine: ArrangementEngine) {
    private val _activeClipId = MutableStateFlow<String?>(null)
    val activeClipId: StateFlow<String?> = _activeClipId.asStateFlow()

    private val _notes = MutableStateFlow<List<MidiNote>>(emptyList())
    val notes: StateFlow<List<MidiNote>> = _notes.asStateFlow()

    private val _currentTool = MutableStateFlow(PianoRollTool.DRAW)
    val currentTool: StateFlow<PianoRollTool> = _currentTool.asStateFlow()

    // Removed local undo stacks
    private var pendingUndoState: List<MidiNote>? = null

    fun pushUndoState() {
        if (pendingUndoState == null) {
            pendingUndoState = _notes.value.map { it.copy() }
        }
    }

    fun executeWithUndo(action: () -> Unit) {
        pushUndoState()
        action()
        commitDrag() // this will push to undoManager and reset pendingUndoState
    }

    fun commitDrag() {
        val oldState = pendingUndoState
        if (oldState != null) {
            val newState = _notes.value.map { it.copy() }
            arrangementEngine.undoManager.execute(com.example.utils.ActionCommand(
                redoAction = { 
                    _notes.value = newState 
                    saveNotesToClip()
                },
                undoAction = { 
                    _notes.value = oldState
                    saveNotesToClip()
                }
            ))
            pendingUndoState = null
        }
        saveNotesToClip()
    }

    fun undo() {
        arrangementEngine.undoManager.undo()
    }

    fun redo() {
        arrangementEngine.undoManager.redo()
    }

    fun openClip(clip: TimelineClip) {
        _activeClipId.value = clip.id
        _notes.value = clip.notes
    }

    fun closeClip() {
        saveNotesToClip()
        _activeClipId.value = null
        _notes.value = emptyList()
    }

    fun setTool(tool: PianoRollTool) {
        _currentTool.value = tool
    }

    private var _lastNoteLength = 0.25

    fun addNote(pitch: Int, startBeat: Double, velocity: Float = 0.8f) {
        executeWithUndo {
            val snappedStart = arrangementEngine.snapState.snap(startBeat)
            val note = MidiNote(pitch = pitch, velocity = velocity, startBeat = snappedStart, lengthBeats = _lastNoteLength)
            _notes.update { it + note }
        }
    }

    fun deleteNote(noteId: String) {
        executeWithUndo {
            _notes.update { notes -> notes.filter { it.id != noteId } }
        }
    }

    fun deleteSelectedNotes() {
        executeWithUndo {
            _notes.update { notes -> notes.filter { !it.isSelected } }
        }
    }

    fun applyNoteGroupUpdate(originalNotes: List<MidiNote>, beatDelta: Double, pitchDelta: Int, resizeRightDelta: Double? = null, resizeLeftDelta: Double? = null, zoomX: Float = 100f) {
        _notes.update { currentNotes ->
            currentNotes.map { note ->
                val orig = originalNotes.find { it.id == note.id }
                if (orig != null) {
                    var newStart = orig.startBeat
                    var newLength = orig.lengthBeats
                    var newPitch = orig.pitch
                    
                    if (resizeRightDelta != null) {
                        newLength = (orig.lengthBeats + resizeRightDelta).coerceAtLeast(0.0625)
                        newLength = arrangementEngine.snapState.snap(orig.startBeat + newLength, zoomX) - orig.startBeat
                        newLength = newLength.coerceAtLeast(0.0625)
                        _lastNoteLength = newLength
                    } else if (resizeLeftDelta != null) {
                        newStart = arrangementEngine.snapState.snap((orig.startBeat + resizeLeftDelta).coerceAtLeast(0.0), zoomX)
                        val originalEnd = orig.startBeat + orig.lengthBeats
                        newLength = (originalEnd - newStart).coerceAtLeast(0.0625)
                        newStart = originalEnd - newLength
                        _lastNoteLength = newLength
                    } else {
                        newStart = arrangementEngine.snapState.snap(orig.startBeat + beatDelta, zoomX).coerceAtLeast(0.0)
                        newPitch = (orig.pitch + pitchDelta).coerceIn(0, 127)
                    }
                    
                    note.copy(
                        pitch = newPitch,
                        startBeat = newStart,
                        lengthBeats = newLength
                    )
                } else {
                    note
                }
            }
        }
        saveNotesToClip()
    }

    fun quantizeSelectedNotes(strength: Float) {
        executeWithUndo {
            val interval = arrangementEngine.snapState.getActiveSnapInterval().coerceAtLeast(0.0625)
            _notes.update { currentNotes ->
                currentNotes.map { note ->
                    if (note.isSelected) {
                        val idealStart = kotlin.math.round(note.startBeat / interval) * interval
                        val newStart = note.startBeat + (idealStart - note.startBeat) * strength
                        note.copy(startBeat = newStart.coerceAtLeast(0.0))
                    } else note
                }
            }
        }
    }

    fun humanizeSelectedNotes(timingAmount: Float, velocityAmount: Float) {
        executeWithUndo {
            val random = java.util.Random()
            _notes.update { currentNotes ->
                currentNotes.map { note ->
                    if (note.isSelected) {
                        val dt = (random.nextFloat() * 2f - 1f) * timingAmount // in beats
                        val dv = (random.nextFloat() * 2f - 1f) * velocityAmount
                        note.copy(
                            startBeat = (note.startBeat + dt).coerceAtLeast(0.0),
                            velocity = (note.velocity + dv).coerceIn(0.1f, 1.0f)
                        )
                    } else note
                }
            }
        }
    }

    fun applySwingToSelectedNotes(swingAmount: Float) {
        executeWithUndo {
            val gridDiv = arrangementEngine.snapState.getActiveSnapInterval()
            _notes.update { currentNotes ->
                currentNotes.map { note ->
                    if (note.isSelected) {
                        // swing usually delays every even grid unit
                        val step = (note.startBeat / gridDiv)
                        val stepOrdinal = kotlin.math.round(step).toInt()
                        // if it is an uneven multiple, e.g. 1st, 3rd, 5th 16th note... Wait, 16th swing means 2nd, 4th, 6th are late.
                        // using 0-index, 1, 3, 5 are delayed.
                        if (stepOrdinal % 2 != 0 && kotlin.math.abs(step - stepOrdinal) < 0.1) {
                            val maxShift = gridDiv / 2f
                            val shift = (swingAmount - 0.5f) * 2f * maxShift
                            note.copy(startBeat = note.startBeat + shift)
                        } else note
                    } else note
                }
            }
        }
    }

    fun legatoSelectedNotes() {
        executeWithUndo {
            _notes.update { currentNotes ->
                val sorted = currentNotes.sortedBy { it.startBeat }
                sorted.mapIndexed { index, note ->
                    if (note.isSelected) {
                        // find next note
                        val nextNote = sorted.subList(index + 1, sorted.size).firstOrNull()
                        if (nextNote != null) {
                            note.copy(lengthBeats = (nextNote.startBeat - note.startBeat).coerceAtLeast(0.0625))
                        } else note
                    } else note
                }
            }
        }
    }
    
    fun splitSelectedNotes(splitBeat: Double? = null) {
        executeWithUndo {
            val currentPlayhead = arrangementEngine.playheadPosition.value
            val activeId = _activeClipId.value
            val proj = arrangementEngine.project.value
            val clipOffset = proj.tracks.flatMap { it.clips }.find { it.id == activeId }?.startBeat ?: 0.0
            val targetBeat = splitBeat ?: (currentPlayhead - clipOffset).coerceAtLeast(0.0)

            _notes.update { currentNotes ->
                val result = mutableListOf<MidiNote>()
                currentNotes.forEach { note ->
                    if (note.isSelected && note.startBeat < targetBeat && (note.startBeat + note.lengthBeats) > targetBeat) {
                        val firstHalf = note.copy(lengthBeats = targetBeat - note.startBeat)
                        val secondHalf = note.copy(
                            id = java.util.UUID.randomUUID().toString(),
                            startBeat = targetBeat,
                            lengthBeats = note.startBeat + note.lengthBeats - targetBeat
                        )
                        result.add(firstHalf)
                        result.add(secondHalf)
                    } else {
                        result.add(note)
                    }
                }
                result
            }
        }
    }

    fun transposeSelectedNotes(semitones: Int) {
        executeWithUndo {
            _notes.update { currentNotes ->
                currentNotes.map { note ->
                    if (note.isSelected) {
                        note.copy(pitch = (note.pitch + semitones).coerceIn(0, 127))
                    } else note
                }
            }
        }
    }

    fun updateNote(noteId: String, pitch: Int? = null, startBeat: Double? = null, lengthBeats: Double? = null, velocity: Float? = null, pan: Float? = null) {
        _notes.update { currentNotes ->
            currentNotes.map { note ->
                if (note.id == noteId) {
                    val newStart = startBeat?.let { snap(it) } ?: note.startBeat
                    val newLength = lengthBeats?.let {
                        val end = snap(newStart + it)
                        val length = (end - newStart).coerceAtLeast(arrangementEngine.snapState.getActiveSnapInterval().coerceAtLeast(0.0625))
                        _lastNoteLength = length
                        length
                    } ?: note.lengthBeats
                    note.copy(
                        pitch = pitch ?: note.pitch,
                        startBeat = newStart,
                        lengthBeats = newLength,
                        velocity = velocity ?: note.velocity,
                        pan = pan ?: note.pan
                    )
                } else note
            }
        }
        saveNotesToClip()
    }

    fun updateSelectedVelocities(velocity: Float) {
        executeWithUndo {
            _notes.update { notes ->
                notes.map { note ->
                    if (note.isSelected) note.copy(velocity = velocity) else note
                }
            }
        }
    }
    
    fun updateSelectedPan(pan: Float) {
        executeWithUndo {
            _notes.update { notes ->
                notes.map { note ->
                    if (note.isSelected) note.copy(pan = pan) else note
                }
            }
        }
    }

    fun toggleSelection(noteId: String, clearOthers: Boolean = false) {
        _notes.update { notes ->
            notes.map { note ->
                if (note.id == noteId) {
                    note.copy(isSelected = !note.isSelected)
                } else if (clearOthers) {
                    note.copy(isSelected = false)
                } else {
                    note
                }
            }
        }
    }

    fun clearSelection() {
        _notes.update { notes -> notes.map { it.copy(isSelected = false) } }
    }

    fun applyLegato() {
        executeWithUndo {
            _notes.update { currentNotes ->
                val sorted = currentNotes.sortedBy { it.startBeat }
                sorted.mapIndexed { idx, note ->
                    val nextStart = sorted.getOrNull(idx + 1)?.startBeat
                    if (nextStart != null && nextStart > note.startBeat) {
                        note.copy(lengthBeats = nextStart - note.startBeat)
                    } else note
                }
            }
        }
    }

    fun setLength(lengthBeats: Double) {
        executeWithUndo {
            _notes.update { currentNotes ->
                currentNotes.map { note ->
                    if (note.isSelected) note.copy(lengthBeats = lengthBeats) else note
                }
            }
        }
    }

    fun snapToScale() { /* Implement Scale Snapping logic */ }
    fun humanize() {
        humanizeSelectedNotes(0.05f, 0.1f)
    }
    fun doubleUp() {
        executeWithUndo {
            val selected = _notes.value.filter { it.isSelected }
            val notesToDouble = if (selected.isNotEmpty()) selected else _notes.value
            if (notesToDouble.isNotEmpty()) {
                val maxBeat = notesToDouble.maxOf { it.startBeat + it.lengthBeats }
                val minBeat = notesToDouble.minOf { it.startBeat }
                val length = maxBeat - minBeat
                val newNotes = notesToDouble.map {
                    it.copy(id = java.util.UUID.randomUUID().toString(), startBeat = it.startBeat + length)
                }
                _notes.update { current -> current + newNotes }
            }
        }
    }
    fun doubleDown() {
        executeWithUndo {
            // Find notes that are in the second half of the sequence and delete them
            val maxBeat = _notes.value.maxOfOrNull { it.startBeat + it.lengthBeats } ?: return@executeWithUndo
            val minBeat = _notes.value.minOfOrNull { it.startBeat } ?: return@executeWithUndo
            val midBeat = minBeat + (maxBeat - minBeat) / 2.0
            _notes.update { current -> current.filter { it.startBeat < midBeat } }
        }
    }
    fun toggleSlide() { /* Toggle slide */ }
    fun selectAll() {
        _notes.update { notes -> notes.map { it.copy(isSelected = true) } }
    }
    
    fun transposeSelected(amount: Int) {
        executeWithUndo {
            _notes.update { notes ->
                notes.map { if (it.isSelected) it.copy(pitch = (it.pitch + amount).coerceIn(0, 127)) else it }
            }
        }
    }
    
    private var clipboard = listOf<MidiNote>()
    
    fun copy() {
        clipboard = _notes.value.filter { it.isSelected }
    }
    
    fun paste() {
        if (clipboard.isNotEmpty()) {
            executeWithUndo {
                val currentPlayhead = arrangementEngine.playheadPosition.value
                val activeId = _activeClipId.value
                val proj = arrangementEngine.project.value
                val clipOffset = proj.tracks.flatMap { it.clips }.find { it.id == activeId }?.startBeat ?: 0.0
                val pasteBeat = (currentPlayhead - clipOffset).coerceAtLeast(0.0)

                // Find earliest beat in clipboard to offset
                val minBeat = clipboard.minOf { it.startBeat }
                val deltaBeat = pasteBeat - minBeat
                
                val shiftedNotes = clipboard.map { it.copy(id = java.util.UUID.randomUUID().toString(), startBeat = it.startBeat + deltaBeat, isSelected = true) }
                
                // clear current selection
                _notes.update { current ->
                    current.map { it.copy(isSelected = false) } + shiftedNotes
                }
            }
        }
    }
    
    fun duplicate() {
        val selected = _notes.value.filter { it.isSelected }
        if (selected.isNotEmpty()) {
            executeWithUndo {
                val maxBeat = selected.maxOf { it.startBeat + it.lengthBeats }
                val minBeat = selected.minOf { it.startBeat }
                val length = maxBeat - minBeat
                
                val newNotes = selected.map {
                    it.copy(id = java.util.UUID.randomUUID().toString(), startBeat = it.startBeat + length, isSelected = true)
                }
                _notes.update { current ->
                    current.map { it.copy(isSelected = false) } + newNotes
                }
            }
        }
    }
    
    fun deleteSelected() { deleteSelectedNotes() }

    fun applyNoteGroupLengthScale(originalNotes: List<MidiNote>, lengthRatio: Double, snapToGrid: Boolean = false) {
        val interval = arrangementEngine.snapState.getActiveSnapInterval()
        _notes.update { currentNotes ->
            currentNotes.map { note ->
                val orig = originalNotes.find { it.id == note.id }
                if (orig != null && orig.isSelected) {
                    var newLength = (orig.lengthBeats * lengthRatio).coerceAtLeast(0.01)
                    if (snapToGrid) {
                        newLength = arrangementEngine.snapState.snap(orig.startBeat + newLength, 100f) - orig.startBeat
                    }
                    note.copy(lengthBeats = newLength.coerceAtLeast(0.01))
                } else note
            }
        }
    }

    fun applyNoteGroupTimeStretch(originalNotes: List<MidiNote>, anchorBeat: Double, stretchRatio: Double, snapToGrid: Boolean = false) {
        val interval = arrangementEngine.snapState.getActiveSnapInterval()
        _notes.update { currentNotes ->
            currentNotes.map { note ->
                val orig = originalNotes.find { it.id == note.id }
                if (orig != null && orig.isSelected) {
                    var newStart = anchorBeat + (orig.startBeat - anchorBeat) * stretchRatio
                    var newLength = (orig.lengthBeats * stretchRatio).coerceAtLeast(0.01)
                    if (snapToGrid) {
                        newStart = arrangementEngine.snapState.snap(newStart, 100f)
                        newLength = arrangementEngine.snapState.snap(newStart + newLength, 100f) - newStart
                    }
                    note.copy(startBeat = newStart.coerceAtLeast(0.0), lengthBeats = newLength.coerceAtLeast(0.01))
                } else note
            }
        }
    }
    fun selectNotesInRect(startBeat: Double, endBeat: Double, minPitch: Int, maxPitch: Int) {
        val sBeat = minOf(startBeat, endBeat)
        val eBeat = maxOf(startBeat, endBeat)
        val pMin = minOf(minPitch, maxPitch)
        val pMax = maxOf(minPitch, maxPitch)
        
        _notes.update { notes ->
            notes.map { note ->
                val inRect = note.startBeat <= eBeat && note.endBeat >= sBeat &&
                             note.pitch >= pMin && note.pitch <= pMax
                note.copy(isSelected = inRect)
            }
        }
    }

    private fun snap(beat: Double): Double {
        return arrangementEngine.snapState.snap(beat)
    }

    private fun saveNotesToClip() {
        val activeId = _activeClipId.value ?: return
        val currentNotes = _notes.value
        
        arrangementEngine.updateClipNotes(activeId, currentNotes)
    }
}
