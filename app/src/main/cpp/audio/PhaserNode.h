#pragma once
#include "FxNode.h"
#include "Utils.h"
#include <cmath>
#include <vector>

class PhaserNode : public FxNode {
public:
    PhaserNode() : FxNode(FxType::Phaser) {}

    void prepare(int32_t sampleRate, int32_t bufferSize) override {
        mSampleRate = sampleRate;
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

        for (int i = 0; i < frames; ++i) {
            if (mInputAnalyzer) mInputAnalyzer->process(left[i], right[i]);

            mPhase += phaseInc;
            if (mPhase >= 1.0f) mPhase -= 1.0f;

            float lfo = (std::sin(mPhase * 2.0f * M_PI) + 1.0f) * 0.5f; // 0 to 1
            
            float dmin = 400.0f;
            float dmax = 4000.0f;
            float freq = dmin + lfo * mDepth * (dmax - dmin);
            
            // Simplified All-pass filter for phaser (cascade of 4 or 6 stages)
            float w0 = 2.0f * M_PI * freq / mSampleRate;
            float alpha = std::sin(w0) / 2.0f; // Q ~= 0.5
            float a0 = 1.0f + alpha;
            float a1 = -2.0f * std::cos(w0);
            float a2 = 1.0f - alpha;
            float b0 = 1.0f - alpha;
            float b1 = -2.0f * std::cos(w0);
            float b2 = 1.0f + alpha;

            float apf_b0 = b0 / a0;
            float apf_b1 = b1 / a0;
            float apf_b2 = b2 / a0;
            float apf_a1 = a1 / a0;
            float apf_a2 = a2 / a0;

            auto processAPF = [&](float x, int stage, float& y1, float& y2, float& x1, float& x2) {
                float y = apf_b0 * x + apf_b1 * x1 + apf_b2 * x2 - apf_a1 * y1 - apf_a2 * y2;
                x2 = x1;
                x1 = x;
                y2 = y1;
                y1 = y;
                return Utils::preventDenormal(y);
            };

            float inL = Utils::preventDenormal(left[i] + mFeedback * mLastOutL);
            float inR = Utils::preventDenormal(right[i] + mFeedback * mLastOutR);

            float stage1L = processAPF(inL, 0, mY1[0], mY2[0], mX1[0], mX2[0]);
            float stage2L = processAPF(stage1L, 1, mY1[1], mY2[1], mX1[1], mX2[1]);
            float stage3L = processAPF(stage2L, 2, mY1[2], mY2[2], mX1[2], mX2[2]);
            float stage4L = processAPF(stage3L, 3, mY1[3], mY2[3], mX1[3], mX2[3]);

            float stage1R = processAPF(inR, 4, mY1[4], mY2[4], mX1[4], mX2[4]);
            float stage2R = processAPF(stage1R, 5, mY1[5], mY2[5], mX1[5], mX2[5]);
            float stage3R = processAPF(stage2R, 6, mY1[6], mY2[6], mX1[6], mX2[6]);
            float stage4R = processAPF(stage3R, 7, mY1[7], mY2[7], mX1[7], mX2[7]);

            mLastOutL = Utils::preventDenormal(stage4L);
            mLastOutR = Utils::preventDenormal(stage4R);

            left[i] = left[i] * (1.0f - mMix) + stage4L * mMix;
            right[i] = right[i] * (1.0f - mMix) + stage4R * mMix;
            
            if (mOutputAnalyzer) mOutputAnalyzer->process(left[i], right[i]);
        }
        
        updateTailRMS(left, right, frames);
    }

private:
    float mSampleRate = 48000.0f;
    float mRate = 0.5f;
    float mDepth = 0.8f;
    float mFeedback = 0.5f;
    float mMix = 0.0f;
    
    float mPhase = 0.0f;
    float mLastOutL = 0.0f;
    float mLastOutR = 0.0f;

    // APF state arrays for 4 stages per channel
    float mX1[8] = {0};
    float mX2[8] = {0};
    float mY1[8] = {0};
    float mY2[8] = {0};
};
