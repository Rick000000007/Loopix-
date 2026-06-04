#include "TransientShaperNode.h"
#include "Utils.h"
#include <cmath>
#include <algorithm>

TransientShaperNode::TransientShaperNode() : FxNode(FxType::Compressor) {}

void TransientShaperNode::prepare(int32_t sampleRate, int32_t bufferSize) {
    mSampleRate = (float)sampleRate;
    mEnvSlow = 0.0f;
    mEnvFast = 0.0f;
}

void TransientShaperNode::setParameter(int index, float value) {
    if (index == 0) mAttack.store(value);
    else if (index == 1) mSustain.store(value);
    else if (index == 2) mOutputGain.store(value);
}

float TransientShaperNode::getParameter(int index) {
    if (index == 0) return mAttack.load();
    else if (index == 1) return mSustain.load();
    else if (index == 2) return mOutputGain.load();
    return 0.0f;
}

void TransientShaperNode::process(float* left, float* right, int32_t frames, DspContext& context) {
    if (isBypassed()) return;

    float attAmt = mAttack.load(); // -1 to 1 (scale to e.g. -24dB to +24dB effect)
    float susAmt = mSustain.load();
    float outGain = std::pow(10.0f, mOutputGain.load() / 20.0f);

    float fastCoef = std::exp(-1.0f / (0.01f * mSampleRate)); // 10ms
    float slowCoef = std::exp(-1.0f / (0.1f * mSampleRate)); // 100ms
    float attCoef = std::exp(-1.0f / (0.001f * mSampleRate)); // fast attack for envs

    for (int i = 0; i < frames; ++i) {
        float l = left[i];
        float r = right[i];
        float absLevel = std::fmax(std::fabs(l), std::fabs(r));

        if (absLevel > mEnvFast) mEnvFast = attCoef * mEnvFast + (1.0f - attCoef) * absLevel;
        else mEnvFast = fastCoef * mEnvFast + (1.0f - fastCoef) * absLevel;
        
        if (absLevel > mEnvSlow) mEnvSlow = attCoef * mEnvSlow + (1.0f - attCoef) * absLevel;
        else mEnvSlow = slowCoef * mEnvSlow + (1.0f - slowCoef) * absLevel;

        mEnvFast = Utils::preventDenormal(mEnvFast);
        mEnvSlow = Utils::preventDenormal(mEnvSlow);

        float transientDiff = mEnvFast - mEnvSlow;
        float attGain = 1.0f;
        float susGain = 1.0f;

        if (transientDiff > 0.0f) {
            // Transient portion
            float gainDb = attAmt * 24.0f * transientDiff; // up to +/- 24dB
            attGain = std::pow(10.0f, gainDb / 20.0f);
        } else {
            // Sustain portion
            float gainDb = susAmt * 24.0f * std::fabs(transientDiff);
            susGain = std::pow(10.0f, gainDb / 20.0f);
        }

        left[i] = Utils::preventDenormal(l * attGain * susGain * outGain);
        right[i] = Utils::preventDenormal(r * attGain * susGain * outGain);
    }
}
