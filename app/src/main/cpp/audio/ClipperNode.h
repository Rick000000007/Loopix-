#pragma once
#include "FxNode.h"
#include <atomic>

class ClipperNode : public FxNode {
public:
    ClipperNode();
    void prepare(int32_t sampleRate, int32_t bufferSize) override;
    void process(float* left, float* right, int32_t frames, DspContext& context) override;
    void setParameter(int index, float value) override; // 0=drive, 1=ceiling, 2=softClip
    float getParameter(int index) override;

private:
    std::atomic<float> mDrive{0.0f};    // dB
    std::atomic<float> mCeiling{0.0f};  // dB
    std::atomic<float> mSoftClip{1.0f}; // 0 = hard, 1 = soft
    std::atomic<float> mGainReduction{1.0f};
};
