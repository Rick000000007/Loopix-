#pragma once
#include <cstdint>
#include <cmath>
#include <algorithm>
#include <cstdlib>
#include "BiquadFilter.h"
#include "SynthPatch.h"
#include "Utils.h"
#include "LFO.h"
#include "Envelope.h"

#ifndef M_PI
#define M_PI 3.14159265358979323846
#endif

// ----------------------------------------------------
// Band-Limited BLEP/polyBLEP Oscillator
// ----------------------------------------------------
class Oscillator {
public:
    void prepare(float sampleRate) {
        mSampleRate = sampleRate;
        mPhase = 0.0f;
        mDriftOffset = 0.0f;
    }

    float polyBlep(float t, float dt) {
        if (dt <= 1e-6f) return 0.0f;
        if (t < dt) {
            t /= dt;
            return t + t - t * t - 1.0f;
        } else if (t > 1.0f - dt) {
            t = (t - 1.0f) / dt;
            return t * t + t + t + 1.0f;
        }
        return 0.0f;
    }

    float process(int waveform, float freq, float pwm = 0.5f, int noiseType = 0, float noiseTone = 1.0f, float phaseOffset = 0.0f, bool syncReset = false) {
        if (std::isnan(freq) || std::isinf(freq)) freq = 440.0f;
        if (std::isnan(mPhase) || std::isinf(mPhase)) mPhase = 0.0f;
        
        if (syncReset) {
            mPhase = 0.0f;
        }
        
        float phaseInc = freq * 2.0f * (float)M_PI / mSampleRate;

        float sample = 0.0f;
        // Float t is normalized phase roughly 0 to 1
        float t = std::fmod((mPhase + phaseOffset) / (2.0f * (float)M_PI), 1.0f);
        if (t < 0.0f) t += 1.0f;
        
        float dt = phaseInc / (2.0f * (float)M_PI);

        if (waveform == 0) { // Sine
            sample = Utils::fastSin(t * 2.0f * (float)M_PI);
        } else if (waveform == 1) { // Saw (falling)
            sample = 1.0f - 2.0f * t;
            sample += polyBlep(t, dt);
        } else if (waveform == 2) { // Square/Pulse
            sample = (t < pwm) ? 1.0f : -1.0f;
            sample += polyBlep(t, dt);
            sample -= polyBlep(std::fmod(t + 1.0f - pwm, 1.0f), dt);
        } else if (waveform == 3) { // Triangle
            float rawtriangle = 4.0f * std::fabs(t - 0.5f) - 1.0f;
            sample = rawtriangle;
        } else if (waveform == 4) { // Noise
            float white = ((float)rand() / (float)RAND_MAX) * 2.0f - 1.0f;
            
            // Basic approximation
            if (noiseType == 1) { // Pink
                mPinkNoiseEngine = 0.99886f * mPinkNoiseEngine + white * 0.0555179f;
                sample = mPinkNoiseEngine;
            } else if (noiseType == 2) { // Brown
                mBrownNoiseEngine = (lastBrownNoise + (0.02f * white)) / 1.02f;
                lastBrownNoise = mBrownNoiseEngine;
                sample = mBrownNoiseEngine * 3.5f; // Gain compensation
            } else if (noiseType == 3) { // Digital (Sample and Hold noise)
                if (std::fmod(mPhase, 2.0f * (float)M_PI) < phaseInc * 8.0f) {
                    mDigitalNoiseEngine = white;
                }
                sample = mDigitalNoiseEngine;
            } else if (noiseType == 4) { // Vinyl (Crackles)
                mPinkNoiseEngine = 0.99886f * mPinkNoiseEngine + white * 0.0555179f;
                sample = mPinkNoiseEngine * 0.5f;
                if (((float)rand() / (float)RAND_MAX) < 0.001f) {
                    sample += white * 4.0f; // Crackle spike
                }
            } else if (noiseType == 5) { // Air (High passed noise)
                mAirNoiseEngineState = 0.8f * mAirNoiseEngineState + white * 0.2f;
                sample = white - mAirNoiseEngineState; 
                sample *= 1.5f;
            } else { // White
                sample = white;
            }
            
            // Noise Tone (simple 1-pole LP)
            float toneFilterCutoff = 0.05f + (noiseTone * 0.95f);
            mNoiseToneState += toneFilterCutoff * (sample - mNoiseToneState);
            mNoiseToneState = Utils::preventDenormal(mNoiseToneState);
            sample = mNoiseToneState;
        }

        if (std::isnan(sample) || std::isinf(sample)) sample = 0.0f;

        mPhase += phaseInc;
        if (mPhase >= 2.0f * (float)M_PI) mPhase -= 2.0f * (float)M_PI;

        return sample;
    }

