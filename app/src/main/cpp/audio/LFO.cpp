#include "LFO.h"
#include <cmath>

#ifndef M_PI
#define M_PI 3.14159265358979323846
#endif

void LFO::prepare(float sampleRate) {
    mSampleRate = sampleRate;
    mPhase = 0.0f;
    mCurrentFade = 1.0f;
    mPreviousRandomValue = generateRandom();
    mNextRandomValue = generateRandom();
    mSampleAndHoldValue = generateRandom();
    mLastValue = 0.0f;
}

void LFO::setParameters(const LfoParameters& params) {
    mParams = params;
    updateRate();
}

void LFO::setTempo(float bpm) {
    if (bpm > 0.0f) {
        mBpm = bpm;
        updateRate();
    }
}

void LFO::updateRate() {
    if (mParams.sync) {
        // 0: 1/64, 1: 1/32, 2: 1/16, 3: 1/8, 4: 1/4, 5: 1/2, 6: 1Bar, 7: 2Bars, 8: 4Bars
        float beats = 1.0f;
        switch (mParams.syncRate) {
            case 0: beats = 0.0625f; break;
            case 1: beats = 0.125f; break;
            case 2: beats = 0.25f; break;
            case 3: beats = 0.5f; break;
            case 4: beats = 1.0f; break;
            case 5: beats = 2.0f; break;
            case 6: beats = 4.0f; break;
            case 7: beats = 8.0f; break;
            case 8: beats = 16.0f; break;
            default: beats = 1.0f; break;
        }
        mActualRate = (mBpm / 60.0f) / beats;
    } else {
        mActualRate = mParams.rate;
    }
}

void LFO::trigger(bool isLegato) {
    if (mParams.retriggerMode == 1) { // Free Running
        // Do nothing to phase, it's synced to global elsewhere
        if (mParams.fadeInTime > 0.001f) {
            mCurrentFade = 0.0f;
        } else {
            mCurrentFade = 1.0f;
        }
    } else if (mParams.retriggerMode == 2 && isLegato) { // Legato Continue
        // Do nothing to phase
    } else { // Retrigger
        mPhase = 0.0f;
        if (mParams.fadeInTime > 0.001f) {
            mCurrentFade = 0.0f;
        } else {
            mCurrentFade = 1.0f;
        }
        
        mPreviousRandomValue = generateRandom();
        mNextRandomValue = generateRandom();
        mSampleAndHoldValue = generateRandom();
    }
}

void LFO::syncToGlobal(const LFO& globalLfo) {
    if (mParams.retriggerMode == 1) { // Free running
        mPhase = globalLfo.getPhase();
    }
}

float LFO::generateRandom() {
    return ((float)rand() / (float)RAND_MAX) * 2.0f - 1.0f;
}

float LFO::process() {
    if (std::isnan(mPhase) || std::isinf(mPhase)) mPhase = 0.0f;
    float phaseInc = mActualRate / mSampleRate;
    
    // Apply phase offset
    float t = mPhase + mParams.phaseOffset / 360.0f;
    t -= (int)t; // fmod(t, 1.0f);
    if (t < 0.0f) t += 1.0f;

    float out = 0.0f;
    if (mParams.waveform == 0) { // Sine
        out = std::sin(t * 2.0f * M_PI);
    } else if (mParams.waveform == 1) { // Triangle
        out = 4.0f * std::fabs(t - 0.5f) - 1.0f;
    } else if (mParams.waveform == 2) { // Saw Up
        out = 2.0f * t - 1.0f;
    } else if (mParams.waveform == 3) { // Saw Down
        out = 1.0f - 2.0f * t;
    } else if (mParams.waveform == 4) { // Square
        out = (t < 0.5f) ? 1.0f : -1.0f;
    } else if (mParams.waveform == 5) { // Random (Interpolated)
        out = mPreviousRandomValue + (mNextRandomValue - mPreviousRandomValue) * t;
    } else if (mParams.waveform == 6) { // Sample & Hold
        out = mSampleAndHoldValue;
    }

    // Convert to Unipolar if needed
    if (!mParams.bipolar) {
        out = out * 0.5f + 0.5f;
    }

    // Fade In
    if (mCurrentFade < 1.0f && mParams.fadeInTime > 0.001f) {
        mCurrentFade += 1.0f / (mParams.fadeInTime * mSampleRate);
        if (mCurrentFade > 1.0f) mCurrentFade = 1.0f;
    } else if (mParams.fadeInTime <= 0.001f) {
        mCurrentFade = 1.0f;
    }
    
    out *= mCurrentFade * mParams.depth;
    mLastValue = out;

    mPhase += phaseInc;
    if (mPhase >= 1.0f) {
        mPhase -= 1.0f;
        mPreviousRandomValue = mNextRandomValue;
        mNextRandomValue = generateRandom();
        mSampleAndHoldValue = generateRandom();
    }

    return out;
}
