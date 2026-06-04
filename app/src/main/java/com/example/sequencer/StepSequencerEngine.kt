package com.example.sequencer

import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

data class DrumSample(
    val id: String = UUID.randomUUID().toString(),
    var name: String,
    var color: Color,
    val midiPitch: Int = 36,
    val isDummy: Boolean = false
)

data class SequencerStep(
    val id: String = UUID.randomUUID().toString(),
    var sampleId: String,
    var beat: Double,    // Position inside the pattern
    var velocity: Float = 1.0f,
    var pan: Float = 0.5f,
    var pich: Float = 1.0f
)

data class SequencerPattern(
    val id: String = UUID.randomUUID().toString(),
    var name: String = "Pattern 1",
    var color: Color = Color.Cyan,
    var lengthBeats: Double = 4.0, // 1 Bar by default (4/4)
    var steps: List<SequencerStep> = emptyList()
)

class StepSequencerEngine(private val arrangementEngine: com.example.arrangement.ArrangementEngine? = null) {
    private val _samples = MutableStateFlow<List<DrumSample>>(emptyList())
    val samples: StateFlow<List<DrumSample>> = _samples.asStateFlow()

    private val _activeClipId = MutableStateFlow<String?>(null)
    val activeClipId: StateFlow<String?> = _activeClipId.asStateFlow()

    val activeClipNotes: StateFlow<List<com.example.arrangement.MidiNote>> = MutableStateFlow(emptyList()) // We will derive this, ideally from Flow, but since it's just a ref, we can just proxy it in UI or use a Flow map. Wait, let's keep it simple.

    // proxy via flow mapping in UI, but we can expose activeClip
    val activeClip = arrangementEngine?.project?.let { projectFlow ->
        kotlinx.coroutines.flow.combine(projectFlow, _activeClipId) { proj, id ->
            if (id == null) return@combine null
            proj.tracks.flatMap { it.clips }.find { it.id == id }
        }
    }

    fun openClip(clip: com.example.arrangement.TimelineClip) {
        _activeClipId.value = clip.id
    }
    
    fun closeClip() {
        _activeClipId.value = null
    }

    fun initDefaultKit() {
        val defaultSamples = listOf(
            DrumSample(id = "36", name = "Kick 1", color = Color(0xFFFF5252), midiPitch = 36),
            DrumSample(id = "38", name = "Snare 1", color = Color(0xFF448AFF), midiPitch = 38),
            DrumSample(id = "39", name = "Clap 1", color = Color(0xFF18FFFF), midiPitch = 39),
            DrumSample(id = "42", name = "Hat Closed", color = Color(0xFFFFE082), midiPitch = 42),
            DrumSample(id = "46", name = "Hat Open", color = Color(0xFFFFD54F), midiPitch = 46),
            DrumSample(id = "50", name = "Tom Hi", color = Color(0xFF69F0AE), midiPitch = 50),
            DrumSample(id = "47", name = "Tom Mid", color = Color(0xFF69F0AE), midiPitch = 47),
            DrumSample(id = "43", name = "Tom Low", color = Color(0xFF69F0AE), midiPitch = 43)
        )
        _samples.value = defaultSamples
    }

    fun toggleStep(clipId: String, midiPitch: Int, beat: Double, lengthBeats: Double = 0.25) {
        if (arrangementEngine == null) return
        val proj = arrangementEngine.project.value
        var foundTrackId: String? = null
        var foundClip: com.example.arrangement.TimelineClip? = null
        for (track in proj.tracks) {
            val c = track.clips.find { it.id == clipId }
            if (c != null) {
                foundTrackId = track.id
                foundClip = c
                break
            }
        }
        if (foundClip == null || foundTrackId == null) return

        val existingNote = foundClip.notes.find { it.pitch == midiPitch && kotlin.math.abs(it.startBeat - beat) < 0.01 }
        val newNotes = if (existingNote != null) {
            foundClip.notes - existingNote
        } else {
            foundClip.notes + com.example.arrangement.MidiNote(pitch = midiPitch, startBeat = beat, lengthBeats = lengthBeats)
        }

        arrangementEngine.updateClipNotes(clipId, newNotes)
    }
}
