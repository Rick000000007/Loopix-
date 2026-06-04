#include "PluginGraph.h"

void PluginGraph::prepare(int sampleRate, int bufferSize) {
    mSampleRate = sampleRate;
    mBufferSize = bufferSize;
    
    mParallelLeft.resize(bufferSize, 0.0f);
    mParallelRight.resize(bufferSize, 0.0f);
    mCompensation.prepare(sampleRate, sampleRate); // up to 1 sec latency comp
    
    if (!mActiveNodes) {
        mActiveNodes = std::make_shared<std::vector<PluginGraphNode>>();
        mActiveNodesRaw.store(mActiveNodes.get(), std::memory_order_release);
    }
    
    auto nodes = getActiveNodes();
    for (auto& n : *nodes) {
        if (n.fxNode) n.fxNode->prepare(sampleRate, bufferSize);
    }
}

std::shared_ptr<std::vector<PluginGraphNode>> PluginGraph::getActiveNodes() const {
    return std::atomic_load(&mActiveNodes);
}

void PluginGraph::commitGraph(const std::vector<PluginGraphNode>& newNodes) {
    auto nextNodes = std::make_shared<std::vector<PluginGraphNode>>(newNodes);
    mHistory.push_back(nextNodes);
    if (mHistory.size() > 16) mHistory.erase(mHistory.begin()); // Keep at most 16
    std::atomic_store(&mActiveNodes, nextNodes);
    mActiveNodesRaw.store(nextNodes.get(), std::memory_order_release);
    updateLatency();
}

void PluginGraph::addNode(std::shared_ptr<FxNode> node, RoutingType routing) {
    if (!node) return;
    node->prepare(mSampleRate, mBufferSize);
    
    std::lock_guard<std::mutex> lock(mGraphMutex);
    auto current = getActiveNodes();
    std::vector<PluginGraphNode> next = current ? *current : std::vector<PluginGraphNode>();
    
    PluginGraphNode pgn;
    pgn.fxNode = node;
    pgn.routing = routing;
    pgn.bypassed = false;
    // pgn.reportedLatency = node->getLatency(); // if FxNode had getLatency()
    
    next.push_back(pgn);
    commitGraph(next);
}

void PluginGraph::removeNode(int index) {
    std::lock_guard<std::mutex> lock(mGraphMutex);
    auto current = getActiveNodes();
    if (!current) return;
    std::vector<PluginGraphNode> next = *current;
    
    if (index >= 0 && index < next.size()) {
        next.erase(next.begin() + index);
        commitGraph(next);
    }
}

void PluginGraph::removeNode(std::shared_ptr<FxNode> node) {
    std::lock_guard<std::mutex> lock(mGraphMutex);
    auto current = getActiveNodes();
    if (!current) return;
    std::vector<PluginGraphNode> next = *current;
    
    auto it = std::remove_if(next.begin(), next.end(), [&](const PluginGraphNode& pgn) {
        return pgn.fxNode == node;
    });
    
    if (it != next.end()) {
        next.erase(it, next.end());
        commitGraph(next);
    }
}

void PluginGraph::reorderNode(int index, int newIndex) {
    std::lock_guard<std::mutex> lock(mGraphMutex);
    auto current = getActiveNodes();
    if (!current) return;
    std::vector<PluginGraphNode> next = *current;
    
    if (index >= 0 && index < next.size() && newIndex >= 0 && newIndex <= next.size()) {
        auto node = next[index];
        next.erase(next.begin() + index);
        if (newIndex > index) newIndex--;
        next.insert(next.begin() + newIndex, node);
        commitGraph(next);
    }
}

void PluginGraph::setBypass(int index, bool bypass) {
    std::lock_guard<std::mutex> lock(mGraphMutex);
    auto current = getActiveNodes();
    if (!current) return;
    std::vector<PluginGraphNode> next = *current;
    
    if (index >= 0 && index < next.size()) {
        next[index].bypassed = bypass;
        commitGraph(next);
    }
}

void PluginGraph::updateLatency() {
    auto nodes = getActiveNodes();
    int total = 0;
    if (nodes) {
        for (const auto& n : *nodes) {
            if (!n.bypassed) {
                total += n.reportedLatency;
            }
        }
    }
    mTotalLatency.store(total);
    mCompensation.setLatency(total); // Simplistic local comp
}

void PluginGraph::process(float* left, float* right, int frames, DspContext& context) {
    auto* nodes = getActiveNodesRaw();
    if (!nodes || nodes->empty()) return;
    
    bool inParallel = false;
    
    for (const auto& node : *nodes) {
        if (!node.fxNode || node.bypassed) {
            // Apply delay compensation for this bypassed node's latency if we wanted to be perfectly phase aligned
            continue;
        }

        auto preProcessTap = [&](float* l, float* r) {
            if (node.fxNode->mInputAnalyzer) {
                for(int i=0; i<frames; i++) {
                    node.fxNode->mInputAnalyzer->process(l[i], r[i]);
                }
            }
        };

        auto postProcessTap = [&](float* l, float* r) {
            if (node.fxNode->mOutputAnalyzer) {
                for(int i=0; i<frames; i++) {
                    node.fxNode->mOutputAnalyzer->process(l[i], r[i]);
                }
            }
        };

        if (node.routing == RoutingType::Serial) {
            preProcessTap(left, right);
            node.fxNode->process(left, right, frames, context);
            postProcessTap(left, right);
        } else if (node.routing == RoutingType::Split) {
            inParallel = true;
            // copy current signal to parallel bus
            std::copy(left, left + frames, mParallelLeft.begin());
            std::copy(right, right + frames, mParallelRight.begin());
            // run node on the main branch
            preProcessTap(left, right);
            node.fxNode->process(left, right, frames, context);
            postProcessTap(left, right);
        } else if (node.routing == RoutingType::Parallel) {
            if (inParallel) {
                // process on parallel bus
                preProcessTap(mParallelLeft.data(), mParallelRight.data());
                node.fxNode->process(mParallelLeft.data(), mParallelRight.data(), frames, context);
                postProcessTap(mParallelLeft.data(), mParallelRight.data());
            } else {
                // Error in routing, treat as serial
                preProcessTap(left, right);
                node.fxNode->process(left, right, frames, context);
                postProcessTap(left, right);
            }
        } else if (node.routing == RoutingType::Merge) {
            if (inParallel) {
                // Add parallel back to main
                for (int i = 0; i < frames; ++i) {
                    left[i] += mParallelLeft[i];
                    right[i] += mParallelRight[i];
                }
                inParallel = false;
            }
            preProcessTap(left, right);
            node.fxNode->process(left, right, frames, context);
            postProcessTap(left, right);
        }
    }
}