    void setPhase(float p) { mPhase = p; }
    float getPhase() const { return mPhase; }

private:
    float mSampleRate = 48000.0f;
    float mPhase = 0.0f;
    float mDriftOffset = 0.0f;
    float mPinkNoiseEngine = 0.0f;
    float mBrownNoiseEngine = 0.0f;
    float lastBrownNoise = 0.0f;
    float mNoiseToneState = 0.0f;
    float mDigitalNoiseEngine = 0.0f;
    float mAirNoiseEngineState = 0.0f;
};

// ----------------------------------------------------
// Unison Stereo Supersaw Engine
// ----------------------------------------------------
class UnisonOscillator {
public:
    void prepare(float sampleRate) {
        mSampleRate = sampleRate;
        for (int i = 0; i < 5; ++i) {
            mOscs[i].prepare(sampleRate);
            mOscs[i].setPhase(((float)rand() / (float)RAND_MAX) * 2.0f * (float)M_PI);
        }
    }

    void trigger() {
        for (int i = 0; i < 5; ++i) {
            mPitchDrifts[i] = ((float)rand() / (float)RAND_MAX) * 2.0f - 1.0f;
            mPhaseDrifts[i] = ((float)rand() / (float)RAND_MAX) * 2.0f - 1.0f;
        }
    }

    void process(int waveform, float baseFreq, float detune, float spread, float blend, float phaseDriftAmt, float pitchDriftAmt, float& outL, float& outR) {
        outL = 0.0f;
        outR = 0.0f;

        // 5 detuned unison voices
        float freqs[5];
        float pans[5];
        float randPitch = mPitchDrifts[0]; // -1 to 1

        freqs[0] = baseFreq * (1.0f + (randPitch * pitchDriftAmt * 0.01f));
        pans[0] = 0.5f; // Root in center

        for (int i = 1; i <= 2; ++i) {
            float detuneFactor = (float)i * detune * 0.12f; // scale detuning
            
            float pD1 = mPitchDrifts[i * 2 - 1];
            float pD2 = mPitchDrifts[i * 2];
            
            freqs[i * 2 - 1] = baseFreq * Utils::fastPow2((detuneFactor + pD1 * pitchDriftAmt) / 12.0f);
            freqs[i * 2]     = baseFreq * Utils::fastPow2((-detuneFactor + pD2 * pitchDriftAmt) / 12.0f);

            float spreadFactor = (float)i * spread * 0.45f;
            pans[i * 2 - 1] = std::clamp(0.5f - spreadFactor, 0.0f, 1.0f);
            pans[i * 2]     = std::clamp(0.5f + spreadFactor, 0.0f, 1.0f);
        }

        for (int i = 0; i < 5; ++i) {
            float phaseOff = mPhaseDrifts[i] * phaseDriftAmt;
            float s = mOscs[i].process(waveform, freqs[i], 0.5f, 0, 1.0f, phaseOff);
            float vol = (i == 0) ? (1.0f - blend * 0.4f) : (blend * 0.35f);

            float leftPan = std::sqrt(1.0f - pans[i]);
            float rightPan = std::sqrt(pans[i]);

            outL += s * vol * leftPan;
            outR += s * vol * rightPan;
        }

        outL *= 0.38f;
        outR *= 0.38f;
    }

private:
    float mSampleRate = 48000.0f;
    Oscillator mOscs[5];
    float mPitchDrifts[5] = {0.0f};
    float mPhaseDrifts[5] = {0.0f};
};

// ----------------------------------------------------
// Morphing Scanning Wavetable Engine
// ----------------------------------------------------
class WavetableOscillator {
public:
    static const int TABLE_SIZE = 512;
    static const int NUM_FRAMES = 16;
    static const int NUM_TABLES = 6;
    
    static float sTables[NUM_TABLES][NUM_FRAMES][TABLE_SIZE];
    static bool sInitialized;

