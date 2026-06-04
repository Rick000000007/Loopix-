#pragma once

#include <vector>

class LUFSMeter {
public:
    LUFSMeter(int sampleRate = 48000);
    
    void process(float left, float right);
    
    float getMomentaryLUFS() const;
    float getShortTermLUFS() const;
    float getIntegratedLUFS() const;
    
private:
    int mSampleRate;
    
    // Simplistic placeholders for K-weighted filter history
    float mZ1_L = 0, mZ2_L = 0, mZ1_R = 0, mZ2_R = 0;
    
    // Windows for momentary (400ms) and short-term (3s)
    std::vector<float> mMomentaryWindowL;
    std::vector<float> mMomentaryWindowR;
    int mMomentaryIndex = 0;
    
    std::vector<float> mShortTermWindowL;
    std::vector<float> mShortTermWindowR;
    int mShortTermIndex = 0;
    
    float mIntegratedSum = 0;
    long long mIntegratedCount = 0;
};
