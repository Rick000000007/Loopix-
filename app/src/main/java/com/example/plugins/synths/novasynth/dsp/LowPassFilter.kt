package com.example.plugins.synths.novasynth.dsp

class LowPassFilter {
    var cutoffHz: Float = 1000f
    var resonance: Float = 0.2f // 0.0 to 1.0
    var mode: Int = 0 // 0=LP, 1=HP, 2=BP
    var drive: Float = 1.0f

    private var z1 = 0f
    private var z2 = 0f

    fun reset() {
        z1 = 0f
        z2 = 0f
    }

    fun process(input: Float, sampleRate: Float): Float {
        // High quality State Variable Filter (Hal Chamberlin's SVF method)
        val f = 2.0f * Math.sin(Math.PI * cutoffHz.coerceIn(20f, sampleRate * 0.45f) / sampleRate).toFloat()
        val q = 2.0f * (1.0f - resonance.coerceIn(0f, 0.95f))

        val hp = input - z1 - q * z2
        val bp = z2 + f * hp
        val lp = z1 + f * bp

        // Delay state updates
        z1 = lp
        z2 = bp

        var output = when (mode) {
            0 -> lp  // Low Pass
            1 -> hp  // High Pass
            2 -> bp  // Band Pass
            else -> lp
        }

        // Apply warm waveshaping drive distortion
        if (drive > 1.05f) {
            val d = drive.coerceIn(1f, 5f)
            output = Math.tanh((output * d).toDouble()).toFloat() / d
        }

        return output
    }
}
