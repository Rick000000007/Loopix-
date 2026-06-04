#include "DspGraph.h"
#include <string.h>

DspGraph::DspGraph() {
    mMixer = std::make_unique<MixerBus>();
    mMaster = std::make_unique<MasterBus>();
}

void DspGraph::prepare(int32_t sampleRate, int32_t bufferSize) {
    int32_t allocSize = std::max(bufferSize, 8192);
    mScratchLeft.resize(allocSize, 0.0f);
    mScratchRight.resize(allocSize, 0.0f);
    mMixer->prepare(sampleRate, bufferSize);
    mMaster->prepare(sampleRate, bufferSize);
}

void DspGraph::process(float* left, float* right, int32_t frames, DspContext& context) {
    if (mScratchLeft.size() < frames) {
        mScratchLeft.resize(frames, 0.0f);
        mScratchRight.resize(frames, 0.0f);
    }
    mMixer->process(left, right, frames, context);
    mMaster->process(left, right, frames, context);
}
