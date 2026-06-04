package com.example.performance

import androidx.compose.ui.graphics.Color
import com.example.arrangement.ArrangementEngine
import com.example.arrangement.DawProject
import com.example.arrangement.TrackType
import com.example.audio.NativeAudioEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

enum class QuantizationMode(val beats: Double, val label: String) {
    NONE(0.0, "None"),
    BEAT_1_16(0.25, "1/16"),
    BEAT_1_8(0.5, "1/8"),
    BEAT_1_4(1.0, "1/4"), // 1 beat
    BAR(4.0, "1 Bar")       // 1 bar (4 beats)
}

enum class ClipPlayState {
    STOPPED, QUEUED, PLAYING
}

data class PerformanceClip(
    val id: String = UUID.randomUUID().toString(),
    val trackId: String,
    val name: String = "Clip",
    val color: Color,
    val isAudio: Boolean = true,
    val lengthBeats: Double = 4.0,
    val loopMode: Boolean = true
)

data class PerformanceScene(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Scene",
    val clips: Map<String, PerformanceClip> = emptyMap() // Map Track ID to Clip
)

class PerformanceEngine(private val arrangementEngine: ArrangementEngine) {
    
    private val _scenes = MutableStateFlow<List<PerformanceScene>>(emptyList())
    val scenes: StateFlow<List<PerformanceScene>> = _scenes.asStateFlow()
    
    // TrackId -> ClipId
    private val _activeClips = MutableStateFlow<Map<String, String>>(emptyMap())
    val activeClips: StateFlow<Map<String, String>> = _activeClips.asStateFlow()
    
    // TrackId -> ClipId
    private val _queuedClips = MutableStateFlow<Map<String, String>>(emptyMap())
    val queuedClips: StateFlow<Map<String, String>> = _queuedClips.asStateFlow()

    private val _quantizationMode = MutableStateFlow(QuantizationMode.BAR)
    val quantizationMode: StateFlow<QuantizationMode> = _quantizationMode.asStateFlow()

    private val _bpm = MutableStateFlow(120.0f)
    val bpm: StateFlow<Float> = _bpm.asStateFlow()
    
    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()
    
    // Live XY Pad
    private val _filterCutoff = MutableStateFlow(1f)
    val filterCutoff: StateFlow<Float> = _filterCutoff.asStateFlow()
    
    private val _filterResonance = MutableStateFlow(0f)
    val filterResonance: StateFlow<Float> = _filterResonance.asStateFlow()

    init {
        _scenes.update {
            listOf(
                PerformanceScene(name = "Intro"),
                PerformanceScene(name = "Verse 1"),
                PerformanceScene(name = "Chorus"),
                PerformanceScene(name = "Drop"),
                PerformanceScene(name = "Outro"),
                PerformanceScene(name = "Bridge"),
                PerformanceScene(name = "Build"),
                PerformanceScene(name = "Ending")
            )
        }
    }

    fun setQuantizationMode(mode: QuantizationMode) {
        _quantizationMode.value = mode
        NativeAudioEngine.setQuantization(mode.beats)
    }

    fun setBpm(bpm: Float) {
        _bpm.value = bpm
        // propagated via arrangementEngine / transport usually
    }

    fun addClipToScene(sceneId: String, trackId: String, clip: PerformanceClip) {
        val track = arrangementEngine.project.value.tracks.find { it.id == trackId }
        val intTrackId = track?.mixerChannelBinding ?: 0
        val intClipId = clip.id.hashCode()
        
        // Setup a simple built-in sequence just to prove it triggers DSP
        val notes = mutableListOf<Float>()
        if (clip.name == "Beat A") {
            // Kick on 0, 1, 2, 3
            notes.addAll(listOf(0f, 0.25f, 36f, 1f, 1f, 1.25f, 36f, 1f, 2f, 2.25f, 36f, 1f, 3f, 3.25f, 36f, 1f))
            // Snare on 1, 3
            notes.addAll(listOf(1f, 1.1f, 38f, 1f, 3f, 3.1f, 38f, 1f))
            // Hats
            for (i in 0 until 16) {
                notes.addAll(listOf(i * 0.25f, (i * 0.25f) + 0.1f, 42f, 0.6f))
            }
        } else if (clip.name == "Beat B") {
            notes.addAll(listOf(0f, 0.25f, 36f, 1f, 1.5f, 1.75f, 36f, 1f, 2f, 2.25f, 36f, 1f, 2.5f, 2.75f, 36f, 1f, 3f, 3.25f, 36f, 1f))
            notes.addAll(listOf(1f, 1.25f, 38f, 1f, 3f, 3.25f, 38f, 1f))
        } else if (clip.name == "Bassline") {
            notes.addAll(listOf(0f, 0.25f, 24f, 1f, 0.25f, 0.5f, 24f, 1f, 1.5f, 1.75f, 24f, 1f, 2f, 2.5f, 27f, 1f, 3.75f, 4.0f, 22f, 1f))
        } else if (clip.name == "Arp Melody") {
            notes.addAll(listOf(0f, 0.5f, 60f, 0.8f, 1f, 1.5f, 63f, 0.8f, 2f, 2.5f, 67f, 0.8f, 3f, 3.5f, 63f, 0.8f))
        }
        
        NativeAudioEngine.addPerformanceMidiClip(intClipId, intTrackId, clip.lengthBeats, notes.toFloatArray())
        
        _scenes.update { list ->
            list.map { scene ->
                if (scene.id == sceneId) {
                    val newClips = scene.clips.toMutableMap()
                    newClips[trackId] = clip
                    scene.copy(clips = newClips)
                } else scene
            }
        }
    }
    
