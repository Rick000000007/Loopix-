#include "GlueCompressorNode.h"
#include "Utils.h"
#include <cmath>

GlueCompressorNode::GlueCompressorNode() : FxNode(FxType::Compressor) {}

void GlueCompressorNode::prepare(int32_t sampleRate, int32_t bufferSize) {
    mSampleRate = (float)sampleRate;
    mEnv = 0.0f;
}

void GlueCompressorNode::setParameter(int index, float value) {
    if (index == 0) mThreshold.store(value);
    else if (index == 1) mRatio.store(value);
    else if (index == 2) mAttack.store(value);
    else if (index == 3) mRelease.store(value);
    else if (index == 4) mMix.store(value);
    else if (index == 5) mMakeup.store(value);
}

float GlueCompressorNode::getParameter(int index) {
    if (index == 0) return mThreshold.load();
    else if (index == 1) return mRatio.load();
    else if (index == 2) return mAttack.load();
    else if (index == 3) return mRelease.load();
    else if (index == 4) return mMix.load();
    else if (index == 5) return mMakeup.load();
    else if (index == 6) return 1.0f - mGainReduction.load(std::memory_order_relaxed);
    return 0.0f;
}

void GlueCompressorNode::process(float* left, float* right, int32_t frames, DspContext& context) {
    if (isBypassed()) return;

    float thresh = mThreshold.load();
    float ratio = mRatio.load();
    float attTime = mAttack.load();
    float relTime = mRelease.load(); // if 0, auto release (program dependent)
    float mix = mMix.load();
    float makeup = std::pow(10.0f, mMakeup.load() / 20.0f);

    float attCoef = std::exp(-1.0f / (attTime * mSampleRate));
    float relCoef = std::exp(-1.0f / (std::fmax(relTime, 0.01f) * mSampleRate));

    float minGain = 1.0f;

    for (int i = 0; i < frames; ++i) {
        float l = left[i];
        float r = right[i];
        float absLevel = std::fmax(std::fabs(l), std::fabs(r));

        if (relTime <= 0.0f) { // Auto release approximation
            float dynamicRelTime = 0.2f + 0.5f * mEnv;
            relCoef = std::exp(-1.0f / (dynamicRelTime * mSampleRate));
        }

        if (absLevel > mEnv) mEnv = attCoef * mEnv + (1.0f - attCoef) * absLevel;
        else mEnv = relCoef * mEnv + (1.0f - relCoef) * absLevel;

        mEnv = Utils::preventDenormal(mEnv);
        float envDb = 20.0f * std::log10(std::fmax(mEnv, 1e-5f));
        float gain = 1.0f;

        if (envDb > thresh) {
            float overDb = envDb - thresh;
            float targetDb = thresh + overDb / ratio;
            gain = std::pow(10.0f, (targetDb - envDb) / 20.0f);
        }
        
        if (gain < minGain) minGain = gain;

        float wetL = l * gain * makeup;
        float wetR = r * gain * makeup;

        left[i] = Utils::preventDenormal(l * (1.0f - mix) + wetL * mix);
        right[i] = Utils::preventDenormal(r * (1.0f - mix) + wetR * mix);
    }
    
    mGainReduction.store(minGain, std::memory_order_relaxed);
}
