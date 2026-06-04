#include "FxChain.h"
#include <algorithm>

void FxChain::prepare(int32_t sampleRate, int32_t bufferSize) {
    mSampleRate = sampleRate;
    mBufferSize = bufferSize;
    std::lock_guard<std::mutex> lock(mMutex);
    for (auto& node : mNodes) {
        if (node) node->prepare(sampleRate, bufferSize);
    }
}

void FxChain::addFx(std::shared_ptr<FxNode> node) {
    if (!node) return;
    node->prepare(mSampleRate, mBufferSize);
    std::lock_guard<std::mutex> lock(mMutex);
    mNodes.push_back(node);
    updateSnapshot();
}

void FxChain::removeFx(int index) {
    std::lock_guard<std::mutex> lock(mMutex);
    if (index >= 0 && index < mNodes.size()) {
        mNodes.erase(mNodes.begin() + index);
        updateSnapshot();
    }
}

std::shared_ptr<FxNode> FxChain::getFx(int index) {
    std::lock_guard<std::mutex> lock(mMutex);
    if (index >= 0 && index < mNodes.size()) {
        return mNodes[index];
    }
    return nullptr;
}

void FxChain::process(float* __restrict left, float* __restrict right, const float* __restrict scLeft, const float* __restrict scRight, int32_t frames, DspContext& context) {
    auto* snapshot = mSnapshot.load(std::memory_order_acquire);
    if (!snapshot) return;
    for (auto& node : *snapshot) {
        if (node) {
            node->processSidechain(left, right, scLeft, scRight, frames, context);
        }
    }
}
