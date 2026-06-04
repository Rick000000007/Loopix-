#pragma once
#include "FxNode.h"
#include <cmath>

class BitCrusherNode : public FxNode {
public:
    BitCrusherNode() : FxNode(FxType::BitCrusher) {}

    void prepare(int32_t sampleRate, int32_t bufferSize) override {
        mSampleRate = sampleRate;
    }

    void setParameter(int index, float value) override {
        // 0: Mix, 1: BitDepth, 2: Rate
        switch (index) {
            case 0: mMix = value; break;
            case 1: mBitDepth = value; break;
            case 2: mRateParam = value; break;
        }
    }

    float getParameter(int index) override {
        switch (index) {
            case 0: return mMix;
            case 1: return mBitDepth;
            case 2: return mRateParam;
        }
        return 0.0f;
    }

    void process(float* left, float* right, int32_t frames, DspContext& context) override {
        if (mBypass.load() || mMix < 0.01f) {
            if (mInputAnalyzer || mOutputAnalyzer) {
                for (int i = 0; i < frames; ++i) {
                    if (mInputAnalyzer) mInputAnalyzer->process(left[i], right[i]);
                    if (mOutputAnalyzer) mOutputAnalyzer->process(left[i], right[i]);
                }
            }
            return;
        }

        float steps = std::pow(2.0f, mBitDepth);
        float stepSize = 2.0f / steps;
        
        float holdSamples = 1.0f / mRateParam;
        if (holdSamples < 1.0f) holdSamples = 1.0f;

        for (int i = 0; i < frames; ++i) {
            if (mInputAnalyzer) mInputAnalyzer->process(left[i], right[i]);

            mPhase += 1.0f;
            if (mPhase >= holdSamples) {
                mPhase -= holdSamples;

                // Quantize
                float l = left[i];
                float r = right[i];
                
                mHeldL = std::floor(l / stepSize + 0.5f) * stepSize;
                mHeldR = std::floor(r / stepSize + 0.5f) * stepSize;
            }

            left[i] = left[i] * (1.0f - mMix) + mHeldL * mMix;
            right[i] = right[i] * (1.0f - mMix) + mHeldR * mMix;

            if (mOutputAnalyzer) mOutputAnalyzer->process(left[i], right[i]);
        }
    }

private:
    float mSampleRate = 48000.0f;
    float mMix = 0.0f;
    float mBitDepth = 16.0f;
    float mRateParam = 1.0f; // 1.0 = native sample rate

    float mPhase = 0.0f;
    float mHeldL = 0.0f;
    float mHeldR = 0.0f;
};
