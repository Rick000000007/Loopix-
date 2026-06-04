#pragma once
#include "MidiFxNode.h"
#include <vector>
#include <memory>
#include <mutex>
#include <atomic>

class MidiFxChain {
public:
    MidiFxChain() = default;
    
    void prepare(int32_t sampleRate, int32_t bufferSize) {
        std::lock_guard<std::mutex> lock(mMutex);
        mSampleRate = sampleRate;
        mBufferSize = bufferSize;
        for (auto& node : mNodes) {
            node->prepare(sampleRate, bufferSize);
        }
    }
    
    void processMidi(const std::vector<MidiEvent>& inputEvents, std::vector<MidiEvent>& outputEvents) {
        auto* snapshot = mSnapshot.load(std::memory_order_acquire);
        if (!snapshot || snapshot->empty()) {
            outputEvents = inputEvents;
            return;
        }
        
        std::vector<MidiEvent> tempIn = inputEvents;
        std::vector<MidiEvent> tempOut;
        
        for (auto& node : *snapshot) {
            tempOut.clear();
            node->processMidiBlock(tempIn, tempOut);
            tempIn = tempOut;
        }
        outputEvents = tempIn;
    }
    
    void addNode(std::shared_ptr<MidiFxNode> node) {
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

    void removeNode(std::shared_ptr<MidiFxNode> node) {
        std::lock_guard<std::mutex> lock(mMutex);
        auto it = std::remove(mNodes.begin(), mNodes.end(), node);
        if (it != mNodes.end()) {
            mNodes.erase(it, mNodes.end());
            updateSnapshot();
        }
    }

private:
    void updateSnapshot() {
        auto next = std::make_shared<std::vector<std::shared_ptr<MidiFxNode>>>(mNodes);
        mHistory.push_back(next);
        if (mHistory.size() > 16) mHistory.erase(mHistory.begin());
        mSnapshot.store(next.get(), std::memory_order_release);
    }
    
    std::vector<std::shared_ptr<MidiFxNode>> mNodes;
    std::atomic<std::vector<std::shared_ptr<MidiFxNode>>*> mSnapshot{nullptr};
    std::vector<std::shared_ptr<std::vector<std::shared_ptr<MidiFxNode>>>> mHistory;
    std::mutex mMutex;
    int32_t mSampleRate = 48000;
    int32_t mBufferSize = 0;
};
