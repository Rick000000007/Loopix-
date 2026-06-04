package com.example.plugins.synths.novasynth.fx

class ReverbFX {
    var wetMix: Float = 0.0f
    var decayTime: Float = 1.5f // 0 to 5 seconds
    var roomSize: Float = 0.5f

    // Implementation of a 4-channel Feedback Delay Network (FDN)
    private val delayTimes = intArrayOf(1117, 1357, 1511, 1693) // coprimes for scattering
    private val delayBuffers = Array(4) { FloatArray(2000) }
    private val writeIndices = IntArray(4)
    private val feedbackCoeffs = FloatArray(4)

    fun reset() {
        for (i in 0..3) {
            delayBuffers[i].fill(0f)
            writeIndices[i] = 0
            feedbackCoeffs[i] = 0f
        }
    }

    fun process(left: Float, right: Float, sampleRate: Float): Pair<Float, Float> {
        if (wetMix <= 0.01f) return Pair(left, right)

        // Compute feedback coefficient based on RT60 decay time
        val feedbackAmt = Math.pow(10.0, -3.0 * delayTimes[0] / (decayTime * sampleRate)).toFloat().coerceIn(0f, 0.95f)

        // Read outputs of delay lines
        val s0 = delayBuffers[0][writeIndices[0]]
        val s1 = delayBuffers[1][writeIndices[1]]
        val s2 = delayBuffers[2][writeIndices[2]]
        val s3 = delayBuffers[3][writeIndices[3]]

        // Hadamard matrix multiplication for maximum diffusion/scattering
        val o0 = 0.5f * ( s0 + s1 + s2 + s3)
        val o1 = 0.5f * ( s0 - s1 + s2 - s3)
        val o2 = 0.5f * ( s0 + s1 - s2 - s3)
        val o3 = 0.5f * ( s0 - s1 - s2 + s3)

        // Write feedback to delay lines
        val inMono = (left + right) * 0.5f
        delayBuffers[0][writeIndices[0]] = inMono + o0 * feedbackAmt
        delayBuffers[1][writeIndices[1]] = inMono + o1 * feedbackAmt
        delayBuffers[2][writeIndices[2]] = inMono + o2 * feedbackAmt
        delayBuffers[3][writeIndices[3]] = inMono + o3 * feedbackAmt

        // Update indices
        for (i in 0..3) {
            writeIndices[i] = (writeIndices[i] + 1) % delayTimes[i]
        }

        // Stereo mixing of reverberated reflections
        val wetL = 0.7f * s0 + 0.3f * s2
        val wetR = 0.7f * s1 + 0.3f * s3

        val outL = left * (1f - wetMix) + wetL * wetMix
        val outR = right * (1f - wetMix) + wetR * wetMix

        return Pair(outL, outR)
    }
}
