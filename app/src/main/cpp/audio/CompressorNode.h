#pragma once
#include "FxNode.h"
#include <atomic>

class CompressorNode : public FxNode {
public:
    CompressorNode();
    void prepare(int32_t sampleRate, int32_t bufferSize) override;
    void process(float* left, float* right, int32_t frames, DspContext& context) override;
    void processSidechain(float* left, float* right, const float* scLeft, const float* scRight, int32_t frames, DspContext& context) override;
    void setParameter(int index, float value) override; // 0 = threshold, 1 = ratio, 2 = attack, 3 = release, 4 = makeup, 5 = sidechain enabled
    float getParameter(int index) override;

private:
    float mSampleRate = 48000.0f;
    float mEnv = 0.0f;
    
    std::atomic<float> mThreshold{-20.0f}; // dB
    std::atomic<float> mRatio{4.0f};       // 4:1
    std::atomic<float> mAttack{0.01f};     // seconds
    std::atomic<float> mRelease{0.1f};     // seconds
    std::atomic<float> mMakeup{0.0f};      // dB
    std::atomic<float> mSidechainEnabled{0.0f}; // 0 = off, 1 = on
    std::atomic<float> mCurrentGainReduction{1.0f}; // 1.0 = no reduction
};
