#pragma once

#include <vector>
#include <memory>
#include <mutex>
#include <atomic>
#include "FxNode.h"
#include "PluginLatencyCompensation.h"
#include "LockFreeQueue.h"

enum class RoutingType {
    Serial,
    Parallel,
    Split,
    Merge
};

struct PluginGraphNode {
    std::shared_ptr<FxNode> fxNode;
    RoutingType routing = RoutingType::Serial;
    bool bypassed = false;
    int reportedLatency = 0;
};

// Represents a chain of plugins with modular routing support
class PluginGraph {
public:
    PluginGraph() = default;

    void prepare(int sampleRate, int bufferSize);
    
    // Process audio. Supports serial, parallel, etc based on graph topology.
    // For simplicity, we process a list of nodes, branching based on RoutingType
    void process(float* left, float* right, int frames, DspContext& context);

    // Dynamic insertion
    void addNode(std::shared_ptr<FxNode> node, RoutingType routing = RoutingType::Serial);
    void removeNode(int index);
    void removeNode(std::shared_ptr<FxNode> node);
    void reorderNode(int index, int newIndex);
    
    void setBypass(int index, bool bypass);
    
    // Latency
    void updateLatency();
    int getTotalLatency() const { return mTotalLatency.load(); }
    
    // Atomically swap the underlying vector to be DSP safe (lock-free reading in process)
    // We achieve this via shared_ptr to a vector of nodes
    std::shared_ptr<std::vector<PluginGraphNode>> getActiveNodes() const;
    std::vector<PluginGraphNode>* getActiveNodesRaw() const { return mActiveNodesRaw.load(std::memory_order_acquire); }

private:
    void commitGraph(const std::vector<PluginGraphNode>& newNodes);

    std::shared_ptr<std::vector<PluginGraphNode>> mActiveNodes;
    std::vector<std::shared_ptr<std::vector<PluginGraphNode>>> mHistory;
    std::atomic<std::vector<PluginGraphNode>*> mActiveNodesRaw{nullptr};
    std::mutex mGraphMutex;
    
    int mSampleRate = 48000;
    int mBufferSize = 512;
    
    std::atomic<int> mTotalLatency{0};
    PluginLatencyCompensation mCompensation;
    
    // For parallel routing temp buffers
    std::vector<float> mParallelLeft;
    std::vector<float> mParallelRight;
};
