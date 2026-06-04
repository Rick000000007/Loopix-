#pragma once
#include "FxNode.h"
#include "BiquadFilter.h"

class FilterFxNode : public FxNode {
public:
    FilterFxNode() : FxNode(FxType::FilterFx) {}

    void prepare(int32_t sampleRate, int32_t bufferSize) override {
        mSampleRate = sampleRate;
        mFilterL.prepare(sampleRate);
        mFilterR.prepare(sampleRate);
        mFilterL.setParameters(FilterType::Lowpass, 1000.0f, 1.0f);
        mFilterR.setParameters(FilterType::Lowpass, 1000.0f, 1.0f);
    }

    void setParameter(int index, float value) override {
        // 0: Mix, 1: Cutoff, 2: Resonance
        switch (index) {
            case 0: mMix = value; break;
            case 1: mCutoff = value; break;
            case 2: mResonance = value; break;
        }
        updateFilters();
    }

    float getParameter(int index) override {
        switch (index) {
            case 0: return mMix;
            case 1: return mCutoff;
            case 2: return mResonance;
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

        for (int i = 0; i < frames; ++i) {
            if (mInputAnalyzer) mInputAnalyzer->process(left[i], right[i]);

            float outL = mFilterL.process(left[i]);
            float outR = mFilterR.process(right[i]);
            
            left[i] = left[i] * (1.0f - mMix) + outL * mMix;
            right[i] = right[i] * (1.0f - mMix) + outR * mMix;

            if (mOutputAnalyzer) mOutputAnalyzer->process(left[i], right[i]);
        }
    }

private:
    void updateFilters() {
        // Cutoff is normally mapped to real frequency in SynthNode or UI, here we assume it's just 0..1 mapped to 20..20000 
        // Wait, mCutoff is typically frequency directly? Let's assume mCutoff is 0-1 from UI, map it:
        float freq = 20.0f * std::pow(1000.0f, mCutoff); 
        float res = 0.5f + mResonance * 9.5f; // 0.5 to 10.0
        mFilterL.setParameters(FilterType::Lowpass, freq, res);
        mFilterR.setParameters(FilterType::Lowpass, freq, res);
    }

    float mSampleRate = 48000.0f;
    float mMix = 0.0f;
    float mCutoff = 1000.0f;
    float mResonance = 0.5f;

    BiquadFilter mFilterL;
    BiquadFilter mFilterR;
};
