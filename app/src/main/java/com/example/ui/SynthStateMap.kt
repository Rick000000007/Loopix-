package com.example.ui

import com.example.plugins.synths.novasynth.NovaSynth
import java.util.concurrent.ConcurrentHashMap

object SynthStateMap {
    private val synths = ConcurrentHashMap<Int, NovaSynth>()

    fun getOrCreateSynth(trackId: Int): NovaSynth {
        return synths.getOrPut(trackId) { NovaSynth().apply { this.trackId = trackId } }
    }
    
    fun getSynth(trackId: Int): NovaSynth? = synths[trackId]
    
    fun removeSynth(trackId: Int) {
        synths.remove(trackId)
    }
}
