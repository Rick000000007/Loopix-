package com.example.recording

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class LatencyCompensationEngine {
    private val _inputLatencyMs = MutableStateFlow(0.0)
    val inputLatencyMs: StateFlow<Double> = _inputLatencyMs.asStateFlow()

    private val _outputLatencyMs = MutableStateFlow(0.0)
    val outputLatencyMs: StateFlow<Double> = _outputLatencyMs.asStateFlow()

    fun reportLatencies(inputMs: Double, outputMs: Double) {
        _inputLatencyMs.value = inputMs
        _outputLatencyMs.value = outputMs
    }

    fun calculateTotalRoundTripLatency(): Double {
        return _inputLatencyMs.value + _outputLatencyMs.value
    }

    fun getRecordingOffsetBeats(bpm: Double): Double {
        val latencySecs = calculateTotalRoundTripLatency() / 1000.0
        return (latencySecs / 60.0) * bpm
    }
}
