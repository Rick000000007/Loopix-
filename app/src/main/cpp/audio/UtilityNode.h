#pragma once
#include "FxNode.h"
#include <atomic>

class UtilityNode : public FxNode {
public:
    UtilityNode();
    void prepare(int32_t sampleRate, int32_t bufferSize) override;
    void process(float* left, float* right, int32_t frames, DspContext& context) override;
    void setParameter(int index, float value) override;
    float getParameter(int index) override;

private:
    std::atomic<float> mGain{0.0f};
    std::atomic<float> mPan{0.0f};
    std::atomic<float> mPhaseInvL{0.0f};
    std::atomic<float> mPhaseInvR{0.0f};
    std::atomic<float> mWidth{1.0f};
    std::atomic<float> mBalance{0.0f};
    std::atomic<float> mMono{0.0f};
    std::atomic<float> mMuteL{0.0f};
    std::atomic<float> mMuteR{0.0f};
};
