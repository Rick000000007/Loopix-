#pragma once

#include <vector>

class BrickwallLimiter {
public:
    BrickwallLimiter(int sampleRate = 48000);
    
    void setCeiling(float ceilingDb);
    void setThreshold(float thresholdDb);
    void setRelease(float releaseMs);
    
    void processBlock(float* left, float* right, int frames);

private:
    float dbToLinear(float db) const;
    
    int mSampleRate;
    float mCeilingLinear = 1.0f;
    float mThresholdLinear = 1.0f;
    float mReleaseCoef = 0.999f;
    
    float mEnvelope = 0.0f;
    
    // Simplistic lookahead buffer
    std::vector<float> mDelayL;
    std::vector<float> mDelayR;
    int mDelayIndex = 0;
    int mLookaheadSamples = 256;
};
