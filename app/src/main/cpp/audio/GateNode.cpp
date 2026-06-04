#include "GateNode.h"
#include "Utils.h"
#include <cmath>

GateNode::GateNode() : FxNode(FxType::Compressor) {}

void GateNode::prepare(int32_t sampleRate, int32_t bufferSize) {
    mSampleRate = (float)sampleRate;
    mEnv = 0.0f;
    mGateGain = 0.0f;
    mHoldCounter = 0;
}

void GateNode::setParameter(int index, float value) {
    if (index == 0) mThreshold.store(value);
    else if (index == 1) mAttack.store(value);
    else if (index == 2) mHold.store(value);
    else if (index == 3) mRelease.store(value);
    else if (index == 4) mSidechainEnabled.store(value);
}

float GateNode::getParameter(int index) {
    if (index == 0) return mThreshold.load();
    else if (index == 1) return mAttack.load();
    else if (index == 2) return mHold.load();
    else if (index == 3) return mRelease.load();
    else if (index == 4) return mSidechainEnabled.load();
    else if (index == 5) return 1.0f - mGainReduction.load(std::memory_order_relaxed); // GR meter
    return 0.0f;
}

void GateNode::process(float* left, float* right, int32_t frames, DspContext& context) {
    processSidechain(left, right, nullptr, nullptr, frames, context);
}

void GateNode::processSidechain(float* left, float* right, const float* scLeft, const float* scRight, int32_t frames, DspContext& context) {
    if (isBypassed()) return;

    float thresh = mThreshold.load();
    float attTime = mAttack.load();
    float holdTime = mHold.load();
    float relTime = mRelease.load();
    bool useSc = mSidechainEnabled.load() > 0.5f && scLeft != nullptr && scRight != nullptr;

    float attCoef = std::exp(-1.0f / (attTime * mSampleRate));
    float relCoef = std::exp(-1.0f / (relTime * mSampleRate));
    int holdSamples = (int)(holdTime * mSampleRate);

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
        bool isOpen = envDb > thresh;

        if (isOpen) {
            mHoldCounter = holdSamples;
        } else if (mHoldCounter > 0) {
            mHoldCounter--;
            isOpen = true;
        }

        float targetGain = isOpen ? 1.0f : 0.0f;
        if (targetGain > mGateGain) {
            mGateGain = attCoef * mGateGain + (1.0f - attCoef) * targetGain;
        } else {
            mGateGain = relCoef * mGateGain + (1.0f - relCoef) * targetGain;
        }

        mGateGain = Utils::preventDenormal(mGateGain);
        
        mGainReduction.store(mGateGain, std::memory_order_relaxed);

        left[i] = Utils::preventDenormal(left[i] * mGateGain);
        right[i] = Utils::preventDenormal(right[i] * mGateGain);
    }
}