    static void initGlobalTables() {
        if (sInitialized) return;
        
        for (int tIdx = 0; tIdx < NUM_TABLES; ++tIdx) {
            for (int fIdx = 0; fIdx < NUM_FRAMES; ++fIdx) {
                float morph = (float)fIdx / (NUM_FRAMES - 1); // 0.0 to 1.0
                for (int i = 0; i < TABLE_SIZE; ++i) {
                    float t = (float)i / TABLE_SIZE;
                    float phase = t * 2.0f * (float)M_PI;
                    float val = 0.0f;

                    if (tIdx == 0) {
                        // 0: Basic Analog (Sine -> Tri -> Saw -> Square)
                        if (morph < 0.33f) {
                            float m = morph / 0.33f;
                            float sine = Utils::fastSin(phase);
                            float tri = 4.0f * std::fabs(t - 0.5f) - 1.0f;
                            val = sine * (1.0f - m) + tri * m;
                        } else if (morph < 0.66f) {
                            float m = (morph - 0.33f) / 0.33f;
                            float tri = 4.0f * std::fabs(t - 0.5f) - 1.0f;
                            float saw = 2.0f * t - 1.0f;
                            val = tri * (1.0f - m) + saw * m;
                        } else {
                            float m = (morph - 0.66f) / 0.34f;
                            float saw = 2.0f * t - 1.0f;
                            float sq = (t < 0.5f) ? 1.0f : -1.0f;
                            val = saw * (1.0f - m) + sq * m;
                        }
                    } else if (tIdx == 1) {
                        // 1: Modern Digital (Additive Harmonics sweeping)
                        for (int h = 1; h <= 10; ++h) {
                            float amp = Utils::fastExp(-h * (1.0f - morph + 0.1f)) / h;
                            val += Utils::fastSin(phase * h) * amp;
                        }
                    } else if (tIdx == 2) {
                        // 2: Harmonic (Odd to Even harmonics morph)
                        for (int h = 1; h <= 12; ++h) {
                            float amp = 0.0f;
                            if (h % 2 != 0) amp = (1.0f - morph) / h; // Odd
                            else amp = morph / h; // Even
                            val += Utils::fastSin(phase * h) * amp;
                        }
                    } else if (tIdx == 3) {
                        // 3: Vocal (Formant sweeping)
                        float f1 = 2.0f + morph * 2.0f; // Formant 1 harmonic
                        float f2 = 5.0f - morph * 2.0f; // Formant 2 harmonic
                        val = Utils::fastSin(phase) + 0.6f * Utils::fastSin(phase * f1) + 0.3f * Utils::fastSin(phase * f2);
                    } else if (tIdx == 4) {
                        // 4: Metallic (FM-like spectra)
                        float modPhase = Utils::fastSin(phase * (2.0f + morph * 4.0f));
                        val = Utils::fastSin(phase + modPhase * (1.0f + morph * 3.0f));
                    } else if (tIdx == 5) {
                        // 5: Experimental (Folded/Chaotic)
                        val = Utils::fastSin(phase * (1.0f + morph));
                        val = Utils::fastSin(val * 4.0f * (1.0f + morph)); // phase mod self
                    }
                    
                    sTables[tIdx][fIdx][i] = std::clamp(val, -1.0f, 1.0f);
                }
            }
        }
        sInitialized = true;
    }

    void prepare(float sampleRate) {
        initGlobalTables();
        mSampleRate = sampleRate;
        mPhase = 0.0f;
    }

    float getPhase() const { return mPhase; }

