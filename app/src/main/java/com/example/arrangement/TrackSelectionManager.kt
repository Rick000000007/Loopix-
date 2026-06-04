package com.example.arrangement

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class TrackSelectionManager {
    private val _activeTrackId = MutableStateFlow<String?>(null)
    val activeTrackId: StateFlow<String?> = _activeTrackId.asStateFlow()

    fun selectTrack(trackId: String?) {
        _activeTrackId.value = trackId
    }

    fun getActiveTrackId(): String? {
        return _activeTrackId.value
    }
}
