#pragma once
#include "FxNode.h"
#include <atomic>

class TransientShaperNode : public FxNode {
public:
    TransientShaperNode();
    void prepare(int32_t sampleRate, int32_t bufferSize) override;
    void process(float* left, float* right, int32_t frames, DspContext& context) override;
    void setParameter(int index, float value) override; // 0=Attack, 1=Sustain, 2=OutputGain
    float getParameter(int index) override;

private:
    float mSampleRate = 48000.0f;
    std::atomic<float> mAttack{0.0f}; // -1.0 to 1.0
    std::atomic<float> mSustain{0.0f}; // -1.0 to 1.0
    std::atomic<float> mOutputGain{0.0f}; // dB

    float mEnvSlow = 0.0f;
    float mEnvFast = 0.0f;
};
