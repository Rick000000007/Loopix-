#include "Voice.h"
#include <cmath>
#include <algorithm>

float WavetableOscillator::sTables[WavetableOscillator::NUM_TABLES][WavetableOscillator::NUM_FRAMES][WavetableOscillator::TABLE_SIZE];
bool WavetableOscillator::sInitialized = false;

Voice::Voice() {}

void Voice::prepare(int32_t sampleRate) {
    mSampleRate = sampleRate;
    mOscA.prepare(sampleRate);
    mOscB.prepare(sampleRate);
    mSub.prepare(sampleRate);
    mNoise.prepare(sampleRate);
    mNoiseSvf.prepare(sampleRate);
    mUnison.prepare(sampleRate);
    mWavetableA.prepare(sampleRate);
    mWavetableB.prepare(sampleRate);
    mGlide.prepare(sampleRate);

    mAmpEnv.prepare(sampleRate);
    mFilterEnv.prepare(sampleRate);
    mModEnv.prepare(sampleRate);

    mSvf.prepare(sampleRate);
    mSvfR.prepare(sampleRate);
    mSvf2.prepare(sampleRate);
    mSvfR2.prepare(sampleRate);
    
    for (int i = 0; i < 4; ++i) {
        mLocalLfos[i].prepare(sampleRate);
    }
}

void Voice::noteOn(int note, float velocity, int channel, float prevFreq, float glideTime, bool isLegato) {
    mNote = note;
    mVelocity = velocity;
    mChannel = channel;
    mPitchBend = 0.0f;
    mPressure = 0.0f;
    mTimbre = 0.5f;

    mBaseFreq = 440.0f * std::pow(2.0f, (note - 69) / 12.0f);
    
    mGlide.trigger(prevFreq, mBaseFreq, glideTime);
    mUnison.trigger();

    mAmpEnv.trigger(isLegato);
    mFilterEnv.trigger(isLegato);
    mModEnv.trigger(isLegato);
    
    for (int i = 0; i < 4; ++i) {
        mLocalLfos[i].trigger(isLegato);
    }
}

void Voice::setPitchBend(float pb) {
    mPitchBend = pb;
}

void Voice::setPressure(float p) {
    mPressure = p;
}

void Voice::setTimbre(float t) {
    mTimbre = t;
}

float Voice::getFrequency() const {
    return mGlide.getCurrentFrequency();
}

void Voice::updateEnvelopes(const SynthPatch& patch) {
    auto loadMseg = [&](int idx, Envelope& env) {
        int mode = patch.msegMode[idx].load(std::memory_order_relaxed);
        if (mode == 0) return false;
        MSEGParameters m;
        m.mode = mode;
        m.loopMode = patch.msegLoopMode[idx].load(std::memory_order_relaxed);
        m.triggerMode = patch.msegTriggerMode[idx].load(std::memory_order_relaxed);
        m.numStages = patch.msegNumStages[idx].load(std::memory_order_relaxed);
        m.sustainStage = patch.msegSustainStage[idx].load(std::memory_order_relaxed);
        m.releaseStage = patch.msegReleaseStage[idx].load(std::memory_order_relaxed);
        m.loopStart = patch.msegLoopStart[idx].load(std::memory_order_relaxed);
        m.loopEnd = patch.msegLoopEnd[idx].load(std::memory_order_relaxed);
        int clampStages = std::min(m.numStages, 8);
        for(int k=0; k<clampStages; ++k) {
            m.stageTarget[k] = patch.msegStageTarget[idx][k].load(std::memory_order_relaxed);
            m.stageDuration[k] = patch.msegStageDuration[idx][k].load(std::memory_order_relaxed);
            m.stageCurve[k] = patch.msegStageCurve[idx][k].load(std::memory_order_relaxed);
            m.stageTension[k] = patch.msegStageTension[idx][k].load(std::memory_order_relaxed);
            m.stageSync[k] = patch.msegStageSync[idx][k].load(std::memory_order_relaxed);
        }
        env.setMSEGParameters(m);
        return true;
    };

    if (!loadMseg(0, mAmpEnv)) {
        mAmpEnv.setParameters(patch.attack.load(std::memory_order_relaxed), patch.decay.load(std::memory_order_relaxed), patch.sustain.load(std::memory_order_relaxed), patch.release.load(std::memory_order_relaxed));
    }
    if (!loadMseg(1, mFilterEnv)) {
        mFilterEnv.setParameters(patch.filterAttack.load(std::memory_order_relaxed), patch.filterDecay.load(std::memory_order_relaxed), patch.filterSustain.load(std::memory_order_relaxed), patch.filterRelease.load(std::memory_order_relaxed));
    }
    if (!loadMseg(2, mModEnv)) {
        mModEnv.setParameters(patch.filterAttack.load(std::memory_order_relaxed) * 0.5f, patch.filterDecay.load(std::memory_order_relaxed) * 1.5f, 0.2f, patch.filterRelease.load(std::memory_order_relaxed));
    }
}

