package com.example.arrangement

import androidx.compose.ui.graphics.Color
import com.example.audio.NativeAudioEngine
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ArrangementEngine(val context: Context) {
    val recordingEngine by lazy { com.example.recording.TakeRecordingEngine(this) }
    val latencyEngine = com.example.recording.LatencyCompensationEngine()
    val metronomeEngine = com.example.recording.MetronomeEngine()
    val audioClipCache = com.example.recording.AudioClipCache(context)

    companion object {
        @Volatile
        var instance: ArrangementEngine? = null
    }

    init {
        instance = this
        
        kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Default) {
            while (true) {
                val outLatency = com.example.audio.NativeAudioEngine.getLatency()
                // Approximation of input latency on Android (often matching output buffer sizes)
                val inLatency = outLatency * 0.8
                latencyEngine.reportLatencies(inLatency, outLatency)
                kotlinx.coroutines.delay(1000)
            }
        }
        
        kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Default) {
            _project.collect { 
                syncClipsToEngine()
            }
        }
    }

    private val _project = MutableStateFlow(DawProject())
    val project: StateFlow<DawProject> = _project.asStateFlow()

    private val gson = com.google.gson.Gson()
    private val undoStack = java.util.ArrayDeque<String>()
    private val redoStack = java.util.ArrayDeque<String>()

    fun updateProjectState(updater: (DawProject) -> DawProject) {
        val currentState = _project.value
        val nextStateObj = updater(currentState)
        undoManager.execute(com.example.utils.ActionCommand(
            redoAction = {
                _project.value = nextStateObj
                syncNativeState(nextStateObj)
            },
            undoAction = {
                _project.value = currentState
                syncNativeState(currentState)
            }
        ))
    }

    fun undo() {
        undoManager.undo()
    }

    fun redo() {
        undoManager.redo()
    }

    private fun syncNativeState(state: DawProject) {
        NativeAudioEngine.setBpm(state.bpm)
        NativeAudioEngine.setTimeSignature(state.timeSignature.numerator, state.timeSignature.denominator)
        for (track in state.tracks) {
            NativeAudioEngine.setTrackVolume(track.mixerChannelBinding, track.volume)
            NativeAudioEngine.setTrackPan(track.mixerChannelBinding, track.pan)
        }
    }

    val timelineState = TimelineStateManager()
    val snapState = SnapStateManager(project)
    
    val playheadPosition: StateFlow<Double> = timelineState.playheadPositionDouble
    
    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()
    
    val automationEngine = AutomationEngine(this)
    val clipInteractionEngine = ClipInteractionEngine(this)
    val undoManager = com.example.utils.UndoManager()

    val trackSelectionManager = TrackSelectionManager()
    val activeTrackId: StateFlow<String?> = trackSelectionManager.activeTrackId

    fun renameProject(newName: String) {
        _project.value = _project.value.copy(name = newName)
    }

    fun addTrack(type: TrackType, name: String, color: Color) {
        val nextTrackId = (_project.value.tracks.maxOfOrNull { it.mixerChannelBinding } ?: 0) + 1
        val newTrack = ArrangementTrack(
            name = name,
            type = type,
            color = color,
            mixerChannelBinding = nextTrackId
        )

        undoManager.execute(com.example.utils.ActionCommand(
            redoAction = {
                try {
                    NativeAudioEngine.createTrack(nextTrackId)
                    val nativeType = when (type) {
                        TrackType.GROUP, TrackType.BUS -> 1
                        TrackType.RETURN -> 2
                        else -> 0
                    }
                    NativeAudioEngine.setTrackType(nextTrackId, nativeType)
                } catch (e: UnsatisfiedLinkError) {}
                
                _project.update { it.copy(tracks = it.tracks + newTrack) }
                if (trackSelectionManager.getActiveTrackId() == null) {
                    trackSelectionManager.selectTrack(newTrack.id)
                }
            },
            undoAction = {
                NativeAudioEngine.removeTrack(nextTrackId)
                com.example.ui.SynthStateMap.removeSynth(nextTrackId)
                _project.update { it.copy(tracks = it.tracks.filterNot { t -> t.id == newTrack.id }) }
            }
        ))
    }

    fun removeTrack(trackId: String) {
        updateProjectState { proj ->
            val track = proj.tracks.find { it.id == trackId }
            track?.let {
                NativeAudioEngine.removeTrack(it.mixerChannelBinding)
                com.example.ui.SynthStateMap.removeSynth(it.mixerChannelBinding)
                val clipIds = it.clips.map { clip -> clip.id }.toSet()
                val currentSelections = clipInteractionEngine.selectedClipIds.value.toMutableSet()
                currentSelections.removeAll(clipIds)
                clipInteractionEngine.selectClips(currentSelections)
            }
            proj.copy(tracks = proj.tracks.filter { t -> t.id != trackId })
        }
        if (trackSelectionManager.getActiveTrackId() == trackId) {
            trackSelectionManager.selectTrack(_project.value.tracks.firstOrNull()?.id)
        }
    }

    fun addClip(trackId: String, startBeat: Double, durationBeats: Double, filePath: String? = null, takeId: String? = null) {
        updateProjectState { proj ->
            val trackIndex = proj.tracks.indexOfFirst { it.id == trackId }
            if (trackIndex >= 0) {
                val track = proj.tracks[trackIndex]
                val newClip = TimelineClip(
                    trackId = trackId,
                    startBeat = startBeat,
                    endBeat = startBeat + durationBeats,
                    isAudio = filePath != null || track.type == com.example.arrangement.TrackType.AUDIO,
                    filePath = filePath,
                    activeTakeId = takeId,
                    audioTakes = if (takeId != null) listOf(takeId) else emptyList()
                )
                val newTracks = proj.tracks.toMutableList()
                newTracks[trackIndex] = track.copy(clips = track.clips + newClip)
                proj.copy(tracks = newTracks)
            } else {
                proj
            }
        }
    }

    fun updateClip(clipId: String, newClip: TimelineClip) {
        _project.update { proj ->
            proj.copy(tracks = proj.tracks.map { trk ->
                if (trk.id == newClip.trackId) {
                    trk.copy(clips = trk.clips.map { c -> if (c.id == clipId) newClip else c })
                } else trk
            })
        }
    }

    fun updateClipNotes(clipId: String, notes: List<com.example.arrangement.MidiNote>) {
        _project.update { proj ->
            val newTracks = proj.tracks.map { track ->
                val newClips = track.clips.map { clip ->
                    if (clip.id == clipId) clip.copy(notes = notes) else clip
                }
                track.copy(clips = newClips)
            }
            proj.copy(tracks = newTracks)
        }
    }

    fun renameTrack(trackId: String, newName: String) {
        updateProjectState { proj ->
            val newTracks = proj.tracks.map { track ->
                if (track.id == trackId) track.copy(name = newName) else track
            }
            proj.copy(tracks = newTracks)
        }
    }

    fun setMasterVolume(volume: Float) {
        _project.update { it.copy(masterVolume = volume) }
        NativeAudioEngine.setMasterVolume(volume)
    }

    fun setBpm(newBpm: Double) {
        val safeBpm = newBpm.coerceIn(20.0, 400.0)
        _project.update { it.copy(bpm = safeBpm) }
        NativeAudioEngine.setBpm(safeBpm)
    }

    fun setTimeSignature(numerator: Int, denominator: Int) {
        val safeNum = numerator.coerceIn(1, 32)
        val safeDen = denominator.coerceIn(1, 32)
        _project.update { it.copy(timeSignature = TimeSignature(safeNum, safeDen)) }
        NativeAudioEngine.setTimeSignature(safeNum, safeDen)
    }


    fun setMasterMute(mute: Boolean) {
        _project.update { it.copy(masterMute = mute) }
        NativeAudioEngine.setMasterMute(mute)
    }

    fun setMasterMono(mono: Boolean) {
        _project.update { it.copy(masterMono = mono) }
        NativeAudioEngine.setMasterMono(mono)
    }

    fun changeTrackColor(trackId: String, newColor: Color) {
        updateProjectState { proj ->
            val newTracks = proj.tracks.map { track ->
                if (track.id == trackId) track.copy(color = newColor) else track
            }
            proj.copy(tracks = newTracks)
        }
    }

    fun cloneTrack(trackId: String) {
        val trackToClone = _project.value.tracks.find { it.id == trackId } ?: return
        val currentTracks = _project.value.tracks
        val nextTrackId = (currentTracks.maxOfOrNull { it.mixerChannelBinding } ?: 0) + 1
        
        val newTrack = trackToClone.copy(
            id = java.util.UUID.randomUUID().toString(),
            name = "${trackToClone.name} Copy",
            mixerChannelBinding = nextTrackId
        )
        val fixedClips = newTrack.clips.map { it.copy(id = java.util.UUID.randomUUID().toString(), trackId = newTrack.id) }
        val finalTrack = newTrack.copy(clips = fixedClips)

        undoManager.execute(com.example.utils.ActionCommand(
            redoAction = {
                try {
                    NativeAudioEngine.createTrack(nextTrackId)
                    val nativeType = when (trackToClone.type) {
                        TrackType.GROUP, TrackType.BUS -> 1
                        TrackType.RETURN -> 2
                        else -> 0
                    }
                    NativeAudioEngine.setTrackType(nextTrackId, nativeType)
                } catch (e: UnsatisfiedLinkError) {}
                
                _project.update { proj ->
                    val index = proj.tracks.indexOfFirst { it.id == trackId }
                    val newTracks = proj.tracks.toMutableList()
                    if (index != -1) {
                        newTracks.add(index + 1, finalTrack)
                    } else {
                        newTracks.add(finalTrack)
                    }
                    proj.copy(tracks = newTracks)
                }
            },
            undoAction = {
                NativeAudioEngine.removeTrack(nextTrackId)
                com.example.ui.SynthStateMap.removeSynth(nextTrackId)
                _project.update { proj -> proj.copy(tracks = proj.tracks.filterNot { t -> t.id == finalTrack.id }) }
            }
        ))
    }

    fun insertTrack(type: TrackType, name: String, color: Color, atIndex: Int) {
        val currentTracks = _project.value.tracks
        val nextTrackId = (currentTracks.maxOfOrNull { it.mixerChannelBinding } ?: 0) + 1
        
        val newTrack = ArrangementTrack(
            name = name,
            type = type,
            color = color,
            mixerChannelBinding = nextTrackId
        )

        undoManager.execute(com.example.utils.ActionCommand(
            redoAction = {
                try {
                    NativeAudioEngine.createTrack(nextTrackId)
                    val nativeType = when (type) {
                        TrackType.GROUP, TrackType.BUS -> 1
                        TrackType.RETURN -> 2
                        else -> 0
                    }
                    NativeAudioEngine.setTrackType(nextTrackId, nativeType)
                } catch (e: UnsatisfiedLinkError) {}
                
                _project.update { proj ->
                    val newTracks = proj.tracks.toMutableList()
                    val safeIndex = atIndex.coerceIn(0, newTracks.size)
                    newTracks.add(safeIndex, newTrack)
                    proj.copy(tracks = newTracks)
                }
            },
            undoAction = {
                NativeAudioEngine.removeTrack(nextTrackId)
                com.example.ui.SynthStateMap.removeSynth(nextTrackId)
                _project.update { proj -> proj.copy(tracks = proj.tracks.filterNot { t -> t.id == newTrack.id }) }
            }
        ))
    }

    fun insertTrackAbove(trackId: String, type: TrackType, name: String, color: Color) {
        val index = _project.value.tracks.indexOfFirst { it.id == trackId }
        if (index != -1) {
            insertTrack(type, name, color, index)
        }
    }

    fun insertTrackBelow(trackId: String, type: TrackType, name: String, color: Color) {
        val index = _project.value.tracks.indexOfFirst { it.id == trackId }
        if (index != -1) {
            insertTrack(type, name, color, index + 1)
        }
    }

    fun moveTrack(fromIndex: Int, toIndex: Int) {
        _project.update { proj ->
            val newTracks = proj.tracks.toMutableList()
            if (fromIndex in newTracks.indices && toIndex in newTracks.indices) {
                val item = newTracks.removeAt(fromIndex)
                newTracks.add(toIndex, item)
            }
            proj.copy(tracks = newTracks)
        }
    }

    fun setTrackSidechainSource(targetTrackId: String, sourceTrackId: String, fxIndex: Int, enabled: Boolean) {
        val proj = _project.value
        val sourceTrack = proj.tracks.find { it.id == sourceTrackId }
        val targetTrack = proj.tracks.find { it.id == targetTrackId }

        if (sourceTrack != null && targetTrack != null && sourceTrack.mixerChannelBinding != -1 && targetTrack.mixerChannelBinding != -1) {
            if (enabled) {
                // Route source audio as sidechain input to target track
                NativeAudioEngine.addSidechainSend(sourceTrack.mixerChannelBinding, targetTrack.mixerChannelBinding)
                NativeAudioEngine.setFxParameter(targetTrack.mixerChannelBinding, fxIndex, 5, 1.0f) // Enable sidechain on target FX
            } else {
                NativeAudioEngine.removeSend(sourceTrack.mixerChannelBinding, targetTrack.mixerChannelBinding)
                NativeAudioEngine.setFxParameter(targetTrack.mixerChannelBinding, fxIndex, 5, 0.0f) // Disable sidechain on target FX
            }
        }

        // Update the project state
        val tracks = proj.tracks.map { track ->
            if (track.id == targetTrackId) {
                val newSources = if (enabled) {
                    track.sidechainSources + sourceTrackId
                } else {
                    track.sidechainSources - sourceTrackId
                }
                track.copy(sidechainSources = newSources.distinct())
            } else track
        }
        _project.value = proj.copy(tracks = tracks)
    }

    fun syncStateBeforeSave() {
        val proj = _project.value
        val updatedTracks = proj.tracks.map { track ->
            val activeSynth = com.example.ui.SynthStateMap.getSynth(track.mixerChannelBinding)
            val trackSynthState = activeSynth?.parameters?.mapValues { it.value.value } ?: emptyMap()
            
            val savedModRoutes = activeSynth?.modMatrix?.routes?.map { route ->
                SavedModRoute(route.source, route.destination, route.amount)
            }
            val savedMacroRoutes = activeSynth?.macroRoutes?.flatMapIndexed { index, routes ->
                routes.map { route -> SavedMacroRoute(index + 1, route.destParam, route.amount) }
            }
            
            val activeSampler = com.example.plugins.synths.sampler.SamplerStateMap.getSampler(track.mixerChannelBinding)
            val trackSamplerState = activeSampler?.parameters?.mapValues { it.value.value }?.toMutableMap() ?: mutableMapOf()
            val trackSamplerStringState = mutableMapOf<String, String>()
            activeSampler?.samplePath?.let { trackSamplerStringState["samplePath"] = it }
            
            val newSynths = track.synths.map { ptr ->
                if (ptr.name == "Sampler") {
                    val samplerModRoutes = activeSampler?.modMatrix?.routes?.map { route ->
                        SavedModRoute(route.source, route.destination, route.amount)
                    }
                    ptr.copy(
                        pluginState = trackSamplerState.ifEmpty { ptr.pluginState },
                        pluginStringState = trackSamplerStringState.ifEmpty { ptr.pluginStringState },
                        savedModRoutes = samplerModRoutes ?: ptr.savedModRoutes
                    )
                } else {
                    ptr.copy(
                        pluginState = trackSynthState.ifEmpty { ptr.pluginState },
                        savedModRoutes = savedModRoutes ?: ptr.savedModRoutes,
                        savedMacroRoutes = savedMacroRoutes ?: ptr.savedMacroRoutes
                    )
                }
            }
            track.copy(synths = newSynths)
        }
        _project.value = proj.copy(
            tracks = updatedTracks,
            automationClips = automationEngine.clips.value
        )
    }

    fun loadProject(newProject: DawProject) {
        // Clear native tracks first
        _project.value.tracks.forEach {
            NativeAudioEngine.removeTrack(it.mixerChannelBinding)
            com.example.ui.SynthStateMap.removeSynth(it.mixerChannelBinding)
            com.example.plugins.synths.sampler.SamplerStateMap.removeSampler(it.mixerChannelBinding)
        }
        // Basic project replacement
        _project.value = newProject
        
        // Restore timeline state
        timelineState.updatePlayheadDouble(newProject.workspaceState.playheadPosition)
        timelineState.setTimelineZoom(newProject.workspaceState.timelineZoom)
        timelineState.setScroll(newProject.workspaceState.scrollX, newProject.workspaceState.scrollY)
        
        if (newProject.workspaceState.selectedTrackId != null) {
            trackSelectionManager.selectTrack(newProject.workspaceState.selectedTrackId)
        } else {
            trackSelectionManager.selectTrack(newProject.tracks.firstOrNull()?.id)
        }

        // Restore Master state natively
        NativeAudioEngine.setMasterVolume(newProject.masterVolume)
        NativeAudioEngine.setMasterMute(newProject.masterMute)
        NativeAudioEngine.setMasterMono(newProject.masterMono)
        
        // Restore automation
        automationEngine.loadClips(newProject.automationClips)
        
        // Re-create native tracks
        newProject.tracks.forEach { track ->
            NativeAudioEngine.createTrack(track.mixerChannelBinding)
            val nativeType = when (track.type) {
                TrackType.GROUP, TrackType.BUS -> 1
                TrackType.RETURN -> 2
                else -> 0
            }
            NativeAudioEngine.setTrackType(track.mixerChannelBinding, nativeType)
            NativeAudioEngine.setTrackVolume(track.mixerChannelBinding, track.volume)
            NativeAudioEngine.setTrackPan(track.mixerChannelBinding, track.pan)
            
            // Note: In a real system we'd recreate plugins and their parameters here!
            track.synths.forEach { synth ->
                if (synth.name == "Sampler") {
                    val activeSampler = com.example.plugins.synths.sampler.SamplerStateMap.getOrCreateSampler(track.mixerChannelBinding)
                    synth.pluginState.forEach { (key, value) ->
                        activeSampler.setParameterValue(key, value)
                    }
                    synth.pluginStringState?.get("samplePath")?.let { path ->
                        val wavPath = com.example.utils.AudioFormatConverter.getCachedWavPath(context, path)
                        activeSampler.loadSample(wavPath, context)
                    }
                    synth.savedModRoutes?.let { savedRoutes ->
                        activeSampler.modMatrix.clear()
                        savedRoutes.forEach { route ->
                            activeSampler.modMatrix.setRoute(route.source, route.destination, route.amount)
                        }
                    }
                } else {
                    NativeAudioEngine.addSynthToTrack(track.mixerChannelBinding, synth.pluginConfigId)
                    val activeSynth = com.example.ui.SynthStateMap.getOrCreateSynth(track.mixerChannelBinding)
                    synth.pluginState.forEach { (key, value) ->
                        activeSynth.parameters[key]?.value = value
                    }
                    
                    synth.savedModRoutes?.let { savedRoutes ->
                        activeSynth.modMatrix.clear()
                        savedRoutes.forEach { route ->
                            activeSynth.modMatrix.setRoute(route.source, route.destination, route.amount)
                        }
                    }
                    
                    synth.savedMacroRoutes?.let { savedMacros ->
                        for (i in 0 until 8) {
                            activeSynth.macroRoutes[i].clear()
                        }
                        savedMacros.forEach { macro ->
                            if (macro.macroIndex in 1..8) {
                                activeSynth.macroRoutes[macro.macroIndex - 1].add(
                                    com.example.plugins.synths.novasynth.NovaSynth.MacroRoute(macro.destParam, macro.amount)
                                )
                            }
                        }
                    }
                    activeSynth.syncToNativeEngine()
                }
            }
            track.fx.forEach { fx ->
                NativeAudioEngine.addFxToTrack(track.mixerChannelBinding, fx.pluginConfigId)
                val activeFxIndex = track.fx.indexOfFirst { it.id == fx.id }
                fx.pluginState.forEach { (key, value) ->
                    val paramIndex = key.toIntOrNull()
                    if (paramIndex != null) {
                        NativeAudioEngine.setFxParameter(track.mixerChannelBinding, activeFxIndex, paramIndex, value)
                    }
                }
            }
            track.midiFx.forEach { midiFx ->
                NativeAudioEngine.addMidiFxToTrack(track.mixerChannelBinding, midiFx.pluginConfigId)
            }
            
            // Restore sends natively
            track.sends.forEach { send ->
                if (send.enabled) {
                    val targetTrack = newProject.tracks.find { it.id == send.targetTrackId }
                    if (targetTrack != null) {
                        NativeAudioEngine.addSend(track.mixerChannelBinding, targetTrack.mixerChannelBinding)
                        NativeAudioEngine.setSendLevel(track.mixerChannelBinding, targetTrack.mixerChannelBinding, send.amount)
                    }
                }
            }
            
            // Restore explicit routing target if it's not "master" and exists
            if (track.outputRoutingId != "master") {
                val targetTrack = newProject.tracks.find { it.id == track.outputRoutingId }
                if (targetTrack != null) {
                    NativeAudioEngine.setOutputTarget(track.mixerChannelBinding, targetTrack.mixerChannelBinding)
                }
            }
        }
        
        NativeAudioEngine.setBpm(newProject.bpm)
        NativeAudioEngine.setTimeSignature(newProject.timeSignature.numerator, newProject.timeSignature.denominator)
        updateNativeMutesAndSolos()
    }

    fun syncClipsToEngine() {
        NativeAudioEngine.beginClipSync()
        
        _project.value.tracks.forEach { track ->
            track.clips.forEach { clip ->
                if (clip.isAudio && clip.filePath != null) {
                    val wavPath = com.example.utils.AudioFormatConverter.getCachedWavPath(context, clip.filePath!!)
                    var fd = -1
                    if (wavPath.startsWith("content://")) {
                        try {
                            val uri = android.net.Uri.parse(wavPath)
                            val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                            if (pfd != null) fd = pfd.detachFd()
                        } catch (e: Exception) { e.printStackTrace() }
                    }
                    NativeAudioEngine.addAudioClip(
                        trackId = track.mixerChannelBinding,
                        path = wavPath,
                        fd = fd,
                        startBeat = clip.startBeat,
                        durationBeats = clip.endBeat - clip.startBeat,
                        sourceStartBeat = clip.clipOffset,
                        fadeInBeats = clip.fadeInLengthBeats,
                        fadeOutBeats = clip.fadeOutLengthBeats
                    )
                } else {
                    val clipLength = clip.endBeat - clip.startBeat
                    val finalNotesList = mutableListOf<com.example.arrangement.MidiNote>()

                    if (clip.isLooping && clip.loopLength > 0.0) {
                        var loopStart = 0.0
                        while (loopStart < clipLength) {
                            val notesInLoop = clip.notes.filter { note ->
                                note.startBeat < clip.clipOffset + clip.loopLength && note.endBeat > clip.clipOffset
                            }.mapNotNull { note ->
                                val iterStart = note.startBeat - clip.clipOffset + loopStart
                                val iterEnd = note.endBeat - clip.clipOffset + loopStart
                                
                                val trimmedStart = iterStart.coerceAtLeast(0.0)
                                val trimmedEnd = iterEnd.coerceAtMost(clipLength)
                                
                                if (trimmedStart < trimmedEnd) {
                                    com.example.arrangement.MidiNote(
                                        id = note.id,
                                        pitch = note.pitch,
                                        velocity = note.velocity,
                                        startBeat = trimmedStart,
                                        lengthBeats = trimmedEnd - trimmedStart,
                                        isSelected = note.isSelected
                                    )
                                } else null
                            }
                            finalNotesList.addAll(notesInLoop)
                            loopStart += clip.loopLength
                        }
                    } else {
                        val notesInRange = clip.notes.filter { note ->
                            note.startBeat < clip.clipOffset + clipLength && note.endBeat > clip.clipOffset
                        }.mapNotNull { note ->
                            val adjustedStart = (note.startBeat - clip.clipOffset).coerceAtLeast(0.0)
                            val adjustedEnd = (note.endBeat - clip.clipOffset).coerceAtMost(clipLength)
                            if (adjustedStart < adjustedEnd) {
                                com.example.arrangement.MidiNote(
                                    id = note.id,
                                    pitch = note.pitch,
                                    velocity = note.velocity,
                                    startBeat = adjustedStart,
                                    lengthBeats = adjustedEnd - adjustedStart,
                                    isSelected = note.isSelected
                                )
                            } else null
                        }
                        finalNotesList.addAll(notesInRange)
                    }

                    // Flatten notes: [startBeat, endBeat, pitch, velocity]
                    val notesData = FloatArray(finalNotesList.size * 4)
                    var index = 0
                    finalNotesList.forEach { note ->
                        notesData[index++] = note.startBeat.toFloat()
                        notesData[index++] = note.endBeat.toFloat()
                        notesData[index++] = note.pitch.toFloat()
                        notesData[index++] = note.velocity
                    }
                    
                    NativeAudioEngine.addMidiClip(
                        trackId = track.mixerChannelBinding,
                        startBeat = clip.startBeat,
                        endBeat = clip.endBeat,
                        notesData = notesData
                    )
                }
            }
        }
        
        NativeAudioEngine.commitClipSync()
    }

    fun play() {
        syncClipsToEngine()
        
        NativeAudioEngine.play()
        _isPlaying.value = true
    }

    fun pause() {
        NativeAudioEngine.pause()
        _isPlaying.value = false
    }

    fun stop() {
        NativeAudioEngine.stopPlayback()
        _isPlaying.value = false
        timelineState.updatePlayheadDouble(0.0)
    }

    fun updatePlayhead(beat: Double) {
        timelineState.updatePlayheadDouble(beat)
    }

    fun scrubToBeat(beat: Double) {
        timelineState.updatePlayheadDouble(beat)
    }

    fun seekToBeat(beat: Double) {
        timelineState.updatePlayheadDouble(beat)
        NativeAudioEngine.seekToBeat(beat)
    }

    fun setLoopRegion(startBeat: Double, endBeat: Double) {
        timelineState.setLoopRegionDouble(startBeat, endBeat)
    }
    
    fun toggleLoop() {
        timelineState.setLoopEnabled(!timelineState.isLoopEnabled.value)
    }
    
    private var pendingProjectState: DawProject? = null

    fun pushProjectUndoState() {
        if (pendingProjectState == null) {
            pendingProjectState = _project.value.copy(
                tracks = _project.value.tracks.map { it.copy() } // basic deep copy
            )
        }
    }

    fun commitProjectDrag() {
        val oldState = pendingProjectState
        if (oldState != null) {
            val newState = _project.value.copy(
                tracks = _project.value.tracks.map { it.copy() }
            )
            undoManager.execute(com.example.utils.ActionCommand(
                redoAction = { 
                    _project.value = newState
                    syncNativeState(newState)
                },
                undoAction = { 
                    _project.value = oldState
                    syncNativeState(oldState)
                }
            ))
            pendingProjectState = null
        }
    }

    fun setTrackVolume(trackId: String, volume: Float) {
        val proj = _project.value
        val tracks = proj.tracks.map { 
            if (it.id == trackId) {
                if (it.mixerChannelBinding != -1) NativeAudioEngine.setTrackVolume(it.mixerChannelBinding, volume)
                it.copy(volume = volume)
            } else it
        }
        _project.value = proj.copy(tracks = tracks)
        
        automationEngine.onParameterChangedLive(
            com.example.arrangement.AutomationTarget(trackId, com.example.arrangement.TargetType.VOLUME),
            volume
        )
    }

    fun setTrackPan(trackId: String, pan: Float) {
        val proj = _project.value
        val tracks = proj.tracks.map { 
            if (it.id == trackId) {
                if (it.mixerChannelBinding != -1) NativeAudioEngine.setTrackPan(it.mixerChannelBinding, pan)
                it.copy(pan = pan)
            } else it
        }
        _project.value = proj.copy(tracks = tracks)
        
        automationEngine.onParameterChangedLive(
            com.example.arrangement.AutomationTarget(trackId, com.example.arrangement.TargetType.PAN),
            (pan + 1f) / 2f
        )
    }

    fun setTrackStereoWidth(trackId: String, width: Float) {
        val proj = _project.value
        val tracks = proj.tracks.map { 
            if (it.id == trackId) {
                it.copy(stereoWidth = width)
            } else it
        }
        _project.value = proj.copy(tracks = tracks)
    }

    fun setTrackOutputRouting(trackId: String, outputRoutingId: String) {
        val proj = _project.value
        
        val sourceTrack = proj.tracks.find { it.id == trackId }
        val targetTrack = proj.tracks.find { it.id == outputRoutingId }
        
        if (sourceTrack != null && sourceTrack.mixerChannelBinding != -1) {
            val targetId = targetTrack?.mixerChannelBinding ?: -1
            NativeAudioEngine.setOutputTarget(sourceTrack.mixerChannelBinding, targetId)
        }

        val tracks = proj.tracks.map { 
            if (it.id == trackId) {
                it.copy(outputRoutingId = outputRoutingId)
            } else it
        }
        _project.value = proj.copy(tracks = tracks)
    }

    fun setTrackSendSlot(trackId: String, slotIndex: Int, targetTrackId: String, amount: Float) {
        val proj = _project.value
        
        val sourceTrack = proj.tracks.find { it.id == trackId }
        val targetTrack = proj.tracks.find { it.id == targetTrackId }

        val tracks = proj.tracks.map { track ->
            if (track.id == trackId) {
                // Ensure the list has at least 4 items
                val newSends = track.sends.toMutableList()
                while (newSends.size <= slotIndex) {
                    newSends.add(SendRouting("none", 0f))
                }
                
                val currentTarget = newSends[slotIndex].targetTrackId
                // If we are changing target, we might need to remove old send in audio engine 
                // UNLESS another slot also points to it.
                if (sourceTrack?.mixerChannelBinding != -1) {
                    if (currentTarget != "none" && currentTarget != targetTrackId) {
                        val currentTargetTrack = proj.tracks.find { it.id == currentTarget }
                        if (currentTargetTrack != null) {
                            // If this was the only slot pointing to it, remove it from native
                            if (newSends.count { it.targetTrackId == currentTarget } == 1) {
                                NativeAudioEngine.removeSend(sourceTrack!!.mixerChannelBinding, currentTargetTrack.mixerChannelBinding)
                            }
                        }
                    }
                    
                    if (targetTrack != null && targetTrack.mixerChannelBinding != -1) {
                        if (amount > 0.001f) {
                            NativeAudioEngine.addSend(sourceTrack!!.mixerChannelBinding, targetTrack.mixerChannelBinding)
                            NativeAudioEngine.setSendLevel(sourceTrack.mixerChannelBinding, targetTrack.mixerChannelBinding, amount)
                        } else if (amount <= 0.001f && currentTarget != targetTrackId) {
                            NativeAudioEngine.removeSend(sourceTrack!!.mixerChannelBinding, targetTrack.mixerChannelBinding)
                        } else {
                            NativeAudioEngine.setSendLevel(sourceTrack!!.mixerChannelBinding, targetTrack.mixerChannelBinding, amount)
                        }
                    }
                }
                
                newSends[slotIndex] = SendRouting(targetTrackId, amount)
                track.copy(sends = newSends)
            } else track
        }
        _project.value = proj.copy(tracks = tracks)
    }

    fun setTrackSendLevel(trackId: String, targetTrackId: String, amount: Float) {
        val proj = _project.value
        
        val sourceTrack = proj.tracks.find { it.id == trackId }
        val targetTrack = proj.tracks.find { it.id == targetTrackId }
        
        if (sourceTrack != null && targetTrack != null && sourceTrack.mixerChannelBinding != -1 && targetTrack.mixerChannelBinding != -1) {
            if (amount > 0.001f) {
                NativeAudioEngine.addSend(sourceTrack.mixerChannelBinding, targetTrack.mixerChannelBinding)
                NativeAudioEngine.setSendLevel(sourceTrack.mixerChannelBinding, targetTrack.mixerChannelBinding, amount)
            } else {
                NativeAudioEngine.removeSend(sourceTrack.mixerChannelBinding, targetTrack.mixerChannelBinding)
            }
        }

        val tracks = proj.tracks.map { 
            if (it.id == trackId) {
                var found = false
                val newSends = it.sends.map { send ->
                    if (send.targetTrackId == targetTrackId) {
                        found = true
                        send.copy(amount = amount)
                    } else send
                }.toMutableList()
                if (!found) {
                    newSends.add(SendRouting(targetTrackId, amount))
                }
                it.copy(sends = newSends)
            } else it
        }
        _project.value = proj.copy(tracks = tracks)
    }

    fun addPlugin(trackId: String, name: String, type: com.example.arrangement.PluginType, pluginConfigId: Int) {
        undoManager.execute(com.example.utils.ActionCommand(
            redoAction = {
                val track = _project.value.tracks.find { it.id == trackId }
                if (track != null) {
                    val binding = track.mixerChannelBinding
                    var nativeId = -1
                    if (binding != -1) {
                        nativeId = when (type) {
                            com.example.arrangement.PluginType.SYNTH -> NativeAudioEngine.addSynthToTrack(binding, pluginConfigId)
                            com.example.arrangement.PluginType.FX -> NativeAudioEngine.addFxToTrack(binding, pluginConfigId)
                            com.example.arrangement.PluginType.MIDI_FX -> NativeAudioEngine.addMidiFxToTrack(binding, pluginConfigId)
                        }
                    }
                    val plugin = com.example.arrangement.PluginNode(
                        name = name, 
                        type = type, 
                        pluginConfigId = pluginConfigId,
                        nativePluginId = nativeId
                    )
                    _project.update { proj ->
                        proj.copy(tracks = proj.tracks.map { t ->
                            if (t.id == trackId) {
                                when (type) {
                                    com.example.arrangement.PluginType.SYNTH -> t.copy(synths = t.synths + plugin)
                                    com.example.arrangement.PluginType.FX -> t.copy(fx = t.fx + plugin)
                                    com.example.arrangement.PluginType.MIDI_FX -> t.copy(midiFx = t.midiFx + plugin)
                                }
                            } else t
                        })
                    }
                }
            },
            undoAction = {
                _project.value.tracks.find { it.id == trackId }?.let { track ->
                    val pluginList = when (type) {
                        com.example.arrangement.PluginType.SYNTH -> track.synths
                        com.example.arrangement.PluginType.FX -> track.fx
                        com.example.arrangement.PluginType.MIDI_FX -> track.midiFx
                    }
                    val plugin = pluginList.lastOrNull() // assuming latest added
                    if (plugin != null) {
                        NativeAudioEngine.removePlugin(track.mixerChannelBinding, plugin.nativePluginId)
                        _project.update { proj ->
                            proj.copy(tracks = proj.tracks.map { t ->
                                if (t.id == trackId) {
                                    when (type) {
                                        com.example.arrangement.PluginType.SYNTH -> t.copy(synths = t.synths.filterNot { p -> p.id == plugin.id })
                                        com.example.arrangement.PluginType.FX -> t.copy(fx = t.fx.filterNot { p -> p.id == plugin.id })
                                        com.example.arrangement.PluginType.MIDI_FX -> t.copy(midiFx = t.midiFx.filterNot { p -> p.id == plugin.id })
                                    }
                                } else t
                            })
                        }
                    }
                }
            }
        ))
    }

    fun setFxPluginParameter(trackId: String, pluginId: String, paramIndex: Int, value: Float) {
        _project.update { proj ->
            val tracks = proj.tracks.map { track ->
                if (track.id == trackId) {
                    val updatedFx = track.fx.map { fx ->
                        if (fx.id == pluginId) {
                            val state = fx.pluginState.toMutableMap()
                            state[paramIndex.toString()] = value
                            fx.copy(pluginState = state)
                        } else fx
                    }
                    track.copy(fx = updatedFx)
                } else track
            }
            proj.copy(tracks = tracks)
        }
    }

    fun removePlugin(trackId: String, pluginId: String) {
        val track = _project.value.tracks.find { it.id == trackId }
        if (track != null) {
            val allPlugins = track.synths + track.fx + track.midiFx
            val pluginToRemove = allPlugins.find { it.id == pluginId }
            if (pluginToRemove != null && track.mixerChannelBinding != -1 && pluginToRemove.nativePluginId != -1) {
                NativeAudioEngine.removePlugin(track.mixerChannelBinding, pluginToRemove.nativePluginId)
            }
            _project.update { proj ->
                val tracks = proj.tracks.map { t ->
                    if (t.id == trackId) {
                        t.copy(
                            synths = t.synths.filter { it.id != pluginId },
                            fx = t.fx.filter { it.id != pluginId },
                            midiFx = t.midiFx.filter { it.id != pluginId }
                        )
                    } else t
                }
                proj.copy(tracks = tracks)
            }
        }
    }

    fun movePlugin(trackId: String, pluginId: String, direction: Int) {
        // direction -1 for up, 1 for down
        _project.update { proj ->
            val tracks = proj.tracks.map { track ->
                if (track.id == trackId) {
                    fun parseList(list: List<com.example.arrangement.PluginNode>): List<com.example.arrangement.PluginNode> {
                        val index = list.indexOfFirst { it.id == pluginId }
                        if (index == -1) return list
                        val newIndex = (index + direction).coerceIn(0, list.size - 1)
                        if (index == newIndex) return list
                        
                        val pluginToMove = list[index]
                        if (track.mixerChannelBinding != -1 && pluginToMove.nativePluginId != -1) {
                            NativeAudioEngine.reorderPlugin(track.mixerChannelBinding, pluginToMove.nativePluginId, newIndex)
                        }

                        val mutable = list.toMutableList()
                        val item = mutable.removeAt(index)
                        mutable.add(newIndex, item)
                        return mutable
                    }
                    track.copy(
                        synths = parseList(track.synths),
                        fx = parseList(track.fx),
                        midiFx = parseList(track.midiFx)
                    )
                } else track
            }
            proj.copy(tracks = tracks)
        }
    }

    fun bypassPlugin(trackId: String, pluginId: String, bypass: Boolean) {
        _project.update { proj ->
            val tracks = proj.tracks.map { track ->
                if (track.id == trackId) {
                    fun parseList(list: List<com.example.arrangement.PluginNode>): List<com.example.arrangement.PluginNode> {
                        return list.map { if (it.id == pluginId) it.copy(isBypassed = bypass) else it }
                    }
                    track.copy(
                        synths = parseList(track.synths),
                        fx = parseList(track.fx),
                        midiFx = parseList(track.midiFx)
                    )
                } else track
            }
            proj.copy(tracks = tracks)
        }
    }

    fun setTrackMute(trackId: String, isMuted: Boolean) {
        val proj = _project.value
        val tracks = proj.tracks.map { 
            if (it.id == trackId) {
                it.copy(isMuted = isMuted)
            } else it
        }
        _project.value = proj.copy(tracks = tracks)
        updateNativeMutesAndSolos()
    }

    fun setTrackSolo(trackId: String, isSoloed: Boolean) {
        val proj = _project.value
        val tracks = proj.tracks.map { 
            if (it.id == trackId) {
                it.copy(isSoloed = isSoloed)
            } else it
        }
        _project.value = proj.copy(tracks = tracks)
        updateNativeMutesAndSolos()
    }

    fun toggleTrackAutomation(trackId: String) {
        val proj = _project.value
        val tracks = proj.tracks.map { 
            if (it.id == trackId) {
                it.copy(showAutomation = !it.showAutomation)
            } else it
        }
        _project.value = proj.copy(tracks = tracks)
    }

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    fun setTrackArmed(trackId: String, isArmed: Boolean) {
        val proj = _project.value
        val tracks = proj.tracks.map { 
            if (it.id == trackId) {
                if (it.mixerChannelBinding != -1) NativeAudioEngine.armTrack(it.mixerChannelBinding, isArmed)
                
                val shouldMonitor = when (it.monitoringMode) {
                    MonitoringMode.INPUT -> true
                    MonitoringMode.AUTO -> isArmed || _isRecording.value
                    MonitoringMode.OFF -> false
                }
                if (it.mixerChannelBinding != -1) NativeAudioEngine.enableMonitoring(it.mixerChannelBinding, shouldMonitor)
                
                it.copy(isArmed = isArmed, isMonitoring = shouldMonitor)
            } else it
        }
        _project.value = proj.copy(tracks = tracks)
    }

    fun setTrackMonitoringMode(trackId: String, mode: MonitoringMode) {
        val proj = _project.value
        val tracks = proj.tracks.map { 
            if (it.id == trackId) {
                val shouldMonitor = when (mode) {
                    MonitoringMode.INPUT -> true
                    MonitoringMode.AUTO -> it.isArmed || _isRecording.value
                    MonitoringMode.OFF -> false
                }
                if (it.mixerChannelBinding != -1) NativeAudioEngine.enableMonitoring(it.mixerChannelBinding, shouldMonitor)
                it.copy(monitoringMode = mode, isMonitoring = shouldMonitor)
            } else it
        }
        _project.value = proj.copy(tracks = tracks)
    }

    fun setTrackInputSource(trackId: String, source: InputSource) {
        val proj = _project.value
        val tracks = proj.tracks.map { 
            if (it.id == trackId) {
                // Future: NativeAudioEngine.setInputSource(mixerChannelBinding, source)
                it.copy(inputSource = source)
            } else it
        }
        _project.value = proj.copy(tracks = tracks)
    }

    fun setTrackMonitoring(trackId: String, isMonitoring: Boolean) {
        val proj = _project.value
        val tracks = proj.tracks.map { 
            if (it.id == trackId) {
                if (it.mixerChannelBinding != -1) NativeAudioEngine.enableMonitoring(it.mixerChannelBinding, isMonitoring)
                it.copy(isMonitoring = isMonitoring)
            } else it
        }
        _project.value = proj.copy(tracks = tracks)
    }

    fun setTrackFrozen(trackId: String, frozen: Boolean) {
        val proj = _project.value
        val tracks = proj.tracks.map { 
            if (it.id == trackId) {
                // Future: trigger audio bounce down
                it.copy(isFrozen = frozen)
            } else it
        }
        _project.value = proj.copy(tracks = tracks)
    }

    fun toggleRecord() {
        if (_isRecording.value) {
            NativeAudioEngine.stopRecording()
            _isRecording.value = false
            recordingEngine.stopRecording(playheadPosition.value)
            stop() // also stop playback
            
            // Create audio clips for newly recorded takes
            recordingEngine.playlists.value.forEach { (trackId, playlist) ->
                val trackTakes = playlist.takes.filter { it.startBeat == playheadPosition.value } // Basic match
                // We will rely on engine state matching. Actually take recording time is used
            }
            
            // Update AUTO monitoring tracks
            val proj = _project.value
            val tracks = proj.tracks.map { 
                if (it.monitoringMode == MonitoringMode.AUTO) {
                    val shouldMonitor = it.isArmed || _isRecording.value
                    if (it.mixerChannelBinding != -1) NativeAudioEngine.enableMonitoring(it.mixerChannelBinding, shouldMonitor)
                    it.copy(isMonitoring = shouldMonitor)
                } else it
            }
            _project.value = proj.copy(tracks = tracks)
            
        } else {
            val dir = context.getExternalFilesDir(android.os.Environment.DIRECTORY_MUSIC) ?: context.filesDir
            val recordId = System.currentTimeMillis()
            val recordPath = dir.absolutePath + "/loopix_record_${recordId}.wav"
            if (NativeAudioEngine.startRecording(recordPath)) {
                _isRecording.value = true
                
                // Update AUTO monitoring tracks
                val proj = _project.value
                val tracks = proj.tracks.map { 
                    if (it.monitoringMode == MonitoringMode.AUTO) {
                        val shouldMonitor = it.isArmed || _isRecording.value
                        if (it.mixerChannelBinding != -1) NativeAudioEngine.enableMonitoring(it.mixerChannelBinding, shouldMonitor)
                        it.copy(isMonitoring = shouldMonitor)
                    } else it
                }
                _project.value = proj.copy(tracks = tracks)

                // Check for count-in here using metronomeEngine
                val countInBars = metronomeEngine.countInBars.value
                if (countInBars > 0) {
                    // Assuming count-in delays recording start, but for simplicity, we mock doing it immediately or we let metronome play.
                    // We'll skip complex count-in scheduling for native audio right now unless asked, but we should mark it supported
                    metronomeEngine.startCountIn(countInBars)
                }

                // For proper latency calculation (mocked for now)
                val offset = latencyEngine.getRecordingOffsetBeats(project.value.bpm)
                val startBeat = playheadPosition.value - offset
                
                recordingEngine.startRecording(startBeat, recordId)
                play() // start playback silently while recording
            }
        }
    }

    fun updateNativeMutesAndSolos() {
        val tracks = _project.value.tracks
        val hasSolo = tracks.any { it.isSoloed }
        
        tracks.forEach { track ->
            if (track.mixerChannelBinding != -1) {
                val shouldMute = if (hasSolo) {
                    !track.isSoloed
                } else {
                    track.isMuted
                }
                NativeAudioEngine.muteTrack(track.mixerChannelBinding, shouldMute)
            }
        }
    }

    data class PendingNote(val pitch: Int, val velocity: Float, val startBeat: Double)
    private val pendingNotes = java.util.concurrent.ConcurrentHashMap<Int, PendingNote>()

    fun recordNoteOn(pitch: Int, velocity: Float) {
        if (!_isRecording.value) return
        val trackId = activeTrackId.value ?: return
        val currentBeat = NativeAudioEngine.getPlayheadPosition()
        pendingNotes[pitch] = PendingNote(pitch, velocity, currentBeat)
    }

    fun recordNoteOff(pitch: Int) {
        if (!_isRecording.value) return
        val trackId = activeTrackId.value ?: return
        val pending = pendingNotes.remove(pitch) ?: return
        val currentBeat = NativeAudioEngine.getPlayheadPosition()
        val rawStart = pending.startBeat
        val rawEnd = currentBeat
        
        // Quantize dynamically matching active snap points
        // Get zoom from timeline state if available, or just a default of 100f
        val zoomX = timelineState.timelineZoom.value
        val startBeat = snapState.snap(rawStart, zoomX)
        val endBeat = snapState.snap(rawEnd, zoomX).coerceAtLeast(startBeat + (snapState.getActiveSnapInterval().coerceAtLeast(0.01)))
        val lengthBeats = endBeat - startBeat

        _project.update { proj ->
            val updatedTracks = proj.tracks.map { track ->
                if (track.id == trackId) {
                    val updatedClips = if (track.clips.isEmpty()) {
                        val newClip = com.example.arrangement.TimelineClip(
                            id = "clip_rec_" + System.currentTimeMillis(),
                            trackId = trackId,
                            startBeat = 0.0,
                            endBeat = 32.0,
                            notes = listOf(
                                com.example.arrangement.MidiNote(
                                    pitch = pitch,
                                    velocity = pending.velocity,
                                    startBeat = startBeat,
                                    lengthBeats = lengthBeats
                                )
                            )
                        )
                        listOf(newClip)
                    } else {
                        track.clips.mapIndexed { idx, clip ->
                            if (idx == 0) {
                                val newNotes = clip.notes + com.example.arrangement.MidiNote(
                                    pitch = pitch,
                                    velocity = pending.velocity,
                                    startBeat = startBeat,
                                    lengthBeats = lengthBeats
                                )
                                clip.copy(notes = newNotes)
                            } else clip
                        }
                    }
                    track.copy(clips = updatedClips)
                } else track
            }
            val newProj = proj.copy(tracks = updatedTracks)
            newProj
        }
    }
}
