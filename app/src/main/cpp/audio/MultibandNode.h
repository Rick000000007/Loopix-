#pragma once
#include "FxNode.h"
#include <atomic>

class CompressorBandEngine {
public:
    void prepare(float sampleRate);
    void setParameters(float thresh, float ratio, float att, float rel, float makeup, bool bypass, bool solo);
    void process(float& left, float& right);
    float getGainReduction() const { return 1.0f - mCurrentGainReduction; }
    
    bool isSolo() const { return mSolo; }
    bool isBypassed() const { return mBypass; }

private:
    float mSampleRate = 48000.0f;
    float mEnv = 0.0f;
    float mCurrentGainReduction = 1.0f;

    float mThresh = -20.0f;
    float mRatio = 4.0f;
    float mAtt = 0.01f;
    float mRel = 0.1f;
    float mMakeup = 0.0f;
    bool mBypass = false;
    bool mSolo = false;
};

class LinkwitzRileyCrossover {
public:
    LinkwitzRileyCrossover();
    ~LinkwitzRileyCrossover();
    void prepare(float sampleRate);
    void setFrequency(float freq);
    void process(float inL, float inR, float& lowL, float& lowR, float& highL, float& highR);

private:
    class BiquadFilter* mLowPass1L;
    class BiquadFilter* mLowPass2L;
    class BiquadFilter* mHighPass1L;
    class BiquadFilter* mHighPass2L;
    
    class BiquadFilter* mLowPass1R;
    class BiquadFilter* mLowPass2R;
    class BiquadFilter* mHighPass1R;
    class BiquadFilter* mHighPass2R;
};

class MultibandNode : public FxNode {
public:
    MultibandNode();
    ~MultibandNode();
    void prepare(int32_t sampleRate, int32_t bufferSize) override;
    void process(float* left, float* right, int32_t frames, DspContext& context) override;
    void setParameter(int index, float value) override;
    // idx layout: 
    // 0: freq1, 1: freq2, 2: freq3
    // Band N (N=0..3): 3 + N*7
    // offset 0: thresh, 1: ratio, 2: attack, 3: release, 4: makeup, 5: solo, 6: bypass
    float getParameter(int index) override;

private:
    std::atomic<float> mFreqs[3];
    std::atomic<float> mBandParams[4][7]; // 4 bands, 7 params each
    
    CompressorBandEngine mBands[4];
    LinkwitzRileyCrossover* mCross1;
    LinkwitzRileyCrossover* mCross2;
    LinkwitzRileyCrossover* mCross3;
};
