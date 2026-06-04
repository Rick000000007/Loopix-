#include "DistortionNode.h"
#include "Utils.h"
#include <cmath>

#ifndef M_PI
#define M_PI 3.14159265358979323846
#endif

DistortionNode::DistortionNode() : FxNode(FxType::Distortion) {}

void DistortionNode::prepare(int32_t sampleRate, int32_t bufferSize) {
    mSampleRate = (float)sampleRate;
    mPostFilterL.prepare(mSampleRate);
    mPostFilterR.prepare(mSampleRate);
}

void DistortionNode::setParameter(int index, float value) {
    if (index == 0) mDrive.store(value);
    else if (index == 1) mMix.store(value);
    else if (index == 2) mMode.store((int)value);
    else if (index == 3) mTone.store(value);
    else if (index == 4) mBias.store(value);
    else if (index == 5) mBitDepth.store(value);
    else if (index == 6) mRateReduction.store(value);
}

void DistortionNode::process(float* left, float* right, int32_t frames, DspContext& context) {
    if (isBypassed()) return;

    float drive = std::fmax(1.0f, mDrive.load());
    float mix = mMix.load();
    int mode = mMode.load();
    float tone = mTone.load();
    float bias = mBias.load();
    float bits = mBitDepth.load();
    float rateReduc = mRateReduction.load(); // 1.0 = no reduction, >1.0 = downsample factor

    mPostFilterL.setParameters(FilterType::Lowpass, tone, 0.7f);
    mPostFilterR.setParameters(FilterType::Lowpass, tone, 0.7f);

    float driveInv = (drive > 1.0f) ? (1.0f / std::tanh(drive)) : 1.0f;
    float quant = std::pow(2.0f, bits) / 2.0f;

    for (int i = 0; i < frames; ++i) {
        float inL = left[i] + bias;
        float inR = right[i] + bias;
        
        float outL = inL;
        float outR = inR;

        if (mode == 0) { // Tube (Asymmetric)
            outL = (inL > 0) ? std::tanh(inL * drive) : (std::tanh(inL * drive * 0.5f) * 2.0f);
            outR = (inR > 0) ? std::tanh(inR * drive) : (std::tanh(inR * drive * 0.5f) * 2.0f);
        } else if (mode == 1) { // Tape (Symmetric Saturation)
            outL = std::tanh(inL * drive) * driveInv;
            outR = std::tanh(inR * drive) * driveInv;
        } else if (mode == 2) { // Soft Clip
            auto soft = [](float x) {
                if (x <= -1.0f) return -2.0f/3.0f;
                if (x >= 1.0f) return 2.0f/3.0f;
                return x - (std::pow(x, 3.0f) / 3.0f);
            };
            outL = soft(inL * drive * 0.5f) * 1.5f;
            outR = soft(inR * drive * 0.5f) * 1.5f;
        } else if (mode == 3) { // Hard Clip
            outL = std::clamp(inL * drive * 0.5f, -1.0f, 1.0f);
            outR = std::clamp(inR * drive * 0.5f, -1.0f, 1.0f);
        } else if (mode == 4) { // Foldback 
            auto fold = [](float x) {
                float v = std::fmod(x + 1.0f, 4.0f);
                if (v < 0) v += 4.0f;
                if (v > 2.0f) v = 4.0f - v;
                return v - 1.0f;
            };
            outL = fold(inL * drive);
            outR = fold(inR * drive);
        } else if (mode == 5) { // Bitcrush
            mPhaseAcc += 1.0f;
            if (mPhaseAcc >= rateReduc) {
                mHeldSampleL = std::round(inL * drive * quant) / quant;
                mHeldSampleR = std::round(inR * drive * quant) / quant;
                mPhaseAcc -= rateReduc;
            }
            outL = mHeldSampleL;
            outR = mHeldSampleR;
        }
        
        // Remove DC bias if added
        outL -= bias;
        outR -= bias;

        outL = mPostFilterL.process(outL);
        outR = mPostFilterR.process(outR);

        left[i] = Utils::preventDenormal(inL * (1.0f - mix) + outL * mix);
        right[i] = Utils::preventDenormal(inR * (1.0f - mix) + outR * mix);
    }
}
