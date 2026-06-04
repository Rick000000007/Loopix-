package com.example.audio

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class TrackType(val value: Int) {
    NORMAL(0),
    GROUP(1),
    RETURN(2)
}

data class TrackRouting(
    val trackId: Int,
    val type: TrackType = TrackType.NORMAL,
    val outputTargetId: Int = -1, // -1 means Master
    val sends: List<SendRouting> = emptyList()
)

data class SendRouting(
    val targetTrackId: Int,
    val level: Float = 0.0f,
    val isSidechain: Boolean = false
)

class MixerTopologyEngine {

    private val _routings = MutableStateFlow<Map<Int, TrackRouting>>(emptyMap())
    val routings: StateFlow<Map<Int, TrackRouting>> = _routings.asStateFlow()

    fun createTrack(trackId: Int, type: TrackType = TrackType.NORMAL) {
        NativeAudioEngine.createTrack(trackId)
        NativeAudioEngine.setTrackType(trackId, type.value)
        _routings.update { current ->
            val updated = current.toMutableMap()
            updated[trackId] = TrackRouting(trackId = trackId, type = type)
            updated
        }
    }

    fun removeTrack(trackId: Int) {
        NativeAudioEngine.removeTrack(trackId)
        _routings.update { current ->
            val updated = current.toMutableMap()
            updated.remove(trackId)
            // Also remove sends pointing to this track
            updated.forEach { (id, routing) ->
                if (routing.sends.any { it.targetTrackId == trackId }) {
                    updated[id] = routing.copy(
                        sends = routing.sends.filter { it.targetTrackId != trackId }
                    )
                }
            }
            updated
        }
    }

    fun setOutputTarget(trackId: Int, targetId: Int) {
        NativeAudioEngine.setOutputTarget(trackId, targetId)
        _routings.update { current ->
            val routing = current[trackId] ?: return@update current
            val updated = current.toMutableMap()
            updated[trackId] = routing.copy(outputTargetId = targetId)
            updated
        }
    }

    fun addSend(trackId: Int, targetId: Int, isSidechain: Boolean = false) {
        if (isSidechain) {
            NativeAudioEngine.addSidechainSend(trackId, targetId)
        } else {
            NativeAudioEngine.addSend(trackId, targetId)
        }
        _routings.update { current ->
            val routing = current[trackId] ?: return@update current
            if (routing.sends.any { it.targetTrackId == targetId }) return@update current
            
            val updated = current.toMutableMap()
            updated[trackId] = routing.copy(
                sends = routing.sends + SendRouting(targetId, 0.0f, isSidechain)
            )
            updated
        }
    }

    fun removeSend(trackId: Int, targetId: Int) {
        NativeAudioEngine.removeSend(trackId, targetId)
        _routings.update { current ->
            val routing = current[trackId] ?: return@update current
            val updated = current.toMutableMap()
            updated[trackId] = routing.copy(
                sends = routing.sends.filter { it.targetTrackId != targetId }
            )
            updated
        }
    }

    fun setSendLevel(trackId: Int, targetId: Int, level: Float) {
        NativeAudioEngine.setSendLevel(trackId, targetId, level)
        _routings.update { current ->
            val routing = current[trackId] ?: return@update current
            val updated = current.toMutableMap()
            updated[trackId] = routing.copy(
                sends = routing.sends.map {
                    if (it.targetTrackId == targetId) it.copy(level = level) else it
                }
            )
            updated
        }
    }

    companion object {
        var instance: MixerTopologyEngine? = null
            private set

        fun initialize() {
            if (instance == null) {
                instance = MixerTopologyEngine()
            }
        }
    }
}
