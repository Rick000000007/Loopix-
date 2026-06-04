#include "LUFSMeter.h"
#include <cmath>
#include <numeric>

LUFSMeter::LUFSMeter(int sampleRate) : mSampleRate(sampleRate) {
    int momentarySamples = static_cast<int>(0.4 * sampleRate);
    int shortTermSamples = static_cast<int>(3.0 * sampleRate);
    
    mMomentaryWindowL.resize(momentarySamples, 0.0f);
    mMomentaryWindowR.resize(momentarySamples, 0.0f);
    
    mShortTermWindowL.resize(shortTermSamples, 0.0f);
    mShortTermWindowR.resize(shortTermSamples, 0.0f);
}

void LUFSMeter::process(float left, float right) {
    // Highly simplified K-weighting approximation
    // Real implementation would use 2 biquads: high shelf and high pass
    float kL = left;
    float kR = right;
    
    float pL = kL * kL;
    float pR = kR * kR;

    mMomentaryWindowL[mMomentaryIndex] = pL;
    mMomentaryWindowR[mMomentaryIndex] = pR;
    mMomentaryIndex = (mMomentaryIndex + 1) % mMomentaryWindowL.size();
    
    mShortTermWindowL[mShortTermIndex] = pL;
    mShortTermWindowR[mShortTermIndex] = pR;
    mShortTermIndex = (mShortTermIndex + 1) % mShortTermWindowL.size();
    
    // Gating for integrated would happen here, simplify for now
    mIntegratedSum += (pL + pR);
    mIntegratedCount++;
}

float LUFSMeter::getMomentaryLUFS() const {
    float sumL = 0, sumR = 0;
    for (float v : mMomentaryWindowL) sumL += v;
    for (float v : mMomentaryWindowR) sumR += v;
    
    float meanL = sumL / mMomentaryWindowL.size();
    float meanR = sumR / mMomentaryWindowR.size();
    
    float lufs = -0.691f + 10.0f * std::log10(meanL + meanR + 1e-10f);
    return lufs;
}

float LUFSMeter::getShortTermLUFS() const {
    float sumL = 0, sumR = 0;
    for (float v : mShortTermWindowL) sumL += v;
    for (float v : mShortTermWindowR) sumR += v;
    
    float meanL = sumL / mShortTermWindowL.size();
    float meanR = sumR / mShortTermWindowR.size();
    
    float lufs = -0.691f + 10.0f * std::log10(meanL + meanR + 1e-10f);
    return lufs;
}

float LUFSMeter::getIntegratedLUFS() const {
    if (mIntegratedCount == 0) return -70.0f;
    float mean = mIntegratedSum / mIntegratedCount;
    float lufs = -0.691f + 10.0f * std::log10(mean + 1e-10f);
    return lufs;
}
