#pragma once

#include "PluginGraph.h"
#include <unordered_map>
#include <string>
#include <memory>
#include <mutex>

class DspGraph;

class NativePluginRackEngine {
public:
    NativePluginRackEngine(DspGraph* graph);
    
    void addInsertFx(int trackId, std::shared_ptr<FxNode> fx, RoutingType routing = RoutingType::Serial);
    void removeInsertFx(int trackId, int fxIndex);
    void setBypass(int trackId, int fxIndex, bool bypassed);
    void reorderInsertFx(int trackId, int oldIndex, int newIndex);

    std::shared_ptr<PluginGraph> getTrackGraph(int trackId);

private:
    DspGraph* mGraph;
};


