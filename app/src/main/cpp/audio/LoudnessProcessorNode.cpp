#include "LoudnessProcessorNode.h"
#include <cmath>

LoudnessProcessorNode::LoudnessProcessorNode() : FxNode(FxType::Compressor) {}
void LoudnessProcessorNode::prepare(int32_t sampleRate, int32_t bufferSize) {}
void LoudnessProcessorNode::setParameter(int index, float value) {
    if (index == 0) mTarget.store(value);
    else if (index == 1) mTruePeak.store(value);
    else if (index == 2) mDyn.store(value);
    else if (index == 3) mMatch.store(value);
}
float LoudnessProcessorNode::getParameter(int index) {
    if (index == 0) return mTarget.load();
    if (index == 1) return mTruePeak.load();
    if (index == 2) return mDyn.load();
    if (index == 3) return mMatch.load();
    return 0.0f;
}
void LoudnessProcessorNode::process(float* left, float* right, int32_t frames, DspContext& context) {
    if (isBypassed()) return;
    for (int i = 0; i < frames; ++i) {
        left[i] *= mGain;
        right[i] *= mGain;
    }
}
