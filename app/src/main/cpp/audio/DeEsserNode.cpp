#include "DeEsserNode.h"
#include "BiquadFilter.h"
#include "Utils.h"
#include <cmath>

DeEsserNode::DeEsserNode() : FxNode(FxType::Compressor) {
    mHpL = new BiquadFilter();
    mHpR = new BiquadFilter();
}

void DeEsserNode::prepare(int32_t sampleRate, int32_t bufferSize) {
    mSampleRate = (float)sampleRate;
    mEnv = 0.0f;
    mHpL->prepare(mSampleRate);
    mHpR->prepare(mSampleRate);
}

void DeEsserNode::setParameter(int index, float value) {
    if (index == 0) mFreq.store(value);
    else if (index == 1) mThreshold.store(value);
    else if (index == 2) mRatio.store(value);
    else if (index == 3) mAttack.store(value);
    else if (index == 4) mRelease.store(value);
}

float DeEsserNode::getParameter(int index) {
    if (index == 0) return mFreq.load();
    else if (index == 1) return mThreshold.load();
    else if (index == 2) return mRatio.load();
    else if (index == 3) return mAttack.load();
    else if (index == 4) return mRelease.load();
    else if (index == 5) return 1.0f - mGainReduction.load(std::memory_order_relaxed);
    return 0.0f;
}

void DeEsserNode::process(float* left, float* right, int32_t frames, DspContext& context) {
    if (isBypassed()) return;

    float freq = mFreq.load();
    float thresh = mThreshold.load();
    float ratio = mRatio.load();
    float attTime = mAttack.load();
    float relTime = mRelease.load();

    mHpL->setParameters(FilterType::Highpass, freq, 0.7071f);
    mHpR->setParameters(FilterType::Highpass, freq, 0.7071f);

    float attCoef = std::exp(-1.0f / (attTime * mSampleRate));
    float relCoef = std::exp(-1.0f / (relTime * mSampleRate));

    for (int i = 0; i < frames; ++i) {
        float l = left[i];
        float r = right[i];

        float scL = mHpL->process(l);
        float scR = mHpR->process(r);

        float maxEnv = std::fmax(std::fabs(scL), std::fabs(scR));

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

        mGainReduction.store(gain, std::memory_order_relaxed);

        left[i] = Utils::preventDenormal(l * gain);
        right[i] = Utils::preventDenormal(r * gain);
    }
}
