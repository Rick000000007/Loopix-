#pragma once
#include "FxNode.h"
#include <atomic>

class LoudnessProcessorNode : public FxNode {
public:
    LoudnessProcessorNode();
    void prepare(int32_t sampleRate, int32_t bufferSize) override;
    void process(float* left, float* right, int32_t frames, DspContext& context) override;
    void setParameter(int index, float value) override; // 0=Target, 1=TP, 2=Dyn, 3=Match
    float getParameter(int index) override;
private:
    std::atomic<float> mTarget{-14.0f};
    std::atomic<float> mTruePeak{-1.0f};
    std::atomic<float> mDyn{50.0f};
    std::atomic<float> mMatch{0.0f};
    float mGain = 1.0f;
};
