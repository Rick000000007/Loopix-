#pragma once
#include "FxNode.h"
#include <vector>
#include <atomic>

class DelayNode : public FxNode {
public:
    DelayNode();
    void prepare(int32_t sampleRate, int32_t bufferSize) override;
    void process(float* left, float* right, int32_t frames, DspContext& context) override;
    void setParameter(int index, float value) override;

private:
    float mSampleRate = 48000.0f;
    std::vector<float> mBufferL;
    std::vector<float> mBufferR;
    int mWriteIndex = 0;
    int mMaxBufferSize = 0;

    // Parameters
    std::atomic<float> mTime{0.3f};       // Seconds or beat ratio
    std::atomic<float> mFeedback{0.45f};  // 0 - 0.95
    std::atomic<float> mMix{0.35f};       // 0 - 1
    std::atomic<int> mSync{0};            // 0 = Off, 1 = Sync On
    std::atomic<int> mMode{0};            // 0 = Stereo, 1 = Ping Pong
    std::atomic<float> mModDepth{0.0018f}; // Flutter depth
    std::atomic<float> mModSpeed{1.2f};   // Flutter speed

    // Feedback modulation pointers
    float mModPhaseL = 0.0f;
    float mModPhaseR = 0.0f;
};
