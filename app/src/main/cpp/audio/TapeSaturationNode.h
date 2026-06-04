#pragma once
#include "FxNode.h"
#include <atomic>

class TapeSaturationNode : public FxNode {
public:
    TapeSaturationNode();
    void prepare(int32_t sampleRate, int32_t bufferSize) override;
    void process(float* left, float* right, int32_t frames, DspContext& context) override;
    void setParameter(int index, float value) override; // 0=Drive, 1=Bias, 2=Mix
    float getParameter(int index) override;

private:
    float mSampleRate = 48000.0f;
    std::atomic<float> mDrive{0.0f}; // dB
    std::atomic<float> mBias{0.0f}; // Offset to asymmetry (-1 to 1)
    std::atomic<float> mMix{1.0f}; // 0 to 1
    
    float mStateL = 0.0f;
    float mStateR = 0.0f;
};
