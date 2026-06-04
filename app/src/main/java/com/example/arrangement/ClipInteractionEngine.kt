package com.example.arrangement

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class ClipInteractionEngine(private val arrangementEngine: ArrangementEngine) {

    private val _selectedClipIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedClipIds: StateFlow<Set<String>> = _selectedClipIds.asStateFlow()

    fun selectClip(clipId: String?) {
        if (clipId == null) {
            _selectedClipIds.value = emptySet()
        } else {
            _selectedClipIds.value = setOf(clipId)
        }
    }
    
    fun toggleClipSelection(clipId: String) {
        val current = _selectedClipIds.value.toMutableSet()
        if (current.contains(clipId)) {
            current.remove(clipId)
        } else {
            current.add(clipId)
        }
        _selectedClipIds.value = current
    }

    fun selectClips(clipIds: Set<String>) {
        _selectedClipIds.value = clipIds
    }

    // Creates an empty clip at a specified position based on the channel type
    fun createClipAt(trackId: String, startBeat: Double, durationBeats: Double = 4.0) {
        arrangementEngine.addClip(trackId, startBeat, durationBeats)
    }

    fun moveClip(clipId: String, newStartBeat: Double) {
        val proj = arrangementEngine.project.value
        val (trackId, clip) = findClipAndTrackInfo(proj, clipId) ?: return
        
        val duration = clip.endBeat - clip.startBeat
        updateClip(trackId, clipId) {
            it.copy(startBeat = newStartBeat, endBeat = newStartBeat + duration)
        }
    }

    private var draggedClipsSnapshot = listOf<Triple<String, String, com.example.arrangement.TimelineClip>>() // trackId, clipId, clip

    fun beginGroupDrag() {
        val proj = arrangementEngine.project.value
        val snapshot = mutableListOf<Triple<String, String, com.example.arrangement.TimelineClip>>()
        _selectedClipIds.value.forEach { clipId ->
            val info = findClipAndTrackInfo(proj, clipId)
            if (info != null) {
                snapshot.add(Triple(info.first, clipId, info.second))
            }
        }
        draggedClipsSnapshot = snapshot
    }
    
    fun updateGroupDrag(deltaBeats: Double, deltaTrackIndex: Int, zoomX: Float = 100f) {
        if (draggedClipsSnapshot.isEmpty()) return
        arrangementEngine.updateProjectState { proj ->
            var tempTracks = proj.tracks.toList()
            // Remove originals
            tempTracks = tempTracks.map { track ->
                track.copy(clips = track.clips.filter { c -> draggedClipsSnapshot.none { it.second == c.id } })
            }.toMutableList()
            
            // Add shifted
            draggedClipsSnapshot.forEach { (oldTrackId, clipId, clip) ->
                val oldIndex = tempTracks.indexOfFirst { it.id == oldTrackId }
                if (oldIndex == -1) return@forEach // Safety
                val newIndex = (oldIndex + deltaTrackIndex).coerceIn(0, tempTracks.size - 1)
                val newTrack = tempTracks[newIndex]
                
                val isCompatible = when {
                    clip.isAudio -> newTrack.type == com.example.arrangement.TrackType.AUDIO || newTrack.type == com.example.arrangement.TrackType.DRUM
                    else -> newTrack.type == com.example.arrangement.TrackType.SYNTH || newTrack.type == com.example.arrangement.TrackType.DRUM
                }
                
                val finalTrackIndex = if (isCompatible) newIndex else oldIndex
                
                val rawStartBeat = (clip.startBeat + deltaBeats).coerceAtLeast(0.0)
                val finalStartBeat = arrangementEngine.snapState.snap(rawStartBeat, zoomX)
                val duration = clip.endBeat - clip.startBeat
                val finalEndBeat = finalStartBeat + duration
                
                val updatedClip = clip.copy(startBeat = finalStartBeat, endBeat = finalEndBeat)
                
                (tempTracks as MutableList)[finalTrackIndex] = tempTracks[finalTrackIndex].copy(clips = tempTracks[finalTrackIndex].clips + updatedClip)
            }
            proj.copy(tracks = tempTracks)
        }
    }
    
    fun endGroupDrag() {
        draggedClipsSnapshot = emptyList()
    }

    fun selectAllClips() {
        val proj = arrangementEngine.project.value
        val allIds = proj.tracks.flatMap { it.clips }.map { it.id }.toSet()
        _selectedClipIds.value = allIds
    }

    fun selectClipsInRect(startBeat: Double, endBeat: Double, minTrackIndex: Int, maxTrackIndex: Int) {
        val proj = arrangementEngine.project.value
        val newSelection = mutableSetOf<String>()
        
        proj.tracks.forEachIndexed { index, track ->
            if (index in minTrackIndex..maxTrackIndex) {
                track.clips.forEach { clip ->
                    // Check if clip overlaps horizontally
                    if (clip.endBeat > startBeat && clip.startBeat < endBeat) {
                        newSelection.add(clip.id)
                    }
                }
            }
        }
        
        _selectedClipIds.value = newSelection
    }

    fun timeStretchClipRight(clipId: String, newEndBeat: Double, zoomX: Float = 100f) {
        val proj = arrangementEngine.project.value
        val (trackId, clip) = findClipAndTrackInfo(proj, clipId) ?: return
        
        val snapped = arrangementEngine.snapState.snap(newEndBeat, zoomX)
        if (snapped <= clip.startBeat + 0.0625) return // minimum length safeguard
        
        val originalDuration = (clip.endBeat - clip.startBeat).coerceAtLeast(0.01)
        val newDuration = (snapped - clip.startBeat).coerceAtLeast(0.01)
        
        // This calculates the absolute stretch ratio vs the original source audio (1.0).
        // For a simple implementation where "stretching" scales stretchRatio proportionally:
        val stretchFactor = newDuration / originalDuration
        
        updateClip(trackId, clipId) {
            it.copy(
                endBeat = snapped,
                stretchRatio = it.stretchRatio * stretchFactor
            )
        }
    }
    
    fun resizeClipLeft(clipId: String, newStartBeat: Double, zoomX: Float = 100f) {
        val proj = arrangementEngine.project.value
        val (trackId, clip) = findClipAndTrackInfo(proj, clipId) ?: return
        
        val snapped = arrangementEngine.snapState.snap(newStartBeat, zoomX)
        if (snapped >= clip.endBeat - 0.0625) return // minimum length safeguard
        
        val delta = snapped - clip.startBeat
        
        updateClip(trackId, clipId) {
            it.copy(
                startBeat = snapped,
                clipOffset = it.clipOffset + delta
            )
        }
    }

    fun resizeClipRight(clipId: String, newEndBeat: Double, zoomX: Float = 100f) {
        val proj = arrangementEngine.project.value
        val (trackId, clip) = findClipAndTrackInfo(proj, clipId) ?: return
        
        val snapped = arrangementEngine.snapState.snap(newEndBeat, zoomX)
        if (snapped <= clip.startBeat + 0.0625) return // minimum length safeguard
        
        updateClip(trackId, clipId) {
            it.copy(endBeat = snapped)
        }
    }
    
    fun deleteSelectedClips() {
        val selected = _selectedClipIds.value.toSet()
        if (selected.isEmpty()) return
        arrangementEngine.updateProjectState { proj ->
            val currentTracks = proj.tracks.toMutableList()
            for (i in currentTracks.indices) {
                currentTracks[i] = currentTracks[i].copy(
                    clips = currentTracks[i].clips.filter { it.id !in selected }
                )
            }
            proj.copy(tracks = currentTracks)
        }
        _selectedClipIds.value = emptySet()
    }

    fun deleteClip(clipId: String) {
        val proj = arrangementEngine.project.value
        val trackId = findClipAndTrackInfo(proj, clipId)?.first ?: return
        
        arrangementEngine.updateProjectState { currentProj ->
            val currentTracks = currentProj.tracks.toMutableList()
            val index = currentTracks.indexOfFirst { it.id == trackId }
            if (index == -1) return@updateProjectState currentProj
            val track = currentTracks[index]
            
            currentTracks[index] = track.copy(clips = track.clips.filter { it.id != clipId })
            currentProj.copy(tracks = currentTracks)
        }
        if (_selectedClipIds.value.contains(clipId)) {
            _selectedClipIds.value = _selectedClipIds.value - clipId
        }
    }
    
    fun cloneSelectedClips() {
        val selected = _selectedClipIds.value.toSet()
        if (selected.isEmpty()) return
        
        // Find end of the selected block to append
        var maxEndBeat = 0.0
        val proj = arrangementEngine.project.value
        val clipsToClone = mutableListOf<Pair<String, com.example.arrangement.TimelineClip>>()
        
        selected.forEach { clipId ->
            val info = findClipAndTrackInfo(proj, clipId)
            if (info != null) {
                if (info.second.endBeat > maxEndBeat) {
                    maxEndBeat = info.second.endBeat
                }
                clipsToClone.add(info.first to info.second)
            }
        }
        
        if (clipsToClone.isEmpty()) return
        
        // Find min start beat
        val minStartBeat = clipsToClone.minOf { it.second.startBeat }
        val offsetBeats = maxEndBeat - minStartBeat
        
        val newSelection = mutableSetOf<String>()
        
        arrangementEngine.updateProjectState { p ->
            val tempTracks = p.tracks.toMutableList()
            clipsToClone.forEach { (trackId, clip) ->
                val trackIndex = tempTracks.indexOfFirst { it.id == trackId }
                if (trackIndex != -1) {
                    val clonedClip = clip.copy(
                        id = java.util.UUID.randomUUID().toString(),
                        startBeat = clip.startBeat + offsetBeats,
                        endBeat = clip.endBeat + offsetBeats
                    )
                    newSelection.add(clonedClip.id)
                    tempTracks[trackIndex] = tempTracks[trackIndex].copy(
                        clips = tempTracks[trackIndex].clips + clonedClip
                    )
                }
            }
            p.copy(tracks = tempTracks)
        }
        _selectedClipIds.value = newSelection
    }

    fun cloneClip(clipId: String, newStartBeat: Double) {
        val proj = arrangementEngine.project.value
        val (trackId, clip) = findClipAndTrackInfo(proj, clipId) ?: return
        
        val newClip = clip.copy(
            id = java.util.UUID.randomUUID().toString(),
            startBeat = newStartBeat,
            endBeat = newStartBeat + (clip.endBeat - clip.startBeat),
            notes = clip.notes.map { it.copy(id = java.util.UUID.randomUUID().toString()) }
        )
        
        arrangementEngine.updateProjectState { currentProj ->
            val currentTracks = currentProj.tracks.toMutableList()
            val index = currentTracks.indexOfFirst { it.id == trackId }
            if (index == -1) return@updateProjectState currentProj
            val track = currentTracks[index]
            
            currentTracks[index] = track.copy(clips = track.clips + newClip)
            currentProj.copy(tracks = currentTracks)
        }
    }
    
    fun splitClip(clipId: String, splitBeat: Double) {
        val proj = arrangementEngine.project.value
        val (trackId, clip) = findClipAndTrackInfo(proj, clipId) ?: return
        
        if (splitBeat <= clip.startBeat || splitBeat >= clip.endBeat) return
        
        val firstClip = clip.copy(
             endBeat = splitBeat,
             notes = clip.notes.filter { it.startBeat < splitBeat }
        )
        val secondClip = clip.copy(
             id = java.util.UUID.randomUUID().toString(),
             startBeat = splitBeat,
             notes = clip.notes.filter { it.startBeat >= splitBeat }.map { it.copy(id = java.util.UUID.randomUUID().toString()) }
        )
        
        arrangementEngine.updateProjectState { currentProj ->
            val currentTracks = currentProj.tracks.toMutableList()
            val index = currentTracks.indexOfFirst { it.id == trackId }
            if (index == -1) return@updateProjectState currentProj
            val track = currentTracks[index]
            
            currentTracks[index] = track.copy(clips = track.clips.filter { it.id != clipId } + firstClip + secondClip)
            currentProj.copy(tracks = currentTracks)
        }
    }

    fun switchClipTake(clipId: String, takeId: String, filePath: String) {
        val proj = arrangementEngine.project.value
        val (trackId, _) = findClipAndTrackInfo(proj, clipId) ?: return
        
        updateClip(trackId, clipId) {
            it.copy(
                activeTakeId = takeId,
                filePath = filePath
            )
        }
    }

    private fun findClipAndTrackInfo(proj: DawProject, clipId: String): Pair<String, TimelineClip>? {
        for (track in proj.tracks) {
            val clip = track.clips.find { it.id == clipId }
            if (clip != null) return track.id to clip
        }
        return null
    }

    private fun updateClip(trackId: String, clipId: String, update: (TimelineClip) -> TimelineClip) {
        arrangementEngine.updateProjectState { proj ->
            val currentTracks = proj.tracks.toMutableList()
            val index = currentTracks.indexOfFirst { it.id == trackId }
            if (index == -1) return@updateProjectState proj
            val track = currentTracks[index]
            
            val newClips = track.clips.map { if (it.id == clipId) update(it) else it }
            currentTracks[index] = track.copy(clips = newClips)
            proj.copy(tracks = currentTracks)
        }
    }
}
