#pragma once
#include "FxNode.h"
#include <vector>
#include <atomic>

class CombFilter {
public:
    void prepare(int maxSamples);
    void setDamping(float damp) { mDamp = damp; }
    void setFeedback(float fb) { mFeedback = fb; }
    float process(float input);
    int getBufferSize() const { return mBuffer.size(); }
private:
    std::vector<float> mBuffer;
    int mIndex = 0;
    float mDamp = 0.0f;
    float mFeedback = 0.0f;
    float mStore = 0.0f;
};

class AllpassFilter {
public:
    void prepare(int maxSamples);
    void setFeedback(float fb) { mFeedback = fb; }
    float process(float input);
private:
    std::vector<float> mBuffer;
    int mIndex = 0;
    float mFeedback = 0.5f;
};

class ReverbNode : public FxNode {
public:
    ReverbNode();
    void prepare(int32_t sampleRate, int32_t bufferSize) override;
    void process(float* left, float* right, int32_t frames, DspContext& context) override;
    void setParameter(int index, float value) override; // 0 = size, 1 = damp, 2 = mix

private:
    float mSampleRate = 48000.0f;
    
    static constexpr int numCombs = 8;
    static constexpr int numAllpasses = 4;
    
    CombFilter mCombsL[numCombs];
    CombFilter mCombsR[numCombs];
    AllpassFilter mAllpassesL[numAllpasses];
    AllpassFilter mAllpassesR[numAllpasses];

    std::atomic<float> mRoomSize{0.8f};
    std::atomic<float> mDamping{0.5f};
    std::atomic<float> mMix{0.3f};
    std::atomic<float> mWidth{1.0f};
};
