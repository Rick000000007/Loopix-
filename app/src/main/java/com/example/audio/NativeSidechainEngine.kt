package com.example.audio

/**
 * Handles Sidechain logic, allowing tracks to route their output (or sends) as sidechain input 
 * into compression or effects on another track.
 */
class NativeSidechainEngine(private val topologyEngine: MixerTopologyEngine) {

    fun routeSidechain(sourceTrackId: Int, targetTrackId: Int) {
        topologyEngine.addSend(sourceTrackId, targetTrackId, isSidechain = true)
        // Usually you also need to set send level high for the sidechain to trigger
        topologyEngine.setSendLevel(sourceTrackId, targetTrackId, 1.0f)
    }

    fun removeSidechain(sourceTrackId: Int, targetTrackId: Int) {
        topologyEngine.removeSend(sourceTrackId, targetTrackId)
    }

    fun enableCompressorDucking(trackId: Int, fxIndex: Int, enabled: Boolean) {
        // 5 is the parameter index for sidechainEnabled in CompressorNode
        NativeAudioEngine.setFxParameter(trackId, fxIndex, 5, if (enabled) 1.0f else 0.0f)
    }
}
