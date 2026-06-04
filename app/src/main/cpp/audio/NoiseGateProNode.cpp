#include "NoiseGateProNode.h"
#include <cmath>
#include "Utils.h"

NoiseGateProNode::NoiseGateProNode() : FxNode(FxType::Compressor) {}
void NoiseGateProNode::prepare(int32_t sampleRate, int32_t bufferSize) { mSampleRate = sampleRate; }
void NoiseGateProNode::setParameter(int index, float value) {
    if (index == 0) mThreshold.store(value);
    else if (index == 1) mAttack.store(value);
    else if (index == 2) mHold.store(value);
    else if (index == 3) mRelease.store(value);
    else if (index == 4) mRange.store(value);
    else if (index == 5) mHysteresis.store(value);
}
float NoiseGateProNode::getParameter(int index) {
    if (index == 0) return mThreshold.load();
    if (index == 1) return mAttack.load();
    if (index == 2) return mHold.load();
    if (index == 3) return mRelease.load();
    if (index == 4) return mRange.load();
    if (index == 5) return mHysteresis.load();
    return 0.0f;
}
void NoiseGateProNode::process(float* left, float* right, int32_t frames, DspContext& context) {
    if (isBypassed()) return;
    float thr = mThreshold.load();
    float att = std::exp(-1.0f / (mAttack.load() * mSampleRate));
    float rel = std::exp(-1.0f / (mRelease.load() * mSampleRate));
    
    for (int i=0; i<frames; i++) {
        float envIn = std::fmax(std::fabs(left[i]), std::fabs(right[i]));
        mEnv = envIn > mEnv ? att * mEnv + (1.0f - att) * envIn : rel * mEnv + (1.0f - rel) * envIn;
        float envDb = 20.0f * std::log10(std::fmax(mEnv, 1e-5f));
        float target = 1.0f;
        if (envDb < thr) target = std::pow(10.0f, -mRange.load() / 20.0f);
        mGainReduction = att * mGainReduction + (1.0f - att) * target;
        left[i] *= mGainReduction;
        right[i] *= mGainReduction;
    }
}
