#include "CompressorNode.h"
#include "Utils.h"
#include <cmath>

CompressorNode::CompressorNode() : FxNode(FxType::Compressor) {}

void CompressorNode::prepare(int32_t sampleRate, int32_t bufferSize) {
    mSampleRate = (float)sampleRate;
    mEnv = 0.0f;
}

void CompressorNode::setParameter(int index, float value) {
    if (index == 0) mThreshold.store(value);
    else if (index == 1) mRatio.store(value);
    else if (index == 2) mAttack.store(value);
    else if (index == 3) mRelease.store(value);
    else if (index == 4) mMakeup.store(value);
    else if (index == 5) mSidechainEnabled.store(value);
}

float CompressorNode::getParameter(int index) {
    if (index == 0) return mThreshold.load();
    else if (index == 1) return mRatio.load();
    else if (index == 2) return mAttack.load();
    else if (index == 3) return mRelease.load();
    else if (index == 4) return mMakeup.load();
    else if (index == 5) return mSidechainEnabled.load();
    else if (index == 6) {
        // Gain reduction (0.0 to 1.0 linear, where 1.0 is no reduction and < 1.0 is ducking).
        // Return 1.0 - gain so that 0 means no reduction, 1 means full reduction (clamped)
        float currentGain = mCurrentGainReduction.load(std::memory_order_relaxed);
        return 1.0f - currentGain; 
    }
    return 0.0f;
}

void CompressorNode::process(float* left, float* right, int32_t frames, DspContext& context) {
    processSidechain(left, right, nullptr, nullptr, frames, context);
}

void CompressorNode::processSidechain(float* left, float* right, const float* scLeft, const float* scRight, int32_t frames, DspContext& context) {
    if (isBypassed()) return;

    float thresh = mThreshold.load();
    float ratio = mRatio.load();
    float attTime = mAttack.load();
    float relTime = mRelease.load();
    float makeup = std::pow(10.0f, mMakeup.load() / 20.0f);
    bool useSc = mSidechainEnabled.load() > 0.5f && scLeft != nullptr && scRight != nullptr;

    float attCoef = std::exp(-1.0f / (attTime * mSampleRate));
    float relCoef = std::exp(-1.0f / (relTime * mSampleRate));

    for (int i = 0; i < frames; ++i) {
        float absL = useSc ? std::fabs(scLeft[i]) : std::fabs(left[i]);
        float absR = useSc ? std::fabs(scRight[i]) : std::fabs(right[i]);
        float maxEnv = std::fmax(absL, absR);

        if (maxEnv > mEnv) {
            mEnv = attCoef * mEnv + (1.0f - attCoef) * maxEnv;
        } else {
            mEnv = relCoef * mEnv + (1.0f - relCoef) * maxEnv;
        }
        
        mEnv = Utils::preventDenormal(mEnv);

        float envDb = 20.0f * std::log10(std::fmax(mEnv, 1e-5f));
        float gain = 1.0f;

        if (envDb > thresh) {
            float overDb = envDb - thresh;
            float targetDb = thresh + overDb / ratio;
            gain = std::pow(10.0f, (targetDb - envDb) / 20.0f);
        }

        mCurrentGainReduction.store(gain, std::memory_order_relaxed);

        left[i] = Utils::preventDenormal(left[i] * gain * makeup);
        right[i] = Utils::preventDenormal(right[i] * gain * makeup);
    }
}