    fun removeClipFromScene(sceneId: String, trackId: String) {
        _scenes.update { list ->
            list.map { scene ->
                if (scene.id == sceneId) {
                    val newClips = scene.clips.toMutableMap()
                    newClips.remove(trackId)
                    scene.copy(clips = newClips)
                } else scene
            }
        }
    }

    fun launchClip(trackId: String, clipId: String) {
        val track = arrangementEngine.project.value.tracks.find { it.id == trackId }
        val intTrackId = track?.mixerChannelBinding ?: 0
        val intClipId = clipId.hashCode() // simplisitc id mapping for now since native takes int (in a real app, map UUIDs properly)
        NativeAudioEngine.launchClip(intTrackId, intClipId)
        
        val q = _quantizationMode.value
        if (q == QuantizationMode.NONE || !arrangementEngine.isPlaying.value) {
            _activeClips.update { it + (trackId to clipId) }
            _queuedClips.update { it - trackId }
            if (!arrangementEngine.isPlaying.value) {
                arrangementEngine.play()
            }
        } else {
            _queuedClips.update { it + (trackId to clipId) }
        }
    }

    fun stopTrack(trackId: String) {
        val track = arrangementEngine.project.value.tracks.find { it.id == trackId }
        val intTrackId = track?.mixerChannelBinding ?: 0
        NativeAudioEngine.stopTrack(intTrackId)
        
        val q = _quantizationMode.value
        if (q == QuantizationMode.NONE || !arrangementEngine.isPlaying.value) {
            _activeClips.update { it - trackId }
            _queuedClips.update { it - trackId }
        } else {
            _queuedClips.update { it + (trackId to "STOP") }
        }
    }
    
    fun stopAllClips() {
        NativeAudioEngine.stopAllClips()
        arrangementEngine.project.value.tracks.forEach { stopTrack(it.id) }
    }

    fun launchScene(sceneId: String) {
        val scene = _scenes.value.find { it.id == sceneId } ?: return
        val projectTracks = arrangementEngine.project.value.tracks
        
        projectTracks.forEach { track ->
            val clip = scene.clips[track.id]
            if (clip != null) {
                launchClip(track.id, clip.id)
            } else {
                stopTrack(track.id)
            }
        }
    }

    // Call this roughly on UI thread interval to simulate quantized trigger syncing
    fun updatePlayhead(currentBeat: Double) {
        val q = _quantizationMode.value.beats
        if (q > 0) {
            val modulo = currentBeat % q
            // Safe window to trigger
            if (modulo < 0.1 || modulo > q - 0.1) {
                flushQueue()
            }
        }
    }

    private fun flushQueue() {
        val queued = _queuedClips.value
        if (queued.isNotEmpty()) {
            _activeClips.update { active ->
                val newActive = active.toMutableMap()
                queued.forEach { (trackId, clipId) ->
                    if (clipId == "STOP") {
                        newActive.remove(trackId)
                    } else {
                        newActive[trackId] = clipId
                    }
                }
                newActive
            }
            _queuedClips.value = emptyMap()
        }
    }

    fun toggleRecording() {
        _isRecording.value = !_isRecording.value
    }

    fun updateXYPad(x: Float, y: Float) {
        val clampX = x.coerceIn(0f, 1f)
        val clampY = y.coerceIn(0f, 1f)
        _filterCutoff.value = clampX
        _filterResonance.value = clampY
        
        NativeAudioEngine.setPerformanceXY(clampX, clampY)
    }
}
