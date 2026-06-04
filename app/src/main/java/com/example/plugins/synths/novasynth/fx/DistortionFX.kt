package com.example.plugins.synths.novasynth.fx

class DistortionFX {
    var wetMix: Float = 0.0f
    var drive: Float = 1.0f

    fun process(left: Float, right: Float): Pair<Float, Float> {
        if (wetMix <= 0.01f) return Pair(left, right)
        
        val d = drive.coerceAtLeast(1f)
        val lDist = Math.tanh((left * d).toDouble()).toFloat()
        val rDist = Math.tanh((right * d).toDouble()).toFloat()
        
        val outL = left * (1f - wetMix) + lDist * wetMix
        val outR = right * (1f - wetMix) + rDist * wetMix
        return Pair(outL, outR)
    }
}
