#pragma once
#include "FxNode.h"
#include <atomic>

class NoiseGateProNode : public FxNode {
public:
    NoiseGateProNode();
    void prepare(int32_t sampleRate, int32_t bufferSize) override;
    void process(float* left, float* right, int32_t frames, DspContext& context) override;
    void setParameter(int index, float value) override;
    float getParameter(int index) override;
private:
    std::atomic<float> mThreshold{-40.0f};
    std::atomic<float> mAttack{0.01f};
    std::atomic<float> mHold{0.05f};
    std::atomic<float> mRelease{0.1f};
    std::atomic<float> mRange{80.0f};
    std::atomic<float> mHysteresis{3.0f};
    float mEnv = 0.0f;
    float mGainReduction = 1.0f;
    float mSampleRate = 48000.0f;
};
