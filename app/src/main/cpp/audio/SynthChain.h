#pragma once
#include "SynthNode.h"
#include <vector>
#include <memory>
#include <mutex>
#include <atomic>

class SynthChain {
public:
    SynthChain() = default;
    
    void prepare(int32_t sampleRate, int32_t bufferSize) {
        std::lock_guard<std::mutex> lock(mMutex);
        mSampleRate = sampleRate;
        mBufferSize = bufferSize;
        for (auto& node : mNodes) {
            node->prepare(sampleRate, bufferSize);
        }
    }
    
    void process(float* left, float* right, int32_t frames, DspContext& context) {
        auto* snapshot = mSnapshot.load(std::memory_order_acquire);
        if (!snapshot) return;
        for (auto& node : *snapshot) {
            node->process(left, right, frames, context);
        }
    }
    
    void processMidi(const MidiEvent& event) {
        auto* snapshot = mSnapshot.load(std::memory_order_acquire);
        if (!snapshot) return;
        for (auto& node : *snapshot) {
            node->processMidi(event);
        }
    }

    void processEvent(const AudioEvent& event) {
        auto* snapshot = mSnapshot.load(std::memory_order_acquire);
        if (!snapshot) return;
        for (auto& node : *snapshot) {
            node->processEvent(event);
        }
    }
    
    void reset() {
        auto* snapshot = mSnapshot.load(std::memory_order_acquire);
        if (!snapshot) return;
        for (auto& node : *snapshot) {
            node->reset();
        }
    }
    
    void addNode(std::shared_ptr<SynthNode> node) {
        if (!node) return;
        std::lock_guard<std::mutex> lock(mMutex);
        node->prepare(mSampleRate, mBufferSize);
        mNodes.push_back(node);
        updateSnapshot();
    }
    
    void removeNode(int index) {
        std::lock_guard<std::mutex> lock(mMutex);
        if (index >= 0 && index < mNodes.size()) {
            mNodes.erase(mNodes.begin() + index);
            updateSnapshot();
        }
    }

    void removeNode(std::shared_ptr<SynthNode> node) {
        std::lock_guard<std::mutex> lock(mMutex);
        auto it = std::remove(mNodes.begin(), mNodes.end(), node);
        if (it != mNodes.end()) {
            mNodes.erase(it, mNodes.end());
            updateSnapshot();
        }
    }

    std::vector<std::shared_ptr<SynthNode>> getNodes() {
        std::lock_guard<std::mutex> lock(mMutex);
        return mNodes;
    }

private:
    void updateSnapshot() {
        auto next = std::make_shared<std::vector<std::shared_ptr<SynthNode>>>(mNodes);
        mHistory.push_back(next);
        if (mHistory.size() > 16) mHistory.erase(mHistory.begin());
        mSnapshot.store(next.get(), std::memory_order_release);
    }
    
    std::vector<std::shared_ptr<SynthNode>> mNodes;
    std::atomic<std::vector<std::shared_ptr<SynthNode>>*> mSnapshot{nullptr};
    std::vector<std::shared_ptr<std::vector<std::shared_ptr<SynthNode>>>> mHistory;
    std::mutex mMutex;
    int32_t mSampleRate = 48000;
    int32_t mBufferSize = 0;
};
