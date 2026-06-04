#pragma once
#include "FxNode.h"
#include <cmath>

class RingModulatorNode : public FxNode {
public:
    RingModulatorNode() : FxNode(FxType::RingModulator) {}

    void prepare(int32_t sampleRate, int32_t bufferSize) override {
        mSampleRate = sampleRate;
    }

    void setParameter(int index, float value) override {
        // 0: Mix, 1: Freq, 2: Depth
        switch (index) {
            case 0: mMix = value; break;
            case 1: mFreq = value; break;
            case 2: mDepth = value; break;
        }
    }

    float getParameter(int index) override {
        switch (index) {
            case 0: return mMix;
            case 1: return mFreq;
            case 2: return mDepth;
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

        float phaseInc = mFreq / mSampleRate;

        for (int i = 0; i < frames; ++i) {
            if (mInputAnalyzer) mInputAnalyzer->process(left[i], right[i]);

            mPhase += phaseInc;
            if (mPhase >= 1.0f) mPhase -= 1.0f;

            float mod = std::sin(mPhase * 2.0f * M_PI);
            float cv = 1.0f - mDepth + mDepth * mod;

            float outL = left[i] * cv;
            float outR = right[i] * cv;

            left[i] = left[i] * (1.0f - mMix) + outL * mMix;
            right[i] = right[i] * (1.0f - mMix) + outR * mMix;

            if (mOutputAnalyzer) mOutputAnalyzer->process(left[i], right[i]);
        }
    }

private:
    float mSampleRate = 48000.0f;
    float mMix = 0.0f;
    float mFreq = 440.0f;
    float mDepth = 1.0f;
    
    float mPhase = 0.0f;
};
