#pragma once
#include "FxNode.h"
#include "BiquadFilter.h"
#include <atomic>

class DistortionNode : public FxNode {
public:
    DistortionNode();
    void prepare(int32_t sampleRate, int32_t bufferSize) override;
    void process(float* left, float* right, int32_t frames, DspContext& context) override;
    void setParameter(int index, float value) override; 

private:
    std::atomic<float> mDrive{1.0f}; // 1.0 = no drive, up to 40.0
    std::atomic<float> mMix{1.0f};
    std::atomic<int> mMode{0}; // 0=Tube, 1=Tape, 2=Soft, 3=Hard, 4=Foldback, 5=Bitcrush
    std::atomic<float> mTone{20000.0f}; // Lowpass filter
    std::atomic<float> mBias{0.0f}; 
    std::atomic<float> mBitDepth{16.0f};
    std::atomic<float> mRateReduction{1.0f};

    BiquadFilter mPostFilterL;
    BiquadFilter mPostFilterR;
    
    float mSampleRate = 48000.0f;
    float mPhaseAcc = 0.0f;
    float mHeldSampleL = 0.0f;
    float mHeldSampleR = 0.0f;
};