void Voice::noteOff() {
    mAmpEnv.release();
    mFilterEnv.release();
    mModEnv.release();
}

void Voice::kill() {
    mAmpEnv.kill();
    mFilterEnv.kill();
    mModEnv.kill();
    mNote = -1;
    mVelocity = 0.0f;
}

void Voice::evaluateModMatrixAtBlockBoundary(const SynthPatch& patch, const float* globalLfoVals, const LFO* globalLfos) {
    if (!mAmpEnv.isActive()) return;
    
    // Cache slow/control rate source values to prevent per-sample atomic loads and overhead
    mCachedControlSources[(int)ModMatrixSource::Velocity] = mVelocity;
    mCachedControlSources[(int)ModMatrixSource::ModWheel] = patch.modWheel.load(std::memory_order_relaxed);
    mCachedControlSources[(int)ModMatrixSource::Aftertouch] = mPressure;
    mCachedControlSources[(int)ModMatrixSource::MpePressure] = mPressure;
    mCachedControlSources[(int)ModMatrixSource::MpeTimbre] = mTimbre;
    
    for (int i = 0; i < 8; ++i) {
        mCachedControlSources[(int)ModMatrixSource::Macro1 + i] = patch.macroEngine.getMacro(i);
    }

    // Cache expensive macro routes to save CPU in the sample loop
    mCachedMacroDestinations[(int)ModMatrixDestination::Cutoff] = patch.macroEngine.evaluate((int)ModMatrixDestination::Cutoff, patch.cutoff.load(std::memory_order_relaxed));
    mCachedMacroDestinations[(int)ModMatrixDestination::Resonance] = patch.macroEngine.evaluate((int)ModMatrixDestination::Resonance, patch.resonance.load(std::memory_order_relaxed));
    mCachedMacroDestinations[(int)ModMatrixDestination::Filter2Cutoff] = patch.macroEngine.evaluate((int)ModMatrixDestination::Filter2Cutoff, patch.filter2Cutoff.load(std::memory_order_relaxed));
    mCachedMacroDestinations[(int)ModMatrixDestination::Filter2Resonance] = patch.macroEngine.evaluate((int)ModMatrixDestination::Filter2Resonance, patch.filter2Resonance.load(std::memory_order_relaxed));
    mCachedMacroDestinations[(int)ModMatrixDestination::Filter2Drive] = patch.macroEngine.evaluate((int)ModMatrixDestination::Filter2Drive, patch.filter2Drive.load(std::memory_order_relaxed));
    mCachedMacroDestinations[(int)ModMatrixDestination::FilterBlend] = patch.macroEngine.evaluate((int)ModMatrixDestination::FilterBlend, patch.filterBlend.load(std::memory_order_relaxed));

    // Cache Osc Detune multi-pliers to avoid std::pow per-sample
    mOscADetuneMultiplier = Utils::fastPow2(patch.oscADetune.load(std::memory_order_relaxed) / 1200.0f);
    mOscBDetuneMultiplier = Utils::fastPow2(patch.oscBDetune.load(std::memory_order_relaxed) / 1200.0f);
    
    // Cache Base Pitch multiplier from Pitch Bend and MPE
    float pitchMod = patch.pitchBend.load(std::memory_order_relaxed) * 2.0f; 
    pitchMod += mPitchBend * 48.0f;
    mBasePitchMultiplier = Utils::fastPow2(pitchMod / 12.0f);
}

