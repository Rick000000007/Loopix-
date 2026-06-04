#include "BusCompressorNode.h"
#include "Utils.h"
#include <cmath>

BusCompressorNode::BusCompressorNode() : FxNode(FxType::Compressor) {}

void BusCompressorNode::prepare(int32_t sampleRate, int32_t bufferSize) {
    mSampleRate = (float)sampleRate;
    mEnvL = 0.0f;
    mEnvR = 0.0f;
}

void BusCompressorNode::setParameter(int index, float value) {
    if (index == 0) mThreshold.store(value);
    else if (index == 1) mRatio.store(value);
    else if (index == 2) mAttack.store(value);
    else if (index == 3) mRelease.store(value);
    else if (index == 4) mMakeup.store(value);
}

float BusCompressorNode::getParameter(int index) {
    if (index == 0) return mThreshold.load();
    else if (index == 1) return mRatio.load();
    else if (index == 2) return mAttack.load();
    else if (index == 3) return mRelease.load();
    else if (index == 4) return mMakeup.load();
    else if (index == 5) return 1.0f - mGainReduction.load(std::memory_order_relaxed);
    return 0.0f;
}

void BusCompressorNode::process(float* left, float* right, int32_t frames, DspContext& context) {
    if (isBypassed()) return;

    float thresh = mThreshold.load();
    float ratio = mRatio.load();
    float attTime = mAttack.load();
    float relTime = mRelease.load();
    float makeup = std::pow(10.0f, mMakeup.load() / 20.0f);

    float attCoef = std::exp(-1.0f / (attTime * mSampleRate));
    float relCoef = std::exp(-1.0f / (relTime * mSampleRate));

    float minGain = 1.0f;

    for (int i = 0; i < frames; ++i) {
        float l = left[i];
        float r = right[i];

        float absL = std::fabs(l);
        float absR = std::fabs(r);

        if (absL > mEnvL) mEnvL = attCoef * mEnvL + (1.0f - attCoef) * absL;
        else mEnvL = relCoef * mEnvL + (1.0f - relCoef) * absL;

        if (absR > mEnvR) mEnvR = attCoef * mEnvR + (1.0f - attCoef) * absR;
        else mEnvR = relCoef * mEnvR + (1.0f - relCoef) * absR;

        mEnvL = Utils::preventDenormal(mEnvL);
        mEnvR = Utils::preventDenormal(mEnvR);

        float maxEnv = std::fmax(mEnvL, mEnvR); // typical bus compressor links l/r
        float envDb = 20.0f * std::log10(std::fmax(maxEnv, 1e-5f));
        float gain = 1.0f;

        if (envDb > thresh) {
            float overDb = envDb - thresh;
            float targetDb = thresh + overDb / ratio;
            float softKnee = 3.0f;
            if (overDb < softKnee) {
                targetDb -= (softKnee - overDb) * (softKnee - overDb) / (4.0f * softKnee);
            }
            gain = std::pow(10.0f, (targetDb - envDb) / 20.0f);
        }
        
        if (gain < minGain) minGain = gain;

        left[i] = Utils::preventDenormal(l * gain * makeup);
        right[i] = Utils::preventDenormal(r * gain * makeup);
    }
    
    mGainReduction.store(minGain, std::memory_order_relaxed);
}
