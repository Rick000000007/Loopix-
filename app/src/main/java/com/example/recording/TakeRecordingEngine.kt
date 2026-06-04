package com.example.recording

import android.util.Log
import com.example.arrangement.ArrangementEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

data class RecordingTake(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val trackId: String,
    val timestamp: Long,
    val filePath: String,
    val startBeat: Double,
    val lengthBeats: Double,
    var isComped: Boolean = false
)

data class TakePlaylist(
    val id: String = UUID.randomUUID().toString(),
    val trackId: String,
    val takes: List<RecordingTake> = emptyList(),
    val activeTakeId: String? = null
)

class TakeRecordingEngine(private val arrangementEngine: ArrangementEngine) {
    private val _playlists = MutableStateFlow<Map<String, TakePlaylist>>(emptyMap())
    val playlists: StateFlow<Map<String, TakePlaylist>> = _playlists.asStateFlow()

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private var currentRecordStartTime: Long = 0
    var currentRecordStartBeat: Double = 0.0
        private set
    
    // Punch in/out
    private val _punchInBeat = MutableStateFlow<Double?>(null)
    val punchInBeat: StateFlow<Double?> = _punchInBeat.asStateFlow()
    
    private val _punchOutBeat = MutableStateFlow<Double?>(null)
    val punchOutBeat: StateFlow<Double?> = _punchOutBeat.asStateFlow()

    fun setPunchIn(beat: Double?) {
        _punchInBeat.value = beat
    }
    
    fun setPunchOut(beat: Double?) {
        _punchOutBeat.value = beat
    }

    fun startRecording(beat: Double, recordId: Long) {
        _isRecording.value = true
        currentRecordStartTime = recordId
        currentRecordStartBeat = beat
        Log.d("TakeRecordingEngine", "Started recording at beat $beat")
    }

    fun stopRecording(currentBeat: Double) {
        if (!_isRecording.value) return
        _isRecording.value = false
        val lengthBeats = currentBeat - currentRecordStartBeat
        
        Log.d("TakeRecordingEngine", "Stopped recording at beat $currentBeat, length: $lengthBeats")
        
        val dir = arrangementEngine.context.getExternalFilesDir(android.os.Environment.DIRECTORY_MUSIC) ?: arrangementEngine.context.filesDir
        val recordPath = dir.absolutePath + "/loopix_record_${currentRecordStartTime}.wav"
        
        val project = arrangementEngine.project.value
        val latencyOffsetBeats = arrangementEngine.latencyEngine.getRecordingOffsetBeats(project.bpm)
        
        // Correct the start beat by subtracting the latency offset (audio arrived later than playhead)
        val correctedStartBeat = (currentRecordStartBeat - latencyOffsetBeats).coerceAtLeast(0.0)
        
        project.tracks.filter { it.isArmed }.forEach { track ->
            val takeCount = (_playlists.value[track.id]?.takes?.size ?: 0) + 1
            val newTake = RecordingTake(
                name = "Take $takeCount",
                trackId = track.id,
                timestamp = currentRecordStartTime,
                filePath = recordPath,
                startBeat = correctedStartBeat,
                lengthBeats = lengthBeats
            )
            
            _playlists.update { current ->
                val playlist = current[track.id] ?: TakePlaylist(trackId = track.id)
                val updatedTakes = playlist.takes + newTake
                current + (track.id to playlist.copy(takes = updatedTakes, activeTakeId = newTake.id))
            }
            
            // Look for existing clip in roughly the same area to group takes (loop recording scenario)
            val existingClip = track.clips.find { 
                kotlin.math.abs(it.startBeat - correctedStartBeat) < 0.5 && 
                kotlin.math.abs((it.endBeat - it.startBeat) - lengthBeats) < 1.0 
            }
            
            if (existingClip != null) {
                // Append take to existing clip
                arrangementEngine.updateProjectState { proj ->
                    val tracks = proj.tracks.map { t ->
                        if (t.id == track.id) {
                            val newClips = t.clips.map { c ->
                                if (c.id == existingClip.id) {
                                    c.copy(
                                        audioTakes = c.audioTakes + newTake.id,
                                        activeTakeId = newTake.id,
                                        filePath = recordPath
                                    )
                                } else c
                            }
                            t.copy(clips = newClips)
                        } else t
                    }
                    proj.copy(tracks = tracks)
                }
            } else {
                // Add new clip to arrangement
                arrangementEngine.addClip(track.id, correctedStartBeat, lengthBeats, recordPath, newTake.id)
            }
        }
    }

    fun setActiveTake(trackId: String, takeId: String) {
        _playlists.update { current ->
            val playlist = current[trackId] ?: return@update current
            current + (trackId to playlist.copy(activeTakeId = takeId))
        }
    }

    fun mergeComp(trackId: String, takeIds: List<String>) {
        Log.d("TakeRecordingEngine", "Comping takes $takeIds on track $trackId")
    }

    fun recoverMissingFiles() {
        Log.d("TakeRecordingEngine", "Scanning for missing audio assets...")
    }
}
