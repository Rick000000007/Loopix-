package com.example.plugins.synths.novasynth

class VoiceAllocator(val maxVoices: Int = 12) {
    val voices = Array(maxVoices) { SynthVoice() }

    fun noteOn(note: Int, velocity: Float) {
        // Prevent duplicate trigger for the same note
        val existing = voices.find { it.activeNote == note && it.isActive() }
        if (existing != null) {
            existing.trigger(note, velocity)
            return
        }

        // Find idle voice
        val idleVoice = voices.find { !it.isActive() }
        if (idleVoice != null) {
            idleVoice.trigger(note, velocity)
            return
        }

        // Voice Stealing: Find oldest voice to steal
        var oldestIdx = 0
        var maxAge = -1L
        for (i in voices.indices) {
            if (voices[i].ageTicks > maxAge) {
                maxAge = voices[i].ageTicks
                oldestIdx = i
            }
        }
        voices[oldestIdx].kill()
        voices[oldestIdx].trigger(note, velocity)
    }

    fun noteOff(note: Int) {
        voices.forEach {
            if (it.activeNote == note && it.isActive()) {
                it.release()
            }
        }
    }

    fun killAll() {
        voices.forEach { it.kill() }
    }
}
