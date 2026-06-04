#include "MidSideProcessorNode.h"
#include <cmath>

MidSideProcessorNode::MidSideProcessorNode() : FxNode(FxType::Compressor) {}
void MidSideProcessorNode::prepare(int32_t sampleRate, int32_t bufferSize) {}
void MidSideProcessorNode::setParameter(int index, float value) {
    if (index == 0) mMidLvl.store(value);
    else if (index == 1) mSideLvl.store(value);
    else if (index == 2) mMidW.store(value);
    else if (index == 3) mSideW.store(value);
    else if (index == 4) mMidSolo.store(value);
    else if (index == 5) mSideSolo.store(value);
}
float MidSideProcessorNode::getParameter(int index) {
    if (index == 0) return mMidLvl.load();
    if (index == 1) return mSideLvl.load();
    if (index == 2) return mMidW.load();
    if (index == 3) return mSideW.load();
    if (index == 4) return mMidSolo.load();
    if (index == 5) return mSideSolo.load();
    return 0.0f;
}
void MidSideProcessorNode::process(float* left, float* right, int32_t frames, DspContext& context) {
    if (isBypassed()) return;
    float midGain = std::pow(10.0f, mMidLvl.load() / 20.0f) * mMidW.load();
    float sideGain = std::pow(10.0f, mSideLvl.load() / 20.0f) * mSideW.load();
    bool midSolo = mMidSolo.load() > 0.5f;
    bool sideSolo = mSideSolo.load() > 0.5f;
    if (midSolo && !sideSolo) sideGain = 0.0f;
    if (sideSolo && !midSolo) midGain = 0.0f;
    
    for (int i = 0; i < frames; ++i) {
        float l = left[i], r = right[i];
        float mid = (l + r) * 0.5f * midGain;
        float side = (l - r) * 0.5f * sideGain;
        left[i] = mid + side;
        right[i] = mid - side;
    }
}
