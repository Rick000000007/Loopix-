#pragma once
#include "FxNode.h"
#include <atomic>

class DynamicEqBand {
public:
    DynamicEqBand();
    void prepare(float sampleRate);
    void setParameters(int type, float freq, float q, float gain, float thresh, float ratio, float att, float rel);
    void process(float& left, float& right);
    float getGainReduction() const { return 1.0f - mCurrentGainReduction; }

private:
    float mSampleRate = 48000.0f;
    float mEnv = 0.0f;
    float mCurrentGainReduction = 1.0f;
    
    int mType = 0; // 0=Bell, 1=LowShelf, 2=HighShelf
    float mFreq = 1000.0f;
    float mQ = 1.0f;
    float mGain = 0.0f;
    float mThresh = -20.0f;
    float mRatio = 2.0f;
    float mAtt = 0.01f;
    float mRel = 0.1f;

    class BiquadFilter* mFilterL;
    class BiquadFilter* mFilterR;
    class BiquadFilter* mDetectFilterL;
    class BiquadFilter* mDetectFilterR;
};

class DynamicEqNode : public FxNode {
public:
    DynamicEqNode();
    ~DynamicEqNode();
    void prepare(int32_t sampleRate, int32_t bufferSize) override;
    void process(float* left, float* right, int32_t frames, DspContext& context) override;
    void setParameter(int index, float value) override;
    float getParameter(int index) override;

private:
    std::atomic<float> mBandGain[4];
    std::atomic<float> mBandFreq[4];
    std::atomic<float> mBandQ[4];
    std::atomic<float> mBandType[4];
    
    std::atomic<float> mBandThresh[4];
    std::atomic<float> mBandRatio[4];
    std::atomic<float> mBandAttack[4];
    std::atomic<float> mBandRelease[4];
    
    DynamicEqBand* mBands[4];
};
