package com.example.plugins.synths.novasynth.dsp

import kotlin.random.Random

class Oscillator {
    var waveform: Int = 1 // 0=Sine, 1=Saw, 2=Square, 3=Triangle, 4=Noise
    var detuneCents: Float = 0f
    var fineCents: Float = 0f
    var gain: Float = 0.5f
    var pan: Float = 0f // -1.0 to 1.0
    var stereoSpread: Float = 0f

    private var phaseLeft = 0.0f
    private var phaseRight = 0.0f
    private val random = Random(System.nanoTime())

    fun reset() {
        phaseLeft = 0.0f
        phaseRight = 0.0f
    }

    fun nextSample(baseFreq: Float, sampleRate: Float, channel: Int): Float {
        // Calculate frequency incorporating fine and detune
        val cents = detuneCents + fineCents
        val phaseSpread = if (channel == 1) stereoSpread * 0.05f else 0.0f
        val detuneFactor = Math.pow(2.0, (cents / 1200.0)).toFloat()
        val freq = baseFreq * detuneFactor

        val phaseInc = freq / sampleRate
        val currentPhase: Float
        
        if (channel == 0) {
            phaseLeft += phaseInc
            if (phaseLeft >= 1.0f) phaseLeft -= 1.0f
            currentPhase = phaseLeft
        } else {
            phaseRight += phaseInc + phaseSpread
            if (phaseRight >= 1.0f) phaseRight -= 1.0f
            currentPhase = phaseRight
        }

        var wave = 0f
        when (waveform) {
            0 -> { // Sine
                wave = Math.sin(currentPhase * 2.0 * Math.PI).toFloat()
            }
            1 -> { // Saw
                wave = 2.0f * currentPhase - 1.0f
            }
            2 -> { // Square
                wave = if (currentPhase < 0.5f) 1.0f else -1.0f
            }
            3 -> { // Triangle
                wave = 2.0f * Math.abs(2.0f * currentPhase - 1.0f) - 1.0f
            }
            4 -> { // Noise
                wave = random.nextFloat() * 2.0f - 1.0f
            }
        }

        // Apply panning and gain
        val leftPan = if (pan < 0f) 1f else 1f - pan
        val rightPan = if (pan > 0f) 1f else 1f + pan
        val panGain = if (channel == 0) leftPan else rightPan

        return wave * gain * panGain
    }
}