    float process(float freq, int tableIndex, float wtPos, float wtMorph, int warpType, float warpAmount, float phaseOffset = 0.0f, bool syncReset = false) {
        if (std::isnan(freq) || std::isinf(freq)) freq = 440.0f;
        if (std::isnan(wtPos) || std::isinf(wtPos)) wtPos = 0.0f;
        if (std::isnan(mPhase) || std::isinf(mPhase)) mPhase = 0.0f;
        
        if (syncReset) {
            mPhase = 0.0f;
        }

        tableIndex = std::clamp(tableIndex, 0, NUM_TABLES - 1);
        wtPos = std::clamp(wtPos, 0.0f, 1.0f);
        wtMorph = std::clamp(wtMorph, 0.0f, 1.0f);
        warpAmount = std::clamp(warpAmount, 0.0f, 1.0f);

        // Frame Interpolation Math
        float frameFloat = wtPos * (NUM_FRAMES - 1);
        int frameIndex1 = (int)frameFloat;
        int frameIndex2 = std::min(frameIndex1 + 1, NUM_FRAMES - 1);
        float morphFrac = frameFloat - frameIndex1;
        morphFrac *= wtMorph; // Control crossfade vs step

        // Phase Warping Calculate
        float t = std::fmod((mPhase + phaseOffset) / (2.0f * (float)M_PI), 1.0f); // normalized 0 to 1
        if (t < 0.0f) t += 1.0f;
        
        if (warpAmount > 0.0f) {
            switch(warpType) {
                case 1: // Bend (Asymmetric Squeeze)
                    t = std::pow(t, 1.0f + warpAmount * 3.0f);
                    break;
                case 2: // Phase Mirror
                    if (t > 0.5f) {
                        t = 1.0f - (t - 0.5f) * (1.0f - warpAmount);
                    }
                    break;
                case 3: // Fold (Wavefolder approximation on phase)
                    t = std::fmod(t * (1.0f + warpAmount * 4.0f), 1.0f);
                    if (t > 0.5f) t = 1.0f - t;
                    t *= 2.0f;
                    break;
                case 4: // Sync Warp
                    t = std::fmod(t * (1.0f + warpAmount * 4.0f), 1.0f);
                    break;
                default: 
                    break;
            }
        }
        
        t = std::clamp(t, 0.0f, 1.0f);
        
        // Scan Wavetable
        float floatIndex = t * TABLE_SIZE;
        int index1 = (int)floatIndex;
        if (index1 < 0) index1 = 0;
        if (index1 >= TABLE_SIZE) index1 = TABLE_SIZE - 1;
        int index2 = (index1 + 1) % TABLE_SIZE;
        float frac = floatIndex - index1;

        // Lookup
        float frame1_val = sTables[tableIndex][frameIndex1][index1] * (1.0f - frac) + sTables[tableIndex][frameIndex1][index2] * frac;
        float frame2_val = sTables[tableIndex][frameIndex2][index1] * (1.0f - frac) + sTables[tableIndex][frameIndex2][index2] * frac;

        float sample = frame1_val * (1.0f - morphFrac) + frame2_val * morphFrac;

        float phaseInc = freq * 2.0f * (float)M_PI / mSampleRate;
        mPhase += phaseInc;
        if (mPhase >= 2.0f * (float)M_PI) mPhase -= 2.0f * (float)M_PI;

        return sample;
    }

private:
    float mSampleRate = 48000.0f;
    float mPhase = 0.0f;
};

// ----------------------------------------------------
// Glide / Portamento System
// ----------------------------------------------------
class GlideEngine {
public:
    void prepare(float sampleRate) {
        mSampleRate = sampleRate;
        mCurrentFreq = 0.0f;
        mTargetFreq = 0.0f;
        mGlideRate = 0.0f;
    }

    void trigger(float prevFreq, float targetFreq, float glideTime) {
        mTargetFreq = targetFreq;
        if (prevFreq > 20.0f && glideTime > 0.001f) {
            mCurrentFreq = prevFreq;
            mGlideRate = Utils::fastExp(-1.0f / (glideTime * mSampleRate));
        } else {
            mCurrentFreq = targetFreq;
            mGlideRate = 0.0f;
        }
    }

    float process() {
        if (std::isnan(mTargetFreq) || std::isinf(mTargetFreq)) mTargetFreq = 440.0f;
        if (std::isnan(mCurrentFreq) || std::isinf(mCurrentFreq)) mCurrentFreq = mTargetFreq;

        if (mGlideRate > 0.0f) {
            mCurrentFreq = mTargetFreq + (mCurrentFreq - mTargetFreq) * mGlideRate;
            if (std::abs(mCurrentFreq - mTargetFreq) < 0.1f) {
                mCurrentFreq = mTargetFreq;
                mGlideRate = 0.0f;
            }
        } else {
            mCurrentFreq = mTargetFreq;
        }
        return mCurrentFreq;
    }

    float getCurrentFrequency() const { return mCurrentFreq; }

private:
    float mSampleRate = 48000.0f;
    float mCurrentFreq = 0.0f;
    float mTargetFreq = 0.0f;
    float mGlideRate = 0.0f;
};

// ----------------------------------------------------
// Zero-Delay Feedback (ZDF) State Variable Filter
// ----------------------------------------------------
class StateVariableFilter {
public:
    void prepare(float sampleRate) {
        mSampleRate = sampleRate;
        ic1eq = 0.0f;
        ic2eq = 0.0f;
    }

    void setParameters(float cutoffHz, float resonance, float drive = 0.0f) {
        mCutoff = std::clamp(cutoffHz, 20.0f, mSampleRate * 0.49f);
        // Map 0.0 - 1.0 resonance to Q values from 0.707 to 10.0 (musical peak)
        float qVal = 0.707f + (resonance * 9.293f);
        mResonance = qVal; 
        
        mDrive = std::clamp(drive, 0.0f, 1.0f);
    }

