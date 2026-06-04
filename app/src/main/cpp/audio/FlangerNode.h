#pragma once
#include "FxNode.h"
#include "Utils.h"
#include <cmath>
#include <vector>

class FlangerNode : public FxNode {
public:
    FlangerNode() : FxNode(FxType::Flanger) {}

    void prepare(int32_t sampleRate, int32_t bufferSize) override {
        mSampleRate = sampleRate;
        int maxDelay = (int)(mSampleRate * 0.05f); // 50ms buffer
        if (maxDelay < 2) maxDelay = 2;
        mDelayBufferL.assign(maxDelay, 0.0f);
        mDelayBufferR.assign(maxDelay, 0.0f);
        mMaxDelay = maxDelay;
    }

    void setParameter(int index, float value) override {
        // 0: Mix, 1: Rate, 2: Depth, 3: Feedback
        switch (index) {
            case 0: mMix = value; break;
            case 1: mRate = value; break;
            case 2: mDepth = value; break;
            case 3: mFeedback = value; break;
        }
    }

    float getParameter(int index) override {
        switch (index) {
            case 0: return mMix;
            case 1: return mRate;
            case 2: return mDepth;
            case 3: return mFeedback;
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
        float baseDelay = 0.001f * mSampleRate; // 1ms
        float depthSamples = 0.005f * mSampleRate * mDepth; // up to +5ms

        for (int i = 0; i < frames; ++i) {
            if (mInputAnalyzer) mInputAnalyzer->process(left[i], right[i]);

            mPhase += phaseInc;
            if (mPhase >= 1.0f) mPhase -= 1.0f;

            float wave = (std::sin(mPhase * 2.0f * M_PI) + 1.0f) * 0.5f;
            float delay = baseDelay + wave * depthSamples;

            float inL = Utils::preventDenormal(left[i] + mLastOutL * mFeedback);
            float inR = Utils::preventDenormal(right[i] + mLastOutR * mFeedback);

            mDelayBufferL[mWriteIdx] = inL;
            mDelayBufferR[mWriteIdx] = inR;

            float fReadIdx = mWriteIdx - delay;
            while (fReadIdx < 0) fReadIdx += mMaxDelay;
            int iReadIdx1 = (int)fReadIdx;
            int iReadIdx2 = (iReadIdx1 + 1) % mMaxDelay;
            float frac = fReadIdx - iReadIdx1;

            float outL = mDelayBufferL[iReadIdx1] * (1.0f - frac) + mDelayBufferL[iReadIdx2] * frac;
            float outR = mDelayBufferR[iReadIdx1] * (1.0f - frac) + mDelayBufferR[iReadIdx2] * frac;

            mLastOutL = Utils::preventDenormal(outL);
            mLastOutR = Utils::preventDenormal(outR);

            left[i] = left[i] * (1.0f - mMix) + outL * mMix;
            right[i] = right[i] * (1.0f - mMix) + outR * mMix;

            if (mOutputAnalyzer) mOutputAnalyzer->process(left[i], right[i]);

            mWriteIdx = (mWriteIdx + 1) % mMaxDelay;
        }
        
        updateTailRMS(left, right, frames);
    }

private:
    float mSampleRate = 48000.0f;
    float mRate = 0.3f;
    float mDepth = 0.7f;
    float mFeedback = 0.6f;
    float mMix = 0.0f;
    
    int mMaxDelay = 2048;
    std::vector<float> mDelayBufferL;
    std::vector<float> mDelayBufferR;
    int mWriteIdx = 0;
    float mPhase = 0.0f;
    float mLastOutL = 0.0f;
    float mLastOutR = 0.0f;
};
