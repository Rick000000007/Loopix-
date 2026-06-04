package com.example.ui

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class CenterPanelMode {
    ARRANGEMENT, PIANO_ROLL, PERFORMANCE, DRUM_SEQUENCER
}

class WorkspaceLayoutEngine {
    private val _centerMode = MutableStateFlow(CenterPanelMode.ARRANGEMENT)
    val centerMode: StateFlow<CenterPanelMode> = _centerMode.asStateFlow()

    private val _rightPanelTrackId = MutableStateFlow<String?>(null)
    val rightPanelTrackId: StateFlow<String?> = _rightPanelTrackId.asStateFlow()

    private val _isBottomPanelExpanded = MutableStateFlow(false)
    val isBottomPanelExpanded: StateFlow<Boolean> = _isBottomPanelExpanded.asStateFlow()

    // Fullscreen modes
    private val _isFullscreenMixer = MutableStateFlow(false)
    val isFullscreenMixer: StateFlow<Boolean> = _isFullscreenMixer.asStateFlow()

    private val _isFullscreenMastering = MutableStateFlow(false)
    val isFullscreenMastering: StateFlow<Boolean> = _isFullscreenMastering.asStateFlow()

    private val _fullscreenSynthTrackId = MutableStateFlow<Int?>(null)
    val fullscreenSynthTrackId: StateFlow<Int?> = _fullscreenSynthTrackId.asStateFlow()

    private val _fullscreenSynthPluginId = MutableStateFlow<String?>(null)
    val fullscreenSynthPluginId: StateFlow<String?> = _fullscreenSynthPluginId.asStateFlow()

    fun setCenterMode(mode: CenterPanelMode) {
        _centerMode.value = mode
    }

    fun openFullscreenSynth(trackId: Int, pluginId: String) {
        _fullscreenSynthTrackId.value = trackId
        _fullscreenSynthPluginId.value = pluginId
    }

    fun closeFullscreenSynth() {
        _fullscreenSynthTrackId.value = null
        _fullscreenSynthPluginId.value = null
    }

    fun openRackForTrack(trackId: String) {
        _rightPanelTrackId.value = trackId
    }

    fun closeRack() {
        _rightPanelTrackId.value = null
    }

    fun toggleBottomPanel() {
        _isBottomPanelExpanded.update { !it }
    }

    fun toggleFullscreenMixer() {
        _isFullscreenMixer.update { !it }
    }

    fun toggleFullscreenMastering() {
        _isFullscreenMastering.update { !it }
    }
}