    void process(float input, float& lp, float& hp, float& bp, float& notch) {
        input = Utils::preventDenormal(input);
        
        float g = std::tan((float)M_PI * mCutoff / mSampleRate);
        float q = 1.0f / (2.0f * mResonance);

        float h = 1.0f / (1.0f + 2.0f * q * g + g * g);

        hp = (input - (2.0f * q + g) * ic1eq - ic2eq) * h;
        bp = g * hp + ic1eq;
        lp = g * bp + ic2eq;
        notch = hp + lp;

        if (mDrive > 0.01f) {
            float sat = lp * (1.0f + mDrive * 2.5f);
            lp = std::tanh(sat) / (1.0f + mDrive * 0.5f);
        }

        ic1eq = 2.0f * bp - ic1eq;
        ic2eq = 2.0f * lp - ic2eq;
        
        ic1eq = Utils::preventDenormal(ic1eq);
        ic2eq = Utils::preventDenormal(ic2eq);

        if (std::isnan(ic1eq) || std::isinf(ic1eq)) ic1eq = 0.0f;
        if (std::isnan(ic2eq) || std::isinf(ic2eq)) ic2eq = 0.0f;
    }

private:
    float mSampleRate = 48000.0f;
    float mCutoff = 1000.0f;
    float mResonance = 0.707f;
    float mDrive = 0.0f;

    float ic1eq = 0.0f;
    float ic2eq = 0.0f;
};

// ----------------------------------------------------
// Synthesizer Voice Class
// ----------------------------------------------------
class Voice {
public:
    Voice();
    void prepare(int32_t sampleRate);
    void noteOn(int note, float velocity, int channel, float prevFreq = 0.0f, float glideTime = 0.0f, bool isLegato = false);
    void noteOff();
    void setTempo(float tempo);
    void updateEnvelopes(const SynthPatch& patch);
    void evaluateModMatrixAtBlockBoundary(const SynthPatch& patch, const float* globalLfoVals, const LFO* globalLfos);
    
    // Core Processing Signatures
    float process(const SynthPatch& patch, const float* globalLfoVals, const LFO* globalLfos);
    void processStereo(const SynthPatch& patch, const float* globalLfoVals, const LFO* globalLfos, float& outL, float& outR);
    
    int mControlRateCounter = 0;

    bool isActive() const { return mAmpEnv.isActive(); }
    bool isReleasing() const { return mAmpEnv.isReleasing(); }
    void kill();
    int getNote() const { return mNote; }
    int getChannel() const { return mChannel; }
    void setPitchBend(float pb);
    void setPressure(float p);
    void setTimbre(float t);
    float getFrequency() const;

    uint64_t mVoiceId = 0;

private:
    int mNote = -1;
    int mChannel = -1; // Added for MPE
    float mVelocity = 0.0f;
    float mPitchBend = 0.0f;
    float mPressure = 0.0f;
    float mTimbre = 0.5f; // CC74 typically starts at 64
    float mBaseFreq = 0.0f;
    int32_t mSampleRate = 48000;

    LFO mLocalLfos[4];

    Oscillator mOscA;
    Oscillator mOscB;
    Oscillator mSub; // Added Sub Oscillator
    Oscillator mNoise;
    StateVariableFilter mNoiseSvf;
    float mNoiseHpStateL = 0.0f;
    float mNoiseHpStateR = 0.0f;
    UnisonOscillator mUnison;
    WavetableOscillator mWavetableA;
    WavetableOscillator mWavetableB;
    GlideEngine mGlide;

public:
    Envelope mAmpEnv;
    Envelope mFilterEnv;
    Envelope mModEnv;

    float mCachedModDestinations[(int)ModMatrixDestination::COUNT] = {0.0f};
    float mCachedControlSources[(int)ModMatrixSource::COUNT] = {0.0f};
    
    // Per-block cached variables
    float mCachedMacroDestinations[(int)ModMatrixDestination::COUNT] = {0.0f};
    float mOscADetuneMultiplier = 1.0f;
    float mOscBDetuneMultiplier = 1.0f;
    float mBasePitchMultiplier = 1.0f;

    StateVariableFilter mSvf;
    StateVariableFilter mSvfR;
    StateVariableFilter mSvf2;
    StateVariableFilter mSvfR2;

public:
    float mLastOscAL = 0.0f;
    float mLastOscBL = 0.0f;
    float mLastSubL = 0.0f;
    float mLastNoiseL = 0.0f;
};
