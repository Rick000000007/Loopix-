#include "ClipperNode.h"
#include <cmath>
#include <algorithm>

ClipperNode::ClipperNode() : FxNode(FxType::Distortion) {}

void ClipperNode::prepare(int32_t sampleRate, int32_t bufferSize) {}

void ClipperNode::setParameter(int index, float value) {
    if (index == 0) mDrive.store(value);
    else if (index == 1) mCeiling.store(value);
    else if (index == 2) mSoftClip.store(value);
}

float ClipperNode::getParameter(int index) {
    if (index == 0) return mDrive.load();
    else if (index == 1) return mCeiling.load();
    else if (index == 2) return mSoftClip.load();
    else if (index == 3) return 1.0f - mGainReduction.load(std::memory_order_relaxed);
    return 0.0f;
}

void ClipperNode::process(float* left, float* right, int32_t frames, DspContext& context) {
    if (isBypassed()) return;

    float driveLin = std::pow(10.0f, mDrive.load() / 20.0f);
    float ceilLin = std::pow(10.0f, mCeiling.load() / 20.0f);
    float invCeil = 1.0f / ceilLin;
    bool soft = mSoftClip.load() > 0.5f;

    float minGain = 1.0f;

    for (int i = 0; i < frames; ++i) {
        float l = left[i] * driveLin;
        float r = right[i] * driveLin;
        
        float origMax = std::fmax(std::fabs(l), std::fabs(r));

        if (soft) {
            // Soft clipping (tanh approximation or cubic polynomial)
            l = std::tanh(l * invCeil) * ceilLin;
            r = std::tanh(r * invCeil) * ceilLin;
        } else {
            // Hard clipping
            l = std::clamp(l, -ceilLin, ceilLin);
            r = std::clamp(r, -ceilLin, ceilLin);
        }
        
        float newMax = std::fmax(std::fabs(l), std::fabs(r));
        if (origMax > 1e-5f) {
            float g = newMax / origMax;
            if (g < minGain) minGain = g;
        }

        left[i] = l;
        right[i] = r;
    }
    
    mGainReduction.store(minGain, std::memory_order_relaxed);
}
