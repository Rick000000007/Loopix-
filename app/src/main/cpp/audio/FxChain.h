#pragma once
#include "FxNode.h"
#include <vector>
#include <memory>
#include <mutex>

class FxChain {
public:
    FxChain() = default;
    
    void prepare(int32_t sampleRate, int32_t bufferSize);
    void process(float* __restrict left, float* __restrict right, const float* __restrict scLeft, const float* __restrict scRight, int32_t frames, DspContext& context);
    
    void addFx(std::shared_ptr<FxNode> node);
    void removeFx(int index);
    std::shared_ptr<FxNode> getFx(int index);

private:
    std::vector<std::shared_ptr<FxNode>> mNodes;
    std::atomic<std::vector<std::shared_ptr<FxNode>>*> mSnapshot{nullptr};
    std::vector<std::shared_ptr<std::vector<std::shared_ptr<FxNode>>>> mHistory;
    std::mutex mMutex; // Simple thread safety for graph updates, can be swapped for lock-free
    void updateSnapshot() {
        auto next = std::make_shared<std::vector<std::shared_ptr<FxNode>>>(mNodes);
        mHistory.push_back(next);
        if (mHistory.size() > 16) mHistory.erase(mHistory.begin());
        mSnapshot.store(next.get(), std::memory_order_release);
    }
    int32_t mSampleRate = 48000;
    int32_t mBufferSize = 0;
};
