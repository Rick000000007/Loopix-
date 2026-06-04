#include "TapeSaturationNode.h"
#include "Utils.h"
#include <cmath>

TapeSaturationNode::TapeSaturationNode() : FxNode(FxType::Distortion) {}

void TapeSaturationNode::prepare(int32_t sampleRate, int32_t bufferSize) {
    mSampleRate = (float)sampleRate;
    mStateL = 0.0f;
    mStateR = 0.0f;
}

void TapeSaturationNode::setParameter(int index, float value) {
    if (index == 0) mDrive.store(value);
    else if (index == 1) mBias.store(value);
    else if (index == 2) mMix.store(value);
}

float TapeSaturationNode::getParameter(int index) {
    if (index == 0) return mDrive.load();
    else if (index == 1) return mBias.load();
    else if (index == 2) return mMix.load();
    return 0.0f;
}

void TapeSaturationNode::process(float* left, float* right, int32_t frames, DspContext& context) {
    if (isBypassed()) return;

    float driveLin = std::pow(10.0f, mDrive.load() / 20.0f);
    float bias = mBias.load() * 0.2f;
    float mix = mMix.load();

    float lpCoef = std::exp(-1.0f / (0.0005f * mSampleRate)); // mild lowpass for tape hiss roll-off

    for (int i = 0; i < frames; ++i) {
        float l = left[i];
        float r = right[i];
        
        float driveL = l * driveLin + bias;
        float driveR = r * driveLin + bias;

        // Tape saturation curve (polynomial approx of magnetic hysteresis)
        float satL = driveL - (0.15f * driveL * driveL * driveL);
        float satR = driveR - (0.15f * driveR * driveR * driveR);
        
        // Soft clip
        satL = std::tanh(satL) - bias;
        satR = std::tanh(satR) - bias;

        // Apply roll-off
        mStateL = lpCoef * mStateL + (1.0f - lpCoef) * satL;
        mStateR = lpCoef * mStateR + (1.0f - lpCoef) * satR;

        satL = Utils::preventDenormal(mStateL);
        satR = Utils::preventDenormal(mStateR);

        left[i] = l * (1.0f - mix) + satL * mix;
        right[i] = r * (1.0f - mix) + satR * mix;
    }
}
