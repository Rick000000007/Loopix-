package com.example.plugins.synths.novasynth.fx

class ChorusFX {
    var wetMix: Float = 0.0f
    var rateHz: Float = 1.5f
    var depthSamples: Float = 30f

    private val maxDelay = 2048
    private val bufferL = FloatArray(maxDelay)
    private val bufferR = FloatArray(maxDelay)
    private var writeIdx = 0
    private var lfoPhase = 0.0f

    fun reset() {
        bufferL.fill(0f)
        bufferR.fill(0f)
        writeIdx = 0
        lfoPhase = 0.0f
    }

    fun process(left: Float, right: Float, sampleRate: Float): Pair<Float, Float> {
        if (wetMix <= 0.01f) return Pair(left, right)

        // Update delay buffers
        bufferL[writeIdx] = left
        bufferR[writeIdx] = right

        // Step internal modulation LFO
        lfoPhase += rateHz / sampleRate
        if (lfoPhase >= 1.0f) lfoPhase -= 1.0f

        val wave = Math.sin(lfoPhase * 2.0 * Math.PI).toFloat()
        
        // Modulated delay times (around 15ms + LFO depth)
        val baseDelay = sampleRate * 0.015f // 15ms
        val delayL = baseDelay + wave * depthSamples
        val delayR = baseDelay - wave * depthSamples // out of phase for stereo width

        val readIdxL = (writeIdx - delayL.toInt() + maxDelay) % maxDelay
        val readIdxR = (writeIdx - delayR.toInt() + maxDelay) % maxDelay

        val wetL = bufferL[readIdxL]
        val wetR = bufferR[readIdxR]

        writeIdx = (writeIdx + 1) % maxDelay

        val outL = left * (1f - wetMix) + wetL * wetMix
        val outR = right * (1f - wetMix) + wetR * wetMix
        return Pair(outL, outR)
    }
}
