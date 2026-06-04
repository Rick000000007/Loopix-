#pragma once
#include "FxNode.h"
#include <atomic>

class BusCompressorNode : public FxNode {
public:
    BusCompressorNode();
    void prepare(int32_t sampleRate, int32_t bufferSize) override;
    void process(float* left, float* right, int32_t frames, DspContext& context) override;
    void setParameter(int index, float value) override; // 0=Thresh, 1=Ratio, 2=Attack, 3=Release, 4=Makeup
    float getParameter(int index) override;

private:
    float mSampleRate = 48000.0f;
    std::atomic<float> mThreshold{-20.0f}; // dB
    std::atomic<float> mRatio{4.0f}; 
    std::atomic<float> mAttack{0.03f}; // sec
    std::atomic<float> mRelease{0.4f}; // sec
    std::atomic<float> mMakeup{0.0f}; // dB
    std::atomic<float> mGainReduction{1.0f}; 

    float mEnvL = 0.0f;
    float mEnvR = 0.0f;
};
