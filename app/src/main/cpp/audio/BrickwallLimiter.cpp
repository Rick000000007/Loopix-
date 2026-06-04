#include "BrickwallLimiter.h"
#include <cmath>
#include <algorithm>

BrickwallLimiter::BrickwallLimiter(int sampleRate) : mSampleRate(sampleRate) {
    mLookaheadSamples = sampleRate / 1000 * 2; // 2ms lookahead
    mDelayL.resize(mLookaheadSamples, 0.0f);
    mDelayR.resize(mLookaheadSamples, 0.0f);
    
    setCeiling(-0.1f);
    setThreshold(0.0f);
    setRelease(100.0f);
}

void BrickwallLimiter::setCeiling(float ceilingDb) {
    mCeilingLinear = dbToLinear(ceilingDb);
}

void BrickwallLimiter::setThreshold(float thresholdDb) {
    mThresholdLinear = dbToLinear(thresholdDb);
}

void BrickwallLimiter::setRelease(float releaseMs) {
    mReleaseCoef = std::exp(-1.0f / (0.001f * releaseMs * mSampleRate));
}

float BrickwallLimiter::dbToLinear(float db) const {
    return std::pow(10.0f, db / 20.0f);
}

void BrickwallLimiter::processBlock(float* left, float* right, int frames) {
    for (int i = 0; i < frames; ++i) {
        float l = left[i];
        float r = right[i];
        
        // Input gain (from threshold)
        float inGain = mCeilingLinear / (mThresholdLinear + 1e-6f);
        l *= inGain;
        r *= inGain;
        
        float peak = std::max(std::abs(l), std::abs(r));
        
        // Instant attack, smooth release
        if (peak > mEnvelope) {
            mEnvelope = peak;
        } else {
            mEnvelope = mEnvelope * mReleaseCoef + peak * (1.0f - mReleaseCoef);
        }
        
        float gain = 1.0f;
        if (mEnvelope > mCeilingLinear) {
            gain = mCeilingLinear / mEnvelope;
        }
        
        mDelayL[mDelayIndex] = l;
        mDelayR[mDelayIndex] = r;
        
        int readIndex = (mDelayIndex + 1) % mLookaheadSamples;
        left[i] = mDelayL[readIndex] * gain;
        right[i] = mDelayR[readIndex] * gain;
        
        mDelayIndex = readIndex;
    }
}
