package com.example.mastering

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.example.arrangement.ArrangementTrack
import com.example.arrangement.TrackType

data class MasteringPreset(
    val name: String,
    val limiterCeiling: Float,
    val mbLowGain: Float,
    val mbMidGain: Float,
    val mbHighGain: Float,
    val eqLowGain: Float,
    val eqHighGain: Float,
    val stereoWidth: Float,
    val saturationAmount: Float
)

class LimiterNode {
    var ceiling = MutableStateFlow(-0.3f)
    var threshold = MutableStateFlow(0f)
    var release = MutableStateFlow(100f)
    var lookahead = MutableStateFlow(true)
    var oversampling = MutableStateFlow(false)
}

class MultibandCompressor {
    var lowGain = MutableStateFlow(0f)
    var midGain = MutableStateFlow(0f)
    var highGain = MutableStateFlow(0f)
}

class MasterEq {
    var lowGain = MutableStateFlow(0f)
    var highGain = MutableStateFlow(0f)
}

class StereoImagingEngine {
    var width = MutableStateFlow(1.0f) // 1.0 is normal, mono is 0.0, wide > 1
}

class SaturationEngine {
    var amount = MutableStateFlow(0f) 
}

class LoudnessAnalyzer {
    var currentLufs = MutableStateFlow(-14.0f)
    var peakLufs = MutableStateFlow(-14.0f)
    var currentPeak = MutableStateFlow(-6f)
    var dynamicRange = MutableStateFlow(8f)
}

class SpectrumAnalyzer {
    var frequencies = MutableStateFlow(FloatArray(128) { 0f })
}

class PhaseAnalyzer {
    var correlation = MutableStateFlow(1.0f)
}

enum class ExportMasteringMode {
    STREAMING, CLUB, PODCAST, DYNAMIC
}

class MasteringEngine {
    val masterTrack = MutableStateFlow(
        ArrangementTrack(
            id = "master_bus", 
            name = "MASTER", 
            type = TrackType.MASTER, 
            mixerChannelBinding = -1
        )
    )

    val loudness = LoudnessAnalyzer()
    val spectrum = SpectrumAnalyzer()
    val phase = PhaseAnalyzer()

    // Deprecated fixed state
    val limiter = LimiterNode()
    val multiband = MultibandCompressor()
    val eq = MasterEq()
    val stereo = StereoImagingEngine()
    val saturation = SaturationEngine()
    val currentMode = MutableStateFlow(ExportMasteringMode.STREAMING).asStateFlow()

    fun updateMeters(peakLeft: Float, peakRight: Float, lufs: Float, correlationVal: Float) {
        loudness.currentPeak.value = maxOf(peakLeft, peakRight)
        loudness.currentLufs.value = lufs
        if (lufs > loudness.peakLufs.value) {
            loudness.peakLufs.value = lufs
        }
        phase.correlation.value = correlationVal
    }

    fun setExportMode(mode: ExportMasteringMode) {}
    
    // Updates fx state internally
    fun updateMasterTrack(track: ArrangementTrack) {
        masterTrack.value = track
    }
}
