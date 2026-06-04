package com.example.plugins.synths.novasynth

data class MidiEvent(
    val type: Type,
    val pitch: Int,
    val velocity: Float = 1.0f
) {
    enum class Type {
        NOTE_ON,
        NOTE_OFF,
        PITCH_BEND,
        MOD_WHEEL
    }
}
