#pragma once
#include "FxNode.h"
#include <cmath>

class StereoWidenerNode : public FxNode {
public:
    StereoWidenerNode() : FxNode(FxType::StereoWidener) {}

    void prepare(int32_t sampleRate, int32_t bufferSize) override {}

    void setParameter(int index, float value) override {
        // 0: Width, 1: Mid, 2: Side
        switch (index) {
            case 0: mWidth = value; break;
            case 1: mMidPfx = value; break;
            case 2: mSidePfx = value; break;
        }
    }

    float getParameter(int index) override {
        switch (index) {
            case 0: return mWidth;
            case 1: return mMidPfx;
            case 2: return mSidePfx;
        }
        return 0.0f;
    }

    void process(float* left, float* right, int32_t frames, DspContext& context) override {
        if (mBypass.load()) {
            if (mInputAnalyzer || mOutputAnalyzer) {
                for (int i = 0; i < frames; ++i) {
                    if (mInputAnalyzer) mInputAnalyzer->process(left[i], right[i]);
                    if (mOutputAnalyzer) mOutputAnalyzer->process(left[i], right[i]);
                }
            }
            return;
        }

        // Simple M/S manipulation
        for (int i = 0; i < frames; ++i) {
            if (mInputAnalyzer) mInputAnalyzer->process(left[i], right[i]);

            float l = left[i];
            float r = right[i];

            float mid = (l + r) * 0.5f;
            float side = (l - r) * 0.5f;

            mid *= mMidPfx;
            side *= mSidePfx * mWidth;

            left[i] = mid + side;
            right[i] = mid - side;
            
            if (mOutputAnalyzer) mOutputAnalyzer->process(left[i], right[i]);
        }
    }

private:
    float mWidth = 1.0f;
    float mMidPfx = 1.0f;
    float mSidePfx = 1.0f;
};
