#pragma once
#include "FxNode.h"
#include "Utils.h"
#include <cmath>
#include <vector>

class ChorusNode : public FxNode {
public:
    ChorusNode() : FxNode(FxType::Chorus) {}

    void prepare(int32_t sampleRate, int32_t bufferSize) override {
        mSampleRate = sampleRate;
        int maxDelay = 2048;
        mDelayBufferL.assign(maxDelay, 0.0f);
        mDelayBufferR.assign(maxDelay, 0.0f);
    }

    void setParameter(int index, float value) override {
        switch (index) {
            case 0: mRate = value; break;
            case 1: mDepth = value; break;
            case 2: mMix = value; break;
        }
    }

    float getParameter(int index) override {
        switch (index) {
            case 0: return mRate;
            case 1: return mDepth;
            case 2: return mMix;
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
        
        if (checkIdleBypass(left, right, frames, context)) return;

        float phaseInc = mRate / mSampleRate;
        int maxDelay = 2048;
        float baseDelay = mSampleRate * 0.015f;
        if (baseDelay > maxDelay / 2.0f) baseDelay = maxDelay / 2.0f;
        float depthSamples = baseDelay * mDepth;

        for (int i = 0; i < frames; ++i) {
            if (mInputAnalyzer) mInputAnalyzer->process(left[i], right[i]);

            mPhase += phaseInc;
            if (mPhase >= 1.0f) mPhase -= 1.0f;

            float wave = std::sin(mPhase * 2.0f * M_PI);
            float delayL = baseDelay + wave * depthSamples;
            float delayR = baseDelay - wave * depthSamples;

            mDelayBufferL[mWriteIdx] = Utils::preventDenormal(left[i]);
            mDelayBufferR[mWriteIdx] = Utils::preventDenormal(right[i]);

            int readIdxL = (mWriteIdx - (int)delayL) % maxDelay;
            if (readIdxL < 0) readIdxL += maxDelay;
            int readIdxR = (mWriteIdx - (int)delayR) % maxDelay;
            if (readIdxR < 0) readIdxR += maxDelay;

            float outL = left[i] * (1.0f - mMix) + mDelayBufferL[readIdxL] * mMix;
            float outR = right[i] * (1.0f - mMix) + mDelayBufferR[readIdxR] * mMix;

            left[i] = Utils::preventDenormal(outL);
            right[i] = Utils::preventDenormal(outR);

            if (mOutputAnalyzer) mOutputAnalyzer->process(outL, outR);

            mWriteIdx = (mWriteIdx + 1) % maxDelay;
        }

        updateTailRMS(left, right, frames);
    }

private:
    float mSampleRate = 48000.0f;
    std::vector<float> mDelayBufferL;
    std::vector<float> mDelayBufferR;
    int mWriteIdx = 0;
    float mPhase = 0.0f;

    float mRate = 1.5f;
    float mDepth = 0.5f;
    float mMix = 0.0f;
};
