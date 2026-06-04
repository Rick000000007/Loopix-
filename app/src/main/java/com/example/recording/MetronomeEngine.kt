package com.example.recording

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class MetronomeEngine {
    private val _isEnabled = MutableStateFlow(false)
    val isEnabled: StateFlow<Boolean> = _isEnabled.asStateFlow()

    private val _volume = MutableStateFlow(0.8f)
    val volume: StateFlow<Float> = _volume.asStateFlow()

    private val _countInBars = MutableStateFlow(0)
    val countInBars: StateFlow<Int> = _countInBars.asStateFlow()

    private val _soundType = MutableStateFlow(1) // 0=Woodblock, 1=ModernBeep, 2=RetroRimshot, 3=HighContrastDigital
    val soundType: StateFlow<Int> = _soundType.asStateFlow()

    private val _playDuringPlayback = MutableStateFlow(true)
    val playDuringPlayback: StateFlow<Boolean> = _playDuringPlayback.asStateFlow()

    private val _playDuringRecording = MutableStateFlow(true)
    val playDuringRecording: StateFlow<Boolean> = _playDuringRecording.asStateFlow()

    private val _latencyCompensationMs = MutableStateFlow(0f)
    val latencyCompensationMs: StateFlow<Float> = _latencyCompensationMs.asStateFlow()

    fun setEnabled(enabled: Boolean) {
        _isEnabled.value = enabled
        com.example.audio.NativeAudioEngine.setMetronomeEnabled(enabled)
    }

    fun setVolume(vol: Float) {
        _volume.value = vol
        com.example.audio.NativeAudioEngine.setMetronomeVolume(vol)
    }

    fun setCountInBars(bars: Int) {
        _countInBars.value = bars
    }

    fun setSoundType(type: Int) {
        _soundType.value = type
        com.example.audio.NativeAudioEngine.setMetronomeSoundType(type)
    }

    fun setPlayDuringPlayback(play: Boolean) {
        _playDuringPlayback.value = play
        com.example.audio.NativeAudioEngine.setMetronomePlayDuringPlayback(play)
    }

    fun setPlayDuringRecording(play: Boolean) {
        _playDuringRecording.value = play
        com.example.audio.NativeAudioEngine.setMetronomePlayDuringRecording(play)
    }

    fun setLatencyCompensation(ms: Float) {
        _latencyCompensationMs.value = ms
        com.example.audio.NativeAudioEngine.setMetronomeLatencyCompensation(ms)
    }

    fun startCountIn(bars: Int) {
        com.example.audio.NativeAudioEngine.startCountIn(bars)
    }

    fun processMetronome(currentBeat: Double, isPlaying: Boolean) {
        // Clicks generated sample-accurately inside native C++ DSP thread
    }
}
