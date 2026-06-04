package com.example.plugins.synths.novasynth

import com.example.plugins.synths.novasynth.dsp.ADSR
import com.example.plugins.synths.novasynth.dsp.LowPassFilter
import com.example.plugins.synths.novasynth.dsp.Oscillator
import com.example.plugins.synths.novasynth.modulation.LFO
import com.example.plugins.synths.novasynth.modulation.ModMatrix

class SynthVoice {
    val oscA = Oscillator()
    val oscB = Oscillator()
    val subOsc = Oscillator().apply { waveform = 2; gain = 0.25f } // Default sub is square an octave down
    
    val ampEnv = ADSR()
    val modEnv = ADSR()
    val filter = LowPassFilter()

    var activeNote: Int = -1
    var velocity: Float = 0f
    var ageTicks: Long = 0L

    var pitchBend: Float = 0f // -1f = -2 semitones, +1f = +2 semitones
    var modWheel: Float = 0f  // 0f to 1f (CC 1)
    var aftertouch: Float = 0f // 0f to 1f (polyphonic pressure)

    fun trigger(note: Int, vel: Float) {
        activeNote = note
        velocity = vel
        ageTicks = 0L
        pitchBend = 0f
        modWheel = 0f
        aftertouch = 0f
        oscA.reset()
        oscB.reset()
        subOsc.reset()
        ampEnv.trigger()
        modEnv.trigger()
        filter.reset()
    }

    fun release() {
        ampEnv.release()
        modEnv.release()
    }

    fun kill() {
        activeNote = -1
        ampEnv.kill()
        modEnv.kill()
    }

    fun isActive(): Boolean = ampEnv.isActive()

    fun nextSamplePair(
        sampleRate: Float,
        lfoValue: Float,
        modMatrix: ModMatrix,
        globalCutoff: Float,
        globalResonance: Float,
        glideFactor: Float // optional glide
    ): Pair<Float, Float> {
        val baseFreq = 440.0f * Math.pow(2.0, (activeNote - 69) / 12.0).toFloat()

        // 1. Evaluate modulation targets
        // Pitch mod from modEnv or LFO1, and pitch bend (+/- 2 semitones = 2/12th of an octave)
        val pitchBendOctaves = pitchBend * (2.0f / 12.0f)
        val modWheelVibrato = modWheel * lfoValue * 0.08f // Vibrato up to +/- 1 semitone
        val pressureVibrato = aftertouch * lfoValue * 0.12f // Polyphonic aftertouch pressure vibrato
        
        val pitchModAmt = modMatrix.getAmountFor(ModMatrix.SRC_LFO, ModMatrix.DST_PITCH) * lfoValue +
                          modMatrix.getAmountFor(ModMatrix.SRC_ENV, ModMatrix.DST_PITCH) * modEnv.nextValue(sampleRate) +
                          pitchBendOctaves +
                          modWheelVibrato +
                          pressureVibrato
                          
        val modFreq = baseFreq * Math.pow(2.0, pitchModAmt.toDouble()).toFloat()

        // Envelope behavior affected by velocity: harder strikes can speed up attack and decay up to 40%
        val velocityAttackFactor = 1.0f - (velocity * 0.4f)
        val origAmpAttack = ampEnv.attackTimeSec
        val origAmpDecay = ampEnv.decayTimeSec
        val origModAttack = modEnv.attackTimeSec
        val origModDecay = modEnv.decayTimeSec

        ampEnv.attackTimeSec *= velocityAttackFactor
        ampEnv.decayTimeSec *= velocityAttackFactor
        modEnv.attackTimeSec *= velocityAttackFactor
        modEnv.decayTimeSec *= velocityAttackFactor

        val ampVal = ampEnv.nextValue(sampleRate) * (velocity * 0.85f + 0.15f)
        val filterEnvVal = modEnv.nextValue(sampleRate)

        // Restore original ADSR times
        ampEnv.attackTimeSec = origAmpAttack
        ampEnv.decayTimeSec = origAmpDecay
        modEnv.attackTimeSec = origModAttack
        modEnv.decayTimeSec = origModDecay

        // 2. Compute oscillators (stereophonic rendering per channel)
        val sampleOutL = oscA.nextSample(modFreq, sampleRate, 0) +
                         oscB.nextSample(modFreq, sampleRate, 0) +
                         subOsc.nextSample(modFreq * 0.5f, sampleRate, 0)

        val sampleOutR = oscA.nextSample(modFreq, sampleRate, 1) +
                         oscB.nextSample(modFreq, sampleRate, 1) +
                         subOsc.nextSample(modFreq * 0.5f, sampleRate, 1)

        val mixedL = sampleOutL * 0.5f
        val mixedR = sampleOutR * 0.5f

        // 3. Filter cutoff mod from ModMatrix, LFO, and modWheel
        val cutoffLfoMod = modMatrix.getAmountFor(ModMatrix.SRC_LFO, ModMatrix.DST_CUTOFF) * lfoValue
        // Velocity audibly opens filter more
        val cutoffEnvMod = modMatrix.getAmountFor(ModMatrix.SRC_ENV, ModMatrix.DST_CUTOFF) * filterEnvVal * (velocity * 0.8f + 0.2f)
        val cutoffExpressionMod = (modWheel + aftertouch) * 2000f // Modulation and aftertouch open filter
        
        // Final modulated cutoff
        val finalCutoff = (globalCutoff * (0.6f + velocity * 0.4f) + cutoffLfoMod * 2000f + cutoffEnvMod * 3000f + cutoffExpressionMod).coerceIn(20f, 18000f)
        filter.cutoffHz = finalCutoff
        filter.resonance = globalResonance

        // Process through filter
        val filteredL = filter.process(mixedL, sampleRate)
        val filteredR = filter.process(mixedR, sampleRate)

        ageTicks++

        // Output Scaled by amplitude ADSR envelope
        return Pair(filteredL * ampVal, filteredR * ampVal)
    }
}
