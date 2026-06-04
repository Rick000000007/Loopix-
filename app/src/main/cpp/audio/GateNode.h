#pragma once
#include "FxNode.h"
#include <atomic>

class GateNode : public FxNode {
public:
    GateNode();
    void prepare(int32_t sampleRate, int32_t bufferSize) override;
    void process(float* left, float* right, int32_t frames, DspContext& context) override;
    void processSidechain(float* left, float* right, const float* scLeft, const float* scRight, int32_t frames, DspContext& context) override;
    void setParameter(int index, float value) override; // 0=thresh, 1=attack, 2=hold, 3=release, 4=sidechain
    float getParameter(int index) override;

private:
    float mSampleRate = 48000.0f;
    float mEnv = 0.0f;
    float mGateGain = 1.0f;
    int mHoldCounter = 0;
    
    std::atomic<float> mThreshold{-30.0f}; // dB
    std::atomic<float> mAttack{0.005f};    // sec
    std::atomic<float> mHold{0.05f};       // sec
    std::atomic<float> mRelease{0.1f};     // sec
    std::atomic<float> mSidechainEnabled{0.0f};
    std::atomic<float> mGainReduction{1.0f};
};
