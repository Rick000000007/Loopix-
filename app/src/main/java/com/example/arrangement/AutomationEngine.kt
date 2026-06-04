package com.example.arrangement

import android.util.Log
import com.example.audio.NativeAudioEngine
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

class AutomationEngine(
    private val arrangementEngine: ArrangementEngine
) {
    private val _clips = MutableStateFlow<List<AutomationClip>>(emptyList())
    val clips: StateFlow<List<AutomationClip>> = _clips.asStateFlow()

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var automationJob: Job? = null
    
    // Recording state
    var isRecording = false
    var recordTarget: AutomationTarget? = null
    private var activeRecordClip: AutomationClip? = null

    init {
        startPlaybackLoop()
    }

    private fun startPlaybackLoop() {
        automationJob = scope.launch {
            arrangementEngine.playheadPosition.collect { playheadBeat ->
                if (arrangementEngine.isPlaying.value) {
                    processAutomation(playheadBeat)
                }
            }
        }
    }



    private fun processAutomation(playheadBeat: Double) {
        // Automation evaluation moved to native C++ engine.
    }

    private fun parseTrackId(trackId: String): Int {
        if (trackId == "master") return -1
        return trackId.toIntOrNull() ?: -1
    }

    private fun dispatchValue(target: AutomationTarget, value: Float) {
        val intTrackId = parseTrackId(target.trackId)
        if (intTrackId == -1 && target.trackId != "master") return
        
        when (target.targetType) {
            TargetType.VOLUME -> {
                if (intTrackId == -1) NativeAudioEngine.setMasterVolume(value)
                else NativeAudioEngine.setTrackVolume(intTrackId, value)
            }
            TargetType.PAN -> {
                if (intTrackId == -1) NativeAudioEngine.setMasterMono(value < 0.5f) // example, or master pan if available
                else NativeAudioEngine.setTrackPan(intTrackId, value * 2f - 1f)
            }
            TargetType.SYNTH_CUTOFF -> NativeAudioEngine.setSynthCutoff(intTrackId, 20f + value * 19980f)
            TargetType.SYNTH_RESONANCE -> NativeAudioEngine.setSynthResonance(intTrackId, value)
            TargetType.FX_PARAM -> {} // Live FX param dispatch is handled directly by UI callbacks if needed, or we implement NativeAudioEngine.setFxParameter
            TargetType.MUTE -> NativeAudioEngine.muteTrack(intTrackId, value > 0.5f)
            TargetType.SEND_LEVEL -> {
                val sendDestId = target.pluginId?.toIntOrNull() ?: 0
                NativeAudioEngine.setSendLevel(intTrackId, sendDestId, value)
            }
        }
    }

    fun addClip(clip: AutomationClip) {
        arrangementEngine.undoManager.execute(com.example.utils.ActionCommand(
            redoAction = {
                val list = _clips.value.toMutableList()
                list.add(clip)
                _clips.value = list
                syncClipToNative(clip)
            },
            undoAction = {
                removeClipNative(clip)
                _clips.value = _clips.value.filter { it.id != clip.id }
            }
        ))
    }

    private fun removeClipNative(clip: AutomationClip) {
        val intTrackId = parseTrackId(clip.target.trackId)
        if (intTrackId == -1 && clip.target.trackId != "master") return
        val targetId = resolveNativeTargetId(clip.target)
        clip.points.forEach { p ->
            val absoluteBeat = clip.startBeat + p.time
            NativeAudioEngine.removeAutomationPoint(intTrackId, targetId, absoluteBeat)
        }
    }

    fun removeClip(clipId: String) {
        val clip = _clips.value.find { it.id == clipId } ?: return
        arrangementEngine.undoManager.execute(com.example.utils.ActionCommand(
            redoAction = {
                removeClipNative(clip)
                _clips.value = _clips.value.filter { it.id != clipId }
            },
            undoAction = {
                val list = _clips.value.toMutableList()
                list.add(clip)
                _clips.value = list
                syncClipToNative(clip)
            }
        ))
    }
    
    fun updateClip(clip: AutomationClip) {
        val oldClip = _clips.value.find { it.id == clip.id } ?: return
        arrangementEngine.undoManager.execute(com.example.utils.ActionCommand(
            redoAction = {
                removeClipNative(oldClip)
                val list = _clips.value.toMutableList()
                val index = list.indexOfFirst { it.id == clip.id }
                if (index != -1) {
                    list[index] = clip
                } else {
                    list.add(clip)
                }
                _clips.value = list
                syncClipToNative(clip)
            },
            undoAction = {
                removeClipNative(clip)
                val list = _clips.value.toMutableList()
                val index = list.indexOfFirst { it.id == oldClip.id }
                if (index != -1) {
                    list[index] = oldClip
                } else {
                    list.add(oldClip)
                }
                _clips.value = list
                syncClipToNative(oldClip)
            }
        ))
    }

    private fun syncClipToNative(clip: AutomationClip) {
        val intTrackId = parseTrackId(clip.target.trackId)
        if (intTrackId == -1 && clip.target.trackId != "master") return
        val targetId = resolveNativeTargetId(clip.target)
        val clipDuration = clip.endBeat - clip.startBeat

        clip.points.forEach { p ->
            // Skip points outside the clip boundary
            if (p.time < 0.0 || p.time > clipDuration) return@forEach

            val absoluteBeat = clip.startBeat + p.time
            NativeAudioEngine.setAutomationPoint(intTrackId, targetId, absoluteBeat, p.value, p.tension)
        }
    }

    private fun resolveNativeTargetId(target: AutomationTarget): Int {
        if (target.targetType == TargetType.FX_PARAM) {
            val fxIdx = if (target.fxIndex != -1) target.fxIndex else {
                var idx = -1
                val track = arrangementEngine.project.value.tracks.find { it.id == target.trackId }
                if (track != null) {
                    idx = track.fx.indexOfFirst { it.id == target.pluginId }
                }
                idx
            }
            if (fxIdx != -1) {
                return 100000 + fxIdx * 1000 + target.paramIndex
            }
            return 10 + target.paramIndex // Fallback legacy offset
        } else if (target.targetType == TargetType.SEND_LEVEL) {
            val sendDestId = target.pluginId?.toIntOrNull() ?: 0
            return 200000 + sendDestId
        }
        return target.targetType.ordinal
    }

    fun loadClips(loadedClips: List<AutomationClip>) {
        _clips.value = loadedClips
        // Sync to native engine
        loadedClips.forEach { syncClipToNative(it) }
    }
    fun onParameterChangedLive(target: AutomationTarget, value: Float) {
        dispatchValue(target, value)

        if (isRecording && arrangementEngine.isPlaying.value) {
            val playheadBeat = arrangementEngine.playheadPosition.value
            if (activeRecordClip?.target != target) {
                activeRecordClip = AutomationClip(
                    target = target,
                    startBeat = playheadBeat,
                    endBeat = playheadBeat + 0.1,
                    points = listOf(AutomationPoint(0.0, value))
                )
                addClip(activeRecordClip!!)
            } else {
                val clip = activeRecordClip!!
                val relBeat = playheadBeat - clip.startBeat
                val list = clip.points.toMutableList()
                list.add(AutomationPoint(relBeat, value))
                clip.endBeat = playheadBeat
                clip.points = list
                updateClip(clip)
            }
        }
    }
    
    fun stopRecording() {
        activeRecordClip = null
    }

    fun shutdown() {
        automationJob?.cancel()
    }
}
