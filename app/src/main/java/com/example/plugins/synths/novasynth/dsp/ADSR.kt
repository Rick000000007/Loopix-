package com.example.plugins.synths.novasynth.dsp

class ADSR {
    enum class State { IDLE, ATTACK, DECAY, SUSTAIN, RELEASE }

    var attackTimeSec: Float = 0.01f
    var decayTimeSec: Float = 0.1f
    var sustainLevel: Float = 0.7f
    var releaseTimeSec: Float = 0.3f

    var state = State.IDLE
        private set

    private var envelopeValue = 0f
    private var releaseStartVal = 0f
    private var sampleCount = 0L

    fun trigger() {
        state = State.ATTACK
        sampleCount = 0L
    }

    fun release() {
        if (state != State.IDLE) {
            state = State.RELEASE
            releaseStartVal = envelopeValue
            sampleCount = 0L
        }
    }

    fun kill() {
        state = State.IDLE
        envelopeValue = 0f
    }

    fun isActive(): Boolean = state != State.IDLE

    fun getEnvelopeValue(): Float = envelopeValue

    fun nextValue(sampleRate: Float): Float {
        when (state) {
            State.IDLE -> {
                envelopeValue = 0f
            }
            State.ATTACK -> {
                val samplesNeeded = (attackTimeSec * sampleRate).coerceAtLeast(1f)
                envelopeValue += 1.0f / samplesNeeded
                if (envelopeValue >= 1.0f) {
                    envelopeValue = 1.0f
                    state = State.DECAY
                    sampleCount = 0
                }
            }
            State.DECAY -> {
                val samplesNeeded = (decayTimeSec * sampleRate).coerceAtLeast(1f)
                val decayRate = Math.exp(-3.0 / samplesNeeded).toFloat() // exponential curve
                envelopeValue = sustainLevel + (envelopeValue - sustainLevel) * decayRate
                if (envelopeValue - sustainLevel <= 0.001f) {
                    envelopeValue = sustainLevel
                    state = State.SUSTAIN
                }
            }
            State.SUSTAIN -> {
                envelopeValue = sustainLevel
            }
            State.RELEASE -> {
                val samplesNeeded = (releaseTimeSec * sampleRate).coerceAtLeast(1f)
                val releaseRate = Math.exp(-5.0 / samplesNeeded).toFloat() // exponential release
                envelopeValue *= releaseRate
                if (envelopeValue < 0.001f) {
                    envelopeValue = 0f
                    state = State.IDLE
                }
            }
        }
        return envelopeValue
    }
}
