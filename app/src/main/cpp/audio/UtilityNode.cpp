#include "UtilityNode.h"
#include <cmath>

UtilityNode::UtilityNode() : FxNode(FxType::Delay) {}

void UtilityNode::prepare(int32_t sampleRate, int32_t bufferSize) {}

void UtilityNode::setParameter(int index, float value) {
    if (index == 0) mGain.store(value);
    else if (index == 1) mPan.store(value);
    else if (index == 2) mPhaseInvL.store(value);
    else if (index == 3) mPhaseInvR.store(value);
    else if (index == 4) mWidth.store(value);
    else if (index == 5) mBalance.store(value);
    else if (index == 6) mMono.store(value);
    else if (index == 7) mMuteL.store(value);
    else if (index == 8) mMuteR.store(value);
}

float UtilityNode::getParameter(int index) {
    if (index == 0) return mGain.load();
    else if (index == 1) return mPan.load();
    else if (index == 2) return mPhaseInvL.load();
    else if (index == 3) return mPhaseInvR.load();
    else if (index == 4) return mWidth.load();
    else if (index == 5) return mBalance.load();
    else if (index == 6) return mMono.load();
    else if (index == 7) return mMuteL.load();
    else if (index == 8) return mMuteR.load();
    return 0.0f;
}

void UtilityNode::process(float* left, float* right, int32_t frames, DspContext& context) {
    if (isBypassed()) return;

    float gainLinear = std::pow(10.0f, mGain.load() / 20.0f);
    float pan = mPan.load();
    float balance = mBalance.load();
    float width = mWidth.load();
    bool mono = mMono.load() > 0.5f;
    float phaseL = mPhaseInvL.load() > 0.5f ? -1.0f : 1.0f;
    float phaseR = mPhaseInvR.load() > 0.5f ? -1.0f : 1.0f;
    bool muteL = mMuteL.load() > 0.5f;
    bool muteR = mMuteR.load() > 0.5f;

    float pL = pan < 0.0f ? 1.0f : 1.0f - pan;
    float pR = pan > 0.0f ? 1.0f : 1.0f + pan;
    float balL = balance < 0.0f ? 1.0f : 1.0f - balance;
    float balR = balance > 0.0f ? 1.0f : 1.0f + balance;

    for (int i = 0; i < frames; ++i) {
        float l = left[i];
        float r = right[i];
        
        if (mono) {
            float m = (l + r) * 0.5f;
            l = m;
            r = m;
        } else {
            float mid = (l + r) * 0.5f;
            float side = (l - r) * 0.5f;
            side *= width;
            l = mid + side;
            r = mid - side;
        }

        l = l * balL * pL * gainLinear * phaseL * (muteL ? 0.0f : 1.0f);
        r = r * balR * pR * gainLinear * phaseR * (muteR ? 0.0f : 1.0f);

        left[i] = l;
        right[i] = r;
    }
}
