#include "ExciterNode.h"
#include "BiquadFilter.h"
#include <cmath>

ExciterNode::ExciterNode() : FxNode(FxType::Distortion) {
    mHpL = new BiquadFilter();
    mHpR = new BiquadFilter();
}

void ExciterNode::prepare(int32_t sampleRate, int32_t bufferSize) {
    mSampleRate = (float)sampleRate;
    mHpL->prepare(mSampleRate);
    mHpR->prepare(mSampleRate);
}

void ExciterNode::setParameter(int index, float value) {
    if (index == 0) mDrive.store(value);
    else if (index == 1) mFreq.store(value);
    else if (index == 2) mMix.store(value);
    else if (index == 3) mMode.store(value);
}

float ExciterNode::getParameter(int index) {
    if (index == 0) return mDrive.load();
    else if (index == 1) return mFreq.load();
    else if (index == 2) return mMix.load();
    else if (index == 3) return mMode.load();
    return 0.0f;
}

void ExciterNode::process(float* left, float* right, int32_t frames, DspContext& context) {
    if (isBypassed()) return;

    float driveLin = std::pow(10.0f, mDrive.load() / 20.0f);
    float freq = mFreq.load();
    float mix = mMix.load();
    int mode = (int)mMode.load();

    mHpL->setParameters(FilterType::Highpass, freq, 0.707f);
    mHpR->setParameters(FilterType::Highpass, freq, 0.707f);

    for (int i = 0; i < frames; ++i) {
        float l = left[i];
        float r = right[i];

        float highL = mHpL->process(l) * driveLin;
        float highR = mHpR->process(r) * driveLin;

        float distL = highL;
        float distR = highR;

        if (mode == 0) { // Warm: Soft clipping / even harmonics
            distL = std::tanh(highL + highL * highL * 0.2f);
            distR = std::tanh(highR + highR * highR * 0.2f);
        } else if (mode == 1) { // Tube: Asymmetric
            distL = (highL > 0.0f) ? std::tanh(highL) : std::tanh(highL * 1.2f);
            distR = (highR > 0.0f) ? std::tanh(highR) : std::tanh(highR * 1.2f);
        } else { // Tape: Odd harmonics focus
            distL = 1.5f * highL - 0.5f * highL * highL * highL;
            distR = 1.5f * highR - 0.5f * highR * highR * highR;
            if (distL > 1.0f) distL = 1.0f; else if (distL < -1.0f) distL = -1.0f;
            if (distR > 1.0f) distR = 1.0f; else if (distR < -1.0f) distR = -1.0f;
        }

        left[i] = l * (1.0f - mix) + (l + distL) * mix;
        right[i] = r * (1.0f - mix) + (r + distR) * mix;
    }
}