void Voice::processStereo(const SynthPatch& patch, const float* globalLfoVals, const LFO* globalLfos, float& outL, float& outR) {
    if (!mAmpEnv.isActive()) {
        outL = 0.0f;
        outR = 0.0f;
        return;
    }

    // Evaluate Local LFOs
    float localLfoVals[4] = {0.0f};
    for(int i=0; i<4; ++i) {
        LfoParameters p;
        if(i == 0) {
            p.rate = patch.multiLfoRate0.load();
            p.waveform = patch.multiLfoWaveform0.load();
            p.sync = patch.multiLfoSync0.load();
            p.syncRate = patch.multiLfoSyncRate0.load();
            p.phaseOffset = patch.multiLfoPhaseOffset0.load();
            p.retriggerMode = patch.multiLfoRetrigger0.load();
            p.fadeInTime = patch.multiLfoFadeIn0.load();
            p.bipolar = patch.multiLfoBipolar0.load();
            // Fallback backward compatibility sync mapping if old logic used
            p.depth = 1.0f;
        } else if(i == 1) {
            p.rate = patch.multiLfoRate1.load();
            p.waveform = patch.multiLfoWaveform1.load();
            p.sync = patch.multiLfoSync1.load();
            p.syncRate = patch.multiLfoSyncRate1.load();
            p.phaseOffset = patch.multiLfoPhaseOffset1.load();
            p.retriggerMode = patch.multiLfoRetrigger1.load();
            p.fadeInTime = patch.multiLfoFadeIn1.load();
            p.bipolar = patch.multiLfoBipolar1.load();
            p.depth = 1.0f;
        } else if(i == 2) {
            p.rate = patch.multiLfoRate2.load();
            p.waveform = patch.multiLfoWaveform2.load();
            p.sync = patch.multiLfoSync2.load();
            p.syncRate = patch.multiLfoSyncRate2.load();
            p.phaseOffset = patch.multiLfoPhaseOffset2.load();
            p.retriggerMode = patch.multiLfoRetrigger2.load();
            p.fadeInTime = patch.multiLfoFadeIn2.load();
            p.bipolar = patch.multiLfoBipolar2.load();
            p.depth = 1.0f;
        } else if(i == 3) {
            p.rate = patch.multiLfoRate3.load();
            p.waveform = patch.multiLfoWaveform3.load();
            p.sync = patch.multiLfoSync3.load();
            p.syncRate = patch.multiLfoSyncRate3.load();
            p.phaseOffset = patch.multiLfoPhaseOffset3.load();
            p.retriggerMode = patch.multiLfoRetrigger3.load();
            p.fadeInTime = patch.multiLfoFadeIn3.load();
            p.bipolar = patch.multiLfoBipolar3.load();
            p.depth = 1.0f;
        }
        
        mLocalLfos[i].setParameters(p);
        mLocalLfos[i].syncToGlobal(globalLfos[i]);
        localLfoVals[i] = mLocalLfos[i].process();
    }
    float lfoVal = localLfoVals[0]; // For legacy routing

    // Update Glide Engine and get current frequency
    float currentFreq = mGlide.process();

    float ampEnvVal = mAmpEnv.process();
    float filterEnvVal = mFilterEnv.process();
    float modEnvVal = mModEnv.process();

    if (mControlRateCounter++ >= 32) mControlRateCounter = 0;
    
    if (mControlRateCounter == 0) {
        // Prepare Mod Sources Array
        float modSources[(int)ModMatrixSource::COUNT] = {0.0f};
        modSources[(int)ModMatrixSource::LFO1] = localLfoVals[0];
        modSources[(int)ModMatrixSource::LFO2] = localLfoVals[1];
        modSources[(int)ModMatrixSource::LFO3] = localLfoVals[2];
        modSources[(int)ModMatrixSource::LFO4] = localLfoVals[3];
        modSources[(int)ModMatrixSource::FilterEnv] = filterEnvVal;
        modSources[(int)ModMatrixSource::ModEnv] = modEnvVal;
        modSources[(int)ModMatrixSource::Velocity] = mCachedControlSources[(int)ModMatrixSource::Velocity];
        modSources[(int)ModMatrixSource::ModWheel] = mCachedControlSources[(int)ModMatrixSource::ModWheel];
        modSources[(int)ModMatrixSource::Aftertouch] = mCachedControlSources[(int)ModMatrixSource::Aftertouch];
        modSources[(int)ModMatrixSource::MpePressure] = mCachedControlSources[(int)ModMatrixSource::MpePressure];
        modSources[(int)ModMatrixSource::MpeTimbre] = mCachedControlSources[(int)ModMatrixSource::MpeTimbre];
        modSources[(int)ModMatrixSource::AmpEnv] = ampEnvVal;
        modSources[(int)ModMatrixSource::Macro1] = mCachedControlSources[(int)ModMatrixSource::Macro1];
        modSources[(int)ModMatrixSource::Macro2] = mCachedControlSources[(int)ModMatrixSource::Macro2];
        modSources[(int)ModMatrixSource::Macro3] = mCachedControlSources[(int)ModMatrixSource::Macro3];
        modSources[(int)ModMatrixSource::Macro4] = mCachedControlSources[(int)ModMatrixSource::Macro4];
        modSources[(int)ModMatrixSource::Macro5] = mCachedControlSources[(int)ModMatrixSource::Macro5];
        modSources[(int)ModMatrixSource::Macro6] = mCachedControlSources[(int)ModMatrixSource::Macro6];
        modSources[(int)ModMatrixSource::Macro7] = mCachedControlSources[(int)ModMatrixSource::Macro7];
        modSources[(int)ModMatrixSource::Macro8] = mCachedControlSources[(int)ModMatrixSource::Macro8];
        modSources[(int)ModMatrixSource::OscA] = mLastOscAL;
        modSources[(int)ModMatrixSource::OscB] = mLastOscBL;
        modSources[(int)ModMatrixSource::Sub] = mLastSubL;
        modSources[(int)ModMatrixSource::Noise] = mLastNoiseL;

        patch.modMatrix.evaluateAll(modSources, mCachedModDestinations);
    }
    
    const float* mModDestinations = mCachedModDestinations;

    // Audio-rate Pitch Mod (LFO + ModMatrix)
    float audioPitchMod = mModDestinations[(int)ModMatrixDestination::Pitch];
    audioPitchMod += patch.lfoDepthPitch.load(std::memory_order_relaxed) * lfoVal;

    float modulatedFreq = currentFreq * mBasePitchMultiplier;
    if (std::abs(audioPitchMod) > 0.0001f) {    
        modulatedFreq *= Utils::fastPow2(audioPitchMod / 12.0f);
    }
    modulatedFreq = std::clamp(modulatedFreq, 20.0f, mSampleRate * 0.49f);

    int oscAWave = patch.oscAWaveform.load();
    int oscBWave = patch.oscBWaveform.load();
    float oscAMix = patch.oscAMix.load();
    float oscBMix = patch.oscBMix.load();
    float noiseMix = patch.noiseMix.load();
    int noiseType = patch.noiseType.load();
    float noiseTone = patch.noiseTone.load();
    float noiseStereo = patch.noiseStereo.load();
    float subMix = patch.subMix.load();
    int subWaveform = patch.subWaveform.load();
    int subOctave = patch.subOctave.load();

    // Apply pitch modulation specific to oscillators
    float oscAPitchMod = mModDestinations[(int)ModMatrixDestination::OscAPitch] + audioPitchMod;
    float oscBPitchMod = mModDestinations[(int)ModMatrixDestination::OscBPitch] + audioPitchMod;

    float currentFreqA = currentFreq * mBasePitchMultiplier;
    float currentFreqB = currentFreq * mBasePitchMultiplier;
    if (std::abs(oscAPitchMod) > 0.0001f) currentFreqA *= Utils::fastPow2(oscAPitchMod / 12.0f);
    if (std::abs(oscBPitchMod) > 0.0001f) currentFreqB *= Utils::fastPow2(oscBPitchMod / 12.0f);

    float modulatedFreqA = std::clamp(currentFreqA * mOscADetuneMultiplier, 20.0f, 20000.0f);
    float modulatedFreqB = std::clamp(currentFreqB * mOscBDetuneMultiplier, 20.0f, 20000.0f);

    // Sub frequency
    float subFreq = currentFreq * mBasePitchMultiplier;
    if (std::abs(audioPitchMod) > 0.0001f) subFreq *= Utils::fastPow2(audioPitchMod / 12.0f);
    if (subOctave == 1) subFreq *= 0.5f; // -1 oct
    else if (subOctave == 2) subFreq *= 0.25f; // -2 oct
    subFreq = std::clamp(subFreq, 5.0f, 20000.0f);

    // Wavetable A Parameters
    int oscAWtIdx = patch.oscAWavetable.load();
    float oscAWtPos = patch.oscAWtPos.load() + mModDestinations[(int)ModMatrixDestination::OscAWtPos];
    float oscAWtMorph = patch.oscAWtMorph.load() + mModDestinations[(int)ModMatrixDestination::OscAWtMorph];
    int oscAWarpType = patch.oscAWarpType.load();
    float oscAWarp = patch.oscAWarp.load() + mModDestinations[(int)ModMatrixDestination::OscAWarp];

    // Wavetable B Parameters
    int oscBWtIdx = patch.oscBWavetable.load();
    float oscBWtPos = patch.oscBWtPos.load() + mModDestinations[(int)ModMatrixDestination::OscBWtPos];
    float oscBWtMorph = patch.oscBWtMorph.load() + mModDestinations[(int)ModMatrixDestination::OscBWtMorph];
    int oscBWarpType = patch.oscBWarpType.load();
    float oscBWarp = patch.oscBWarp.load() + mModDestinations[(int)ModMatrixDestination::OscBWarp];

    float oscAL = 0.0f, oscAR = 0.0f;
    float oscBL = 0.0f, oscBR = 0.0f;
    float subL = 0.0f;

    // Process SUB first for FM
    if (subMix > 0.001f || mModDestinations[(int)ModMatrixDestination::SubLevel] > 0.001f || patch.fmSubToOscA.load() > 0.001f || patch.fmSubToOscB.load() > 0.001f || patch.ringModOscA_Sub.load() > 0.001f || mModDestinations[(int)ModMatrixDestination::FmSubToOscA] > 0.001f || mModDestinations[(int)ModMatrixDestination::FmSubToOscB] > 0.001f || mModDestinations[(int)ModMatrixDestination::RingModOscA_Sub] > 0.001f) {
        subL = mSub.process(subWaveform, subFreq);
    }
    mLastSubL = subL;

    // Calculate FM Amounts for Osc A
    float fmAtoB = std::clamp(patch.fmOscAtoB.load() + mModDestinations[(int)ModMatrixDestination::FmOscAtoB], 0.0f, 1.0f);
    float fmBtoA = std::clamp(patch.fmOscBtoA.load() + mModDestinations[(int)ModMatrixDestination::FmOscBtoA], 0.0f, 1.0f);
    float fmSubToA = std::clamp(patch.fmSubToOscA.load() + mModDestinations[(int)ModMatrixDestination::FmSubToOscA], 0.0f, 1.0f);
    float fmSubToB = std::clamp(patch.fmSubToOscB.load() + mModDestinations[(int)ModMatrixDestination::FmSubToOscB], 0.0f, 1.0f);

    float oscAPhaseOffset = (mLastOscBL * fmBtoA * 2.0f) + (subL * fmSubToA * 2.0f);

    float oscBPhase = (oscBWave == 5) ? mWavetableB.getPhase() : mOscB.getPhase();
    bool syncA = patch.syncOscA.load() && (oscBPhase < (modulatedFreqB * 2.0f * (float)M_PI / mSampleRate));

    // Process OSC A
    if (oscAWave == 5) { // Wavetable
        float wt = mWavetableA.process(modulatedFreqA, oscAWtIdx, oscAWtPos, oscAWtMorph, oscAWarpType, oscAWarp, oscAPhaseOffset, syncA);
        oscAL = wt; oscAR = wt;
    } else if (oscAWave == 6) { // Unison (based on Sawtooth)
        mUnison.process(1, modulatedFreqA, patch.unisonDetune.load(), patch.unisonSpread.load(), patch.unisonBlend.load(), patch.unisonPhaseDrift.load(), patch.unisonPitchDrift.load(), oscAL, oscAR);
    } else {
        float sA = mOscA.process(oscAWave, modulatedFreqA, 0.5f, 0, 1.0f, oscAPhaseOffset, syncA);
        oscAL = sA; oscAR = sA;
    }
    mLastOscAL = oscAL;

    float oscBPhaseOffset = (oscAL * fmAtoB * 2.0f) + (subL * fmSubToB * 2.0f);

    float oscAPhase = (oscAWave == 5) ? mWavetableA.getPhase() : mOscA.getPhase();
    bool syncB = patch.syncOscB.load() && (oscAPhase < (modulatedFreqA * 2.0f * (float)M_PI / mSampleRate));

    // Process OSC B
    if (oscBWave == 5) { // Wavetable
        float wt = mWavetableB.process(modulatedFreqB, oscBWtIdx, oscBWtPos, oscBWtMorph, oscBWarpType, oscBWarp, oscBPhaseOffset, syncB);
        oscBL = wt; oscBR = wt;
    } else if (oscBWave == 6) { // Unison
        mUnison.process(1, modulatedFreqB, patch.unisonDetune.load(), patch.unisonSpread.load(), patch.unisonBlend.load(), patch.unisonPhaseDrift.load(), patch.unisonPitchDrift.load(), oscBL, oscBR);
    } else {
        float sB = mOscB.process(oscBWave, modulatedFreqB, 0.5f, 0, 1.0f, oscBPhaseOffset, syncB);
        oscBL = sB; oscBR = sB;
    }
    mLastOscBL = oscBL;

    // Ring Modulation
    float rmA_B = std::clamp(patch.ringModOscA_B.load() + mModDestinations[(int)ModMatrixDestination::RingModOscA_B], 0.0f, 1.0f);
    float rmA_Sub = std::clamp(patch.ringModOscA_Sub.load() + mModDestinations[(int)ModMatrixDestination::RingModOscA_Sub], 0.0f, 1.0f);

    if (rmA_B > 0.0f) {
        oscAL = oscAL * (1.0f - rmA_B) + (oscAL * oscBL) * rmA_B;
        oscAR = oscAR * (1.0f - rmA_B) + (oscAR * oscBR) * rmA_B;
    }
    if (rmA_Sub > 0.0f) {
        oscAL = oscAL * (1.0f - rmA_Sub) + (oscAL * subL) * rmA_Sub;
        oscAR = oscAR * (1.0f - rmA_Sub) + (oscAR * subL) * rmA_Sub;
    }

    // Apply Level Modulation
    float oscALevelMod = mModDestinations[(int)ModMatrixDestination::OscALevel];
    float oscBLevelMod = mModDestinations[(int)ModMatrixDestination::OscBLevel];
    float subLevelMod = mModDestinations[(int)ModMatrixDestination::SubLevel];
    float noiseLevelMod = mModDestinations[(int)ModMatrixDestination::NoiseLevel];

    float finalOscAMix = std::clamp(oscAMix + oscALevelMod, 0.0f, 2.0f);
    float finalOscBMix = std::clamp(oscBMix + oscBLevelMod, 0.0f, 2.0f);
    float finalSubMix = std::clamp(subMix + subLevelMod, 0.0f, 2.0f);
    float finalNoiseMix = std::clamp(noiseMix + noiseLevelMod, 0.0f, 2.0f);

    float oscMixHeadroom = 0.4f; // Prevent filter overload when multiple waveforms are active
    float mixedL = (oscAL * finalOscAMix + oscBL * finalOscBMix + subL * finalSubMix) * oscMixHeadroom;
    float mixedR = (oscAR * finalOscAMix + oscBR * finalOscBMix + subL * finalSubMix) * oscMixHeadroom;
    
    // Process NOISE
    if (finalNoiseMix > 0.001f || mModDestinations[(int)ModMatrixDestination::NoiseLevel] > 0.001f) {
        float nL = mNoise.process(4, 440.0f, 0.5f, noiseType, noiseTone);
        float nR = nL;
        if (noiseStereo > 0.01f) {
            // simple pseudo-stereo by getting another noise sample for R channel
            // but scaled by stereo width
            float pureL = nL;
            float pureR = mNoise.process(4, 440.0f, 0.5f, noiseType, noiseTone); // Another processed sample
            
            nR = pureL + (pureR - pureL) * noiseStereo;
        }

        // Apply dedicated noise filter
        float nLpL, nHpL, nBpL, nNotchL;
        float nLpR, nHpR, nBpR, nNotchR;

        // Run SVF for Noise
        mNoiseSvf.setParameters(patch.noiseLpFilter.load(), 0.0f, 0.0f);
        mNoiseSvf.process(nL, nLpL, nHpL, nBpL, nNotchL);
        // We reuse the single mNoiseSvf for simplicity, but strictly speaking L and R should be separated if noiseStereo is used.
        // For efficiency, we will pseudo-filter R:
        // Actually since we only need simple filtering, let's just do a 1-pole filter, or accept mono filtering state for R since noise is chaotic.
        nL = nLpL; 
        
        float hpCutoff = patch.noiseHpFilter.load();
        if (hpCutoff > 20.0f) {
            float alpha = hpCutoff / (hpCutoff + mSampleRate / (2.0f * (float)M_PI));
            mNoiseHpStateL += alpha * (nL - mNoiseHpStateL);
            mNoiseHpStateL = Utils::preventDenormal(mNoiseHpStateL);
            nL -= mNoiseHpStateL;
            
            mNoiseHpStateR += alpha * (nR - mNoiseHpStateR);
            mNoiseHpStateR = Utils::preventDenormal(mNoiseHpStateR);
            nR -= mNoiseHpStateR;
        }

        mLastNoiseL = nL;

        mixedL += nL * finalNoiseMix * oscMixHeadroom;
        mixedR += nR * finalNoiseMix * oscMixHeadroom;
    } else {
        mLastNoiseL = 0.0f;
    }


    // SVF Cutoff modulation
    float envCutoffMod = patch.filterEnvAmount.load() * filterEnvVal;
    float lfoCutoffMod = patch.lfoDepthCutoff.load() * lfoVal; // We reuse this for Filter 1
    float modWheelCutoffMod = patch.modWheel.load() * 1500.0f; // CC 1 modulates cutoff by up to +1500 Hz
    float pressureCutoffMod = mPressure * 4000.0f; // MPE pressure modulates cutoff by up to +4000 Hz
    float matrixCutoffMod = mModDestinations[(int)ModMatrixDestination::Cutoff] * 5000.0f; // Scale nicely!

    float baseCutoff = mCachedMacroDestinations[(int)ModMatrixDestination::Cutoff];
    float modulatedCutoff = baseCutoff + envCutoffMod + lfoCutoffMod + modWheelCutoffMod + pressureCutoffMod + matrixCutoffMod;

    float baseRes = mCachedMacroDestinations[(int)ModMatrixDestination::Resonance];
    float resonanceMod = mModDestinations[(int)ModMatrixDestination::Resonance];
    float finalResonance = std::clamp(baseRes + resonanceMod, 0.0f, 1.0f);

    mSvf.setParameters(modulatedCutoff, finalResonance, patch.drive.load());
    mSvfR.setParameters(modulatedCutoff, finalResonance, patch.drive.load());

    float lpL = 0.0f, hpL = 0.0f, bpL = 0.0f, notchL = 0.0f;
    float lpR = 0.0f, hpR = 0.0f, bpR = 0.0f, notchR = 0.0f;

    // Filter 2 parameters
    float baseCutoff2 = mCachedMacroDestinations[(int)ModMatrixDestination::Filter2Cutoff];
    float matrixCutoff2Mod = mModDestinations[(int)ModMatrixDestination::Filter2Cutoff] * 5000.0f;
    float modulatedCutoff2 = baseCutoff2 + (envCutoffMod * 0.5f) /* default env route for F2 */ + matrixCutoff2Mod; // we could use a dedicated env amount if we want, but letting matrix handle it is better; keeping legacy behavior simple.
    
    float baseRes2 = mCachedMacroDestinations[(int)ModMatrixDestination::Filter2Resonance];
    float resonance2Mod = mModDestinations[(int)ModMatrixDestination::Filter2Resonance];
    float finalResonance2 = std::clamp(baseRes2 + resonance2Mod, 0.0f, 1.0f);
    
    float baseDrive2 = mCachedMacroDestinations[(int)ModMatrixDestination::Filter2Drive];
    float drive2Mod = mModDestinations[(int)ModMatrixDestination::Filter2Drive];
    float finalDrive2 = std::clamp(baseDrive2 + drive2Mod, 0.0f, 10.0f);

    mSvf2.setParameters(modulatedCutoff2, finalResonance2, finalDrive2);
    mSvfR2.setParameters(modulatedCutoff2, finalResonance2, finalDrive2);

    int routingMode = patch.filterRouting.load(); // 0 = Serial, 1 = Parallel
    
    float baseBlend = mCachedMacroDestinations[(int)ModMatrixDestination::FilterBlend];
    float blendMod = mModDestinations[(int)ModMatrixDestination::FilterBlend];
    float blend = std::clamp(baseBlend + blendMod, 0.0f, 1.0f);

    float fL = 0.0f;
    float fR = 0.0f;
    
    if (patch.filter2Enable.load()) {
        if (routingMode == 0) { // Serial
            // Process Filter 1
            mSvf.process(mixedL, lpL, hpL, bpL, notchL);
            mSvfR.process(mixedR, lpR, hpR, bpR, notchR);
            
            float out1L = lpL;
            float out1R = lpR;
            if (patch.filterMode.load() == 1) { out1L = hpL; out1R = hpR; }
            else if (patch.filterMode.load() == 2) { out1L = bpL; out1R = bpR; }
            else if (patch.filterMode.load() == 3) { out1L = notchL; out1R = notchR; }

            // Process Filter 2 on output of Filter 1
            float lp2L = 0.0f, hp2L = 0.0f, bp2L = 0.0f, notch2L = 0.0f;
            float lp2R = 0.0f, hp2R = 0.0f, bp2R = 0.0f, notch2R = 0.0f;
            
            mSvf2.process(out1L, lp2L, hp2L, bp2L, notch2L);
            mSvfR2.process(out1R, lp2R, hp2R, bp2R, notch2R);
            
            float out2L = lp2L;
            float out2R = lp2R;
            if (patch.filter2Mode.load() == 1) { out2L = hp2L; out2R = hp2R; }
            else if (patch.filter2Mode.load() == 2) { out2L = bp2L; out2R = bp2R; }
            else if (patch.filter2Mode.load() == 3) { out2L = notch2L; out2R = notch2R; }

            fL = out1L * (1.0f - blend) + out2L * blend;
            fR = out1R * (1.0f - blend) + out2R * blend;
        } else { // Parallel
            // Process Filter 1 half
            mSvf.process(mixedL, lpL, hpL, bpL, notchL);
            mSvfR.process(mixedR, lpR, hpR, bpR, notchR);
            
            float out1L = lpL;
            float out1R = lpR;
            if (patch.filterMode.load() == 1) { out1L = hpL; out1R = hpR; }
            else if (patch.filterMode.load() == 2) { out1L = bpL; out1R = bpR; }
            else if (patch.filterMode.load() == 3) { out1L = notchL; out1R = notchR; }

            // Process Filter 2 half
            float lp2L = 0.0f, hp2L = 0.0f, bp2L = 0.0f, notch2L = 0.0f;
            float lp2R = 0.0f, hp2R = 0.0f, bp2R = 0.0f, notch2R = 0.0f;
            
            mSvf2.process(mixedL, lp2L, hp2L, bp2L, notch2L);
            mSvfR2.process(mixedR, lp2R, hp2R, bp2R, notch2R);
            
            float out2L = lp2L;
            float out2R = lp2R;
            if (patch.filter2Mode.load() == 1) { out2L = hp2L; out2R = hp2R; }
            else if (patch.filter2Mode.load() == 2) { out2L = bp2L; out2R = bp2R; }
            else if (patch.filter2Mode.load() == 3) { out2L = notch2L; out2R = notch2R; }

            fL = out1L * (1.0f - blend) + out2L * blend;
            fR = out1R * (1.0f - blend) + out2R * blend;
        }
    } else { // Legacy single filter logic
        mSvf.process(mixedL, lpL, hpL, bpL, notchL);
        mSvfR.process(mixedR, lpR, hpR, bpR, notchR);

        int filterMode = patch.filterMode.load();
        fL = lpL;
        fR = lpR;
        
        if (filterMode == 1) { // HP
            fL = hpL;
            fR = hpR;
        } else if (filterMode == 2) { // BP
            fL = bpL;
            fR = bpR;
        } else if (filterMode == 3) { // Notch
            fL = notchL;
            fR = notchR;
        }
    }

    // Filter Output Gain Compensation (Linear, no tanh to preserve waveform)
    float filterMakeup = 2.0f;
    fL *= filterMakeup;
    fR *= filterMakeup;

    float panMod = std::clamp(mModDestinations[(int)ModMatrixDestination::Pan], -1.0f, 1.0f);
    float panL = std::clamp(1.0f - panMod, 0.0f, 1.0f);
    float panR = std::clamp(1.0f + panMod, 0.0f, 1.0f);
    
    fL *= panL;
    fR *= panR;

    float volMod = mModDestinations[(int)ModMatrixDestination::Volume];

    // Amplitude scale
    float ampModAmount = 1.0f - (patch.lfoDepthAmp.load() * (lfoVal * 0.5f + 0.5f));
    float finalScaler = ampEnvVal * mVelocity * ampModAmount * std::clamp(1.0f + volMod, 0.0f, 2.0f);

    float vcaL = fL * finalScaler;
    float vcaR = fR * finalScaler;

    // Professional smooth saturation (Only when drive is active)
    float driveAmount = patch.drive.load();
    float finalL = vcaL;
    float finalR = vcaR;

    if (driveAmount > 0.001f) {
        float voiceSat = 1.0f + driveAmount * 1.5f;
        finalL = std::tanh(vcaL * voiceSat);
        finalR = std::tanh(vcaR * voiceSat);
    } else {
        // Prevent math errors without coloring the sound
        finalL = std::clamp(vcaL, -2.0f, 2.0f);
        finalR = std::clamp(vcaR, -2.0f, 2.0f);
    }

    outL = Utils::preventDenormal(finalL);
    outR = Utils::preventDenormal(finalR);

    if (std::isnan(outL) || std::isinf(outL)) outL = 0.0f;
    if (std::isnan(outR) || std::isinf(outR)) outR = 0.0f;
}

float Voice::process(const SynthPatch& patch, const float* globalLfoVals, const LFO* globalLfos) {
    float outL = 0.0f;
    float outR = 0.0f;
    processStereo(patch, globalLfoVals, globalLfos, outL, outR);
    return (outL + outR) * 0.5f;
}

void Voice::setTempo(float tempo) {
    for (int i = 0; i < 4; ++i) {
        mLocalLfos[i].setTempo(tempo);
    }
}
