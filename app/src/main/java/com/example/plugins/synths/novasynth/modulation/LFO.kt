package com.example.plugins.synths.novasynth.modulation

import kotlin.random.Random

class LFO {
    var waveform: Int = 0 // 0=Sine, 1=Triangle, 2=Saw, 3=Square, 4=Random
    var rateHz: Float = 1.0f
    var depth: Float = 0.5f

    private var phase = 0.0f
    private val random = Random(System.nanoTime())
    private var lastRandomVal = 0.0f

    fun reset() {
        phase = 0.0f
        lastRandomVal = 0.0f
    }

    fun nextValue(sampleRate: Float, bpm: Float, syncToBpm: Boolean): Float {
        val rate = if (syncToBpm) {
            // Map rates in fractions of beats (e.g. rateHz as divisions: 1, 2, 4, 8 beats)
            val beatLenSec = 60f / bpm
            val division = if (rateHz <= 0f) 1f else rateHz
            1.0f / (beatLenSec * division)
        } else {
            rateHz
        }

        val phaseInc = rate / sampleRate
        phase += phaseInc
        if (phase >= 1.0f) {
            phase -= 1.0f
            if (waveform == 4) {
                lastRandomVal = random.nextFloat() * 2.0f - 1.0f
            }
        }

        val value: Float = when (waveform) {
            0 -> Math.sin(phase * 2.0 * Math.PI).toFloat() // Sine
            1 -> 2.0f * Math.abs(2.0f * phase - 1.0f) - 1.0f // Triangle
            2 -> 2.0f * phase - 1.0f // Saw
            3 -> if (phase < 0.5f) 1.0f else -1.0f // Square
            4 -> lastRandomVal // Sample & Hold Random
            else -> 0f
        }

        return value * depth
    }
}
