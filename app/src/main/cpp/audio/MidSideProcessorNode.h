#pragma once
#include "FxNode.h"
#include <atomic>

class MidSideProcessorNode : public FxNode {
public:
    MidSideProcessorNode();
    void prepare(int32_t sampleRate, int32_t bufferSize) override;
    void process(float* left, float* right, int32_t frames, DspContext& context) override;
    void setParameter(int index, float value) override; // 0=MidLvl, 1=SideLvl, 2=MidW, 3=SideW, 4=MidSolo, 5=SideSolo
    float getParameter(int index) override;
private:
    std::atomic<float> mMidLvl{0.0f};
    std::atomic<float> mSideLvl{0.0f};
    std::atomic<float> mMidW{1.0f};
    std::atomic<float> mSideW{1.0f};
    std::atomic<float> mMidSolo{0.0f};
    std::atomic<float> mSideSolo{0.0f};
};
