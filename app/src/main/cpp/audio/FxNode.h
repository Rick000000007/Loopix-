#pragma once
#include "DspNode.h"
#include "Analyzer.h"
#include <atomic>
#include <memory>

enum class FxType {
    Reverb,
    Delay,
    Eq,
    Distortion,
    Compressor,
    Chorus,
    Phaser,
    Flanger,
    StereoWidener,
    TapeSaturation,
    BitCrusher,
    RingModulator,
    FilterFx
};

class FxNode : public DspNode {
public:
    FxNode(FxType type) : mType(type) {
        mInputAnalyzer = std::make_shared<Analyzer>();
        mOutputAnalyzer = std::make_shared<Analyzer>();
    }
    virtual ~FxNode() = default;

    FxType getType() const { return mType; }
    
    virtual void processSidechain(float* left, float* right, const float* scLeft, const float* scRight, int32_t frames, DspContext& context) {
        process(left, right, frames, context);
    }
    
    void setBypass(bool bypass) { mBypass.store(bypass, std::memory_order_relaxed); }
    bool isBypassed() const { return mBypass.load(std::memory_order_relaxed); }

    virtual void setParameter(int index, float value) = 0;
    virtual float getParameter(int index) { return 0.0f; }

    std::shared_ptr<Analyzer> mInputAnalyzer;
    std::shared_ptr<Analyzer> mOutputAnalyzer;

protected:
    bool checkIdleBypass(float* left, float* right, int32_t frames, const DspContext& context) {
        if (context.activeVoices > 0 && mType != FxType::Reverb && mType != FxType::Delay && mType != FxType::Chorus && mType != FxType::Phaser && mType != FxType::Flanger) {
            return false;
        }
        if (context.activeVoices > 0) return false;

        float inRMS = 0.0f;
        for (int i = 0; i < frames; ++i) {
            inRMS += left[i] * left[i] + right[i] * right[i];
        }
        inRMS = inRMS / (frames * 2.0f);

        if (inRMS < 1e-13f && mTailRMS < 1e-12f) { // approx -130dB and -120dB
            // Return true means we should bypass. Zero out output to prevent garbage
            std::fill(left, left + frames, 0.0f);
            std::fill(right, right + frames, 0.0f);
            return true;
        }
        return false;
    }

    void updateTailRMS(float* left, float* right, int32_t frames) {
        float outRMS = 0.0f;
        for (int i = 0; i < frames; ++i) {
            outRMS += left[i] * left[i] + right[i] * right[i];
        }
        outRMS = outRMS / (frames * 2.0f);
        mTailRMS = (mTailRMS * 0.9f) + (outRMS * 0.1f);
    }

    FxType mType;
    float mTailRMS = 1.0f; // Start high so it doesn't instantly bypass
    std::atomic<bool> mBypass{false};
};
