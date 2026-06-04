#include "DelayNode.h"
#include "Utils.h"
#include <cmath>
#include <algorithm>

#ifndef M_PI
#define M_PI 3.14159265358979323846
#endif

DelayNode::DelayNode() : FxNode(FxType::Delay) {}

void DelayNode::prepare(int32_t sampleRate, int32_t bufferSize) {
    mSampleRate = (float)sampleRate;
    if (mSampleRate < 1000.0f) mSampleRate = 48000.0f;
    mMaxBufferSize = (int)(mSampleRate * 2.2f); // 2.2 seconds maximum delay buffer
    mBufferL.assign(mMaxBufferSize, 0.0f);
    mBufferR.assign(mMaxBufferSize, 0.0f);
    mWriteIndex = 0;
    
    mModPhaseL = 0.0f;
    mModPhaseR = 0.5f; // Offset phases initially to widen image
}

void DelayNode::setParameter(int index, float value) {
    switch (index) {
        case 0: // Time
            mTime.store(value);
            break;
        case 1: // Feedback
            mFeedback.store(std::clamp(value, 0.0f, 0.95f));
            break;
        case 2: // Wet Mix
            mMix.store(std::clamp(value, 0.0f, 1.0f));
            break;
        case 3: // Sync
            mSync.store(value > 0.5f ? 1 : 0);
            break;
        case 4: // Mode
            mMode.store(value > 0.5f ? 1 : 0);
            break;
        case 5: // Modulation Depth
            mModDepth.store(std::clamp(value, 0.0f, 0.01f));
            break;
        case 6: // Modulation Speed
            mModSpeed.store(std::clamp(value, 0.1f, 5.0f));
            break;
        default:
            break;
    }
}

void DelayNode::process(float* left, float* right, int32_t frames, DspContext& context) {
    if (isBypassed()) return;
    if (mBufferL.empty() || mBufferR.empty()) return;
    
    if (checkIdleBypass(left, right, frames, context)) return;

    // Determine target base delay time
    float delaySec = 0.3f;
    if (mSync.load() == 1) {
        float beats = 1.0f;
        float s = mTime.load();
        if (s < 0.15f) beats = 0.25f;        // 1/16 Note (0.25 beats)
        else if (s < 0.3f) beats = 0.50f;     // 1/8 Note (0.5 beats)
        else if (s < 0.45f) beats = 0.75f;    // 1/8 Dotted Note (0.75 beats)
        else if (s < 0.6f) beats = 1.00f;     // 1/4 Note (1.0 beats)
        else if (s < 0.75f) beats = 1.50f;    // 1/4 Dotted Note (1.5 beats)
        else if (s < 0.9f) beats = 2.00f;     // 1/2 Note (2.0 beats)
        else beats = 3.00f;                  // Whole Note triplet or scan

        float bpm = context.tempo;
        if (bpm < 20.0f || bpm > 350.0f) bpm = 120.0f;
        float secPerBeat = 60.0f / bpm;
        delaySec = beats * secPerBeat;
    } else {
        // Linear scale 0.0..1.0 to 0.015s..1.8s delay times
        delaySec = mTime.load() * 1.785f + 0.015f;
    }
    
    // Clamp delay time to max buffer capacity
    float maxDelaySec = (float)(mMaxBufferSize - 2) / mSampleRate;
    if (delaySec > maxDelaySec) {
        delaySec = maxDelaySec;
    }

    float fb = mFeedback.load();
    float mix = mMix.load();
    float modAmp = mModDepth.load();

    // Fractional reading interpolator lambda
    auto readInterpolated = [&](const std::vector<float>& buf, float sampleOffset) -> float {
        if (std::isnan(sampleOffset) || std::isinf(sampleOffset)) sampleOffset = 0.0f;
        float rPtr = (float)mWriteIndex - sampleOffset;

        // Wrap using fmod to prevent infinite loops from extreme values
        rPtr = std::fmod(rPtr, (float)mMaxBufferSize);
        if (rPtr < 0.0f) rPtr += (float)mMaxBufferSize;

        int idx1 = (int)rPtr;
        int idx2 = (idx1 + 1) % mMaxBufferSize;
        float frac = rPtr - (float)idx1;

        return buf[idx1] * (1.0f - frac) + buf[idx2] * frac;
    };

    for (int i = 0; i < frames; ++i) {
        // Calculate dynamic modulatated delay offsets
        float modL = std::sin(mModPhaseL) * modAmp;
        float modR = std::sin(mModPhaseR) * (modAmp * 1.15f); // asymmetrical offsets to spread stereo image

        float finalDelaySecL = std::clamp(delaySec + modL, 0.001f, 2.1f);
        float finalDelaySecR = std::clamp(delaySec + modR, 0.001f, 2.1f);

        float delaySamplesL = finalDelaySecL * mSampleRate;
        float delaySamplesR = finalDelaySecR * mSampleRate;

        // Retrieve fractional delay values (anti-click interpolator)
        float delL = readInterpolated(mBufferL, delaySamplesL);
        float delR = readInterpolated(mBufferR, delaySamplesR);

        float inL = left[i];
        float inR = right[i];

        // Route feedback (Stereo vs Ping-Pong crossover)
        if (mMode.load() == 1) { // Ping-Pong Delay
            mBufferL[mWriteIndex] = Utils::preventDenormal(inL + delR * fb);
            mBufferR[mWriteIndex] = Utils::preventDenormal(inR + delL * fb);
        } else { // Direct Stereo Delay
            mBufferL[mWriteIndex] = Utils::preventDenormal(inL + delL * fb);
            mBufferR[mWriteIndex] = Utils::preventDenormal(inR + delR * fb);
        }

        // Wet/Dry balance mix
        left[i] = inL * (1.0f - mix) + delL * mix;
        right[i] = inR * (1.0f - mix) + delR * mix;

        // Progress LFO phases
        mModPhaseL += mModSpeed.load() * 2.0f * (float)M_PI / mSampleRate;
        mModPhaseR += mModSpeed.load() * 1.12f * 2.0f * (float)M_PI / mSampleRate; // unsymmetrical rate speeds for wider chorus depth

        if (mModPhaseL >= 2.0f * (float)M_PI) mModPhaseL -= 2.0f * (float)M_PI;
        if (mModPhaseR >= 2.0f * (float)M_PI) mModPhaseR -= 2.0f * (float)M_PI;

        mWriteIndex = (mWriteIndex + 1) % mMaxBufferSize;
    }
    
    updateTailRMS(left, right, frames);
}
