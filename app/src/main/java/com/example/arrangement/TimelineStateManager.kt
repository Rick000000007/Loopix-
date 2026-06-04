package com.example.arrangement

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class TimelineStateManager {
    private val _playheadPosition = MutableStateFlow(0L)
    val playheadPosition: StateFlow<Long> = _playheadPosition.asStateFlow()
    
    private val _playheadPositionDouble = MutableStateFlow(0.0)
    val playheadPositionDouble: StateFlow<Double> = _playheadPositionDouble.asStateFlow()

    private val _isLoopEnabled = MutableStateFlow(false)
    val isLoopEnabled: StateFlow<Boolean> = _isLoopEnabled.asStateFlow()

    private val _loopStartPosition = MutableStateFlow(0L)
    val loopStartPosition: StateFlow<Long> = _loopStartPosition.asStateFlow()

    private val _loopEndPosition = MutableStateFlow(16L) // Defaults to 16 beats or whatever unit
    val loopEndPosition: StateFlow<Long> = _loopEndPosition.asStateFlow()

    private val _timelineZoom = MutableStateFlow(100f)
    val timelineZoom: StateFlow<Float> = _timelineZoom.asStateFlow()

    private val _scrollX = MutableStateFlow(0f)
    val scrollX: StateFlow<Float> = _scrollX.asStateFlow()

    private val _scrollY = MutableStateFlow(0f)
    val scrollY: StateFlow<Float> = _scrollY.asStateFlow()

    private val _followPlayhead = MutableStateFlow(false)
    val followPlayhead: StateFlow<Boolean> = _followPlayhead.asStateFlow()

    fun toggleFollowPlayhead() {
        _followPlayhead.value = !_followPlayhead.value
    }
    
    fun setFollowPlayhead(enabled: Boolean) {
        _followPlayhead.value = enabled
    }

    fun updatePlayhead(position: Long) {
        _playheadPosition.value = position
        _playheadPositionDouble.value = position / 1000.0 // Just an example mapping, we will fix later
        checkLooping()
    }
    
    fun updatePlayheadDouble(beat: Double) {
        _playheadPositionDouble.value = beat
        _playheadPosition.value = (beat * 1000).toLong()
        checkLooping()
    }

    fun setLoopEnabled(enabled: Boolean) {
        _isLoopEnabled.value = enabled
        com.example.audio.NativeAudioEngine.setTransportLooping(enabled)
    }

    fun setLoopRegion(start: Long, end: Long) {
        _loopStartPosition.value = start
        _loopEndPosition.value = end
        com.example.audio.NativeAudioEngine.setTransportLoopPoints(start / 1000.0, end / 1000.0) // If we use ms. Actually let's use Double beats for NativeAudioEngine
    }
    
    fun setLoopRegionDouble(startBeat: Double, endBeat: Double) {
        _loopStartPosition.value = (startBeat * 1000).toLong()
        _loopEndPosition.value = (endBeat * 1000).toLong()
        com.example.audio.NativeAudioEngine.setTransportLoopPoints(startBeat, endBeat)
    }

    fun setTimelineZoom(zoom: Float) {
        _timelineZoom.value = zoom
    }

    fun setScroll(x: Float, y: Float) {
        _scrollX.value = x
        _scrollY.value = y
    }

    private fun checkLooping() {
        if (_isLoopEnabled.value && _playheadPositionDouble.value >= _loopEndPosition.value / 1000.0) {
            val length = (_loopEndPosition.value - _loopStartPosition.value) / 1000.0
            if (length > 0) {
                // We don't jump internally here because NativeAudioEngine controls the source of truth for transport.
                // However, if we're not playing we could wrap manually. We'll let NativeAudioEngine handle it primarily.
            }
        }
    }
}
