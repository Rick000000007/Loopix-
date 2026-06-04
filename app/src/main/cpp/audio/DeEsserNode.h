#pragma once

#include "FxNode.h"
#include <atomic>

class DeEsserNode : public FxNode {
public:
    DeEsserNode();
    void prepare(int32_t sampleRate, int32_t bufferSize) override;
    void process(float* left, float* right, int32_t frames, DspContext& context) override;
    void setParameter(int index, float value) override; // 0 = Freq, 1 = Threshold, 2 = Ratio, 3 = Attack, 4 = Release
    float getParameter(int index) override;

private:
    float mSampleRate = 48000.0f;
    float mEnv = 0.0f;
    
    std::atomic<float> mFreq{6000.0f};      // Hz
    std::atomic<float> mThreshold{-20.0f}; // dB
    std::atomic<float> mRatio{4.0f};       // 4:1
    std::atomic<float> mAttack{0.005f};    // seconds
    std::atomic<float> mRelease{0.05f};    // seconds
    std::atomic<float> mGainReduction{1.0f};

    class BiquadFilter* mHpL;
    class BiquadFilter* mHpR;
};
