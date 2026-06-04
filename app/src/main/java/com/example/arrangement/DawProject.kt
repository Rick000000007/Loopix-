package com.example.arrangement

import androidx.annotation.Keep
import androidx.compose.ui.graphics.Color
import java.util.UUID

@Keep
enum class InterpolationType {
    STEP, LINEAR, SMOOTH, HOLD
}

@Keep
data class AutomationPoint(
    var time: Double,
    var value: Float,
    var tension: Float = 0.5f // used for curve handles
)

@Keep
enum class TargetType {
    VOLUME, PAN, SYNTH_CUTOFF, SYNTH_RESONANCE, FX_PARAM, MUTE, SEND_LEVEL
}

@Keep
data class AutomationTarget(
    val trackId: String,
    val targetType: TargetType,
    val pluginId: String? = null,
    val paramIndex: Int = 0,
    val fxIndex: Int = -1
)

@Keep
data class AutomationLane(
    val id: String = UUID.randomUUID().toString(),
    val targetParameter: AutomationTarget,
    var points: List<AutomationPoint> = emptyList(),
    var interpolationMode: InterpolationType = InterpolationType.LINEAR,
    var enabled: Boolean = true
)

@Keep
data class AutomationClip(
    val id: String = UUID.randomUUID().toString(),
    val target: AutomationTarget,
    var startBeat: Double,
    var endBeat: Double,
    var points: List<AutomationPoint> = emptyList(),
    var isLooping: Boolean = false
)

@Keep
enum class TrackType {
    SYNTH, AUDIO, DRUM, FX, BUS, RETURN, GROUP, MASTER
}

@Keep
enum class InputSource {
    MICROPHONE, EXTERNAL_INTERFACE, USB_AUDIO, STEREO_INPUT, MONO_INPUT
}

@Keep
enum class MonitoringMode {
    OFF, INPUT, AUTO
}

@Keep
data class SendRouting(
    val targetTrackId: String,
    var amount: Float = 0.0f,
    var isPreFader: Boolean = false,
    var enabled: Boolean = true
)

@Keep
data class MidiNote(
    val id: String = UUID.randomUUID().toString(),
    var pitch: Int, // 0-127
    var velocity: Float = 0.8f,
    var pan: Float = 0.5f,
    var startBeat: Double,
    var lengthBeats: Double,
    var isSelected: Boolean = false
) {
    val endBeat: Double get() = startBeat + lengthBeats
}

@Keep
data class TimelineClip(
    val id: String = UUID.randomUUID().toString(),
    var name: String = "Clip",
    var startBeat: Double = 0.0,
    var endBeat: Double = 4.0,
    var trackId: String,
    var clipOffset: Double = 0.0,
    var isLooping: Boolean = false,
    var loopLength: Double = 4.0,
    var notes: List<MidiNote> = emptyList(),
    
    // Audio Take and Comping Support
    var isAudio: Boolean = false,
    var audioTakes: List<String> = emptyList(), // IDs linking to RecordingTakes
    var activeTakeId: String? = null,
    var filePath: String? = null, // Path for single audio file (if not multi-take)
    
    // Waveform and Fade edits (Non-Destructive)
    var fadeInLengthBeats: Double = 0.0,
    var fadeOutLengthBeats: Double = 0.0,
    var splitStartBeat: Double = 0.0,
    var splitEndBeat: Double = 0.0,
    
    // Audio Stretch
    var stretchRatio: Double = 1.0,
    var stretchMode: AudioStretchMode = AudioStretchMode.RESAMPLE,
    
    // Additional Audio Properties
    var volume: Float = 1.0f,
    var pan: Float = 0.5f,
    var pitchShift: Float = 0.0f,
    var fineTune: Float = 0.0f,
    var isReversed: Boolean = false,
    var isMuted: Boolean = false,
    var isNormalized: Boolean = false
)

@Keep
enum class AudioStretchMode {
    RESAMPLE,
    PRESERVE_PITCH
}

@Keep
enum class PluginType {
    SYNTH, FX, MIDI_FX
}

@Keep
data class SavedModRoute(val source: Int, val destination: Int, val amount: Float)

@Keep
data class SavedMacroRoute(val macroIndex: Int, val destParam: String, val amount: Float)

@Keep
data class PluginNode(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: PluginType,
    val pluginConfigId: Int,
    val nativePluginId: Int = -1,
    var isBypassed: Boolean = false,
    var pluginState: Map<String, Float> = emptyMap(),
    var pluginStringState: Map<String, String>? = null,
    var savedModRoutes: List<SavedModRoute>? = null,
    var savedMacroRoutes: List<SavedMacroRoute>? = null
)

@Keep
data class ArrangementTrack(
    val id: String = UUID.randomUUID().toString(),
    var name: String = "Track",
    var color: Color = Color.Blue,
    val type: TrackType,
    var mixerChannelBinding: Int = -1,
    
    // Routing
    var outputRoutingId: String = "master", // ID of the target bus/group/master
    var groupId: String? = null, // ID of the group track this belongs to
    var sends: List<SendRouting> = emptyList(),
    var sidechainSources: List<String> = emptyList(),
    
    var clips: List<TimelineClip> = emptyList(),
    var volume: Float = 1.0f,
    var pan: Float = 0.0f,
    var stereoWidth: Float = 1.0f, // 0.0 = mono, 1.0 = stereo, 2.0 = super wide
    var isMuted: Boolean = false,
    var isSoloed: Boolean = false,
    var isArmed: Boolean = false,
    var isMonitoring: Boolean = false,
    var inputSource: InputSource = InputSource.MICROPHONE,
    var monitoringMode: MonitoringMode = MonitoringMode.OFF,
    var showAutomation: Boolean = false,
    var isFrozen: Boolean = false, // Track Freeze Foundation
    
    // Automation
    var automationLanes: List<String> = emptyList(), // Can hold lane IDs if needed
    
    var midiFx: List<PluginNode> = emptyList(),
    var synths: List<PluginNode> = emptyList(),
    var fx: List<PluginNode> = emptyList()
)

@Keep
data class MixerSnapshot(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val trackVolumes: Map<String, Float>,
    val trackPans: Map<String, Float>,
    val sendLevels: Map<String, List<Float>>
)

data class TimeSignature(
    val numerator: Int = 4,
    val denominator: Int = 4
)

@Keep
data class WorkspaceState(
    var playheadPosition: Double = 0.0,
    var timelineZoom: Float = 100f,
    var scrollX: Float = 0f,
    var scrollY: Float = 0f,
    var selectedTrackId: String? = null,
    var centerMode: String = "ARRANGEMENT",
    var isBottomPanelExpanded: Boolean = false,
    var isFullscreenMixer: Boolean = false,
    var rightPanelTrackId: String? = null
)

@Keep
data class DawProject(
    var name: String = "New Project",
    var bpm: Double = 120.0,
    var timeSignature: TimeSignature = TimeSignature(4, 4),
    var tracks: List<ArrangementTrack> = emptyList(),
    var mixerSnapshots: List<MixerSnapshot> = emptyList(),
    var masterVolume: Float = 1.0f,
    var masterMute: Boolean = false,
    var masterMono: Boolean = false,
    var automationClips: List<AutomationClip> = emptyList(),
    var workspaceState: WorkspaceState = WorkspaceState()
)
