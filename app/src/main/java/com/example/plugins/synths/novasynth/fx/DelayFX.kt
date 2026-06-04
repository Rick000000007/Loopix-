package com.example.plugins.synths.novasynth.fx

class DelayFX {
    var wetMix: Float = 0.0f
    var feedback: Float = 0.4f
    var delayTimeSec: Float = 0.25f

    private val maxDelay = 88200
    private val bufferL = FloatArray(maxDelay)
    private val bufferR = FloatArray(maxDelay)
    private var writeIdx = 0

    fun reset() {
        bufferL.fill(0f)
        bufferR.fill(0f)
        writeIdx = 0
    }

    fun process(left: Float, right: Float, sampleRate: Float): Pair<Float, Float> {
        if (wetMix <= 0.01f) return Pair(left, right)

        val delaySamples = (delayTimeSec * sampleRate).toInt().coerceIn(1, maxDelay - 1)
        val readIdx = (writeIdx - delaySamples + maxDelay) % maxDelay

        val wetL = bufferL[readIdx]
        val wetR = bufferR[readIdx]

        // Write with feedback
        bufferL[writeIdx] = left + wetL * feedback
        bufferR[writeIdx] = right + wetR * feedback

        writeIdx = (writeIdx + 1) % maxDelay

        val outL = left * (1f - wetMix) + wetL * wetMix
        val outR = right * (1f - wetMix) + wetR * wetMix
        return Pair(outL, outR)
    }
}
