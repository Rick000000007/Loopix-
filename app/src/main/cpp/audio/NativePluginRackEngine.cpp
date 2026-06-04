#include "NativePluginRackEngine.h"
#include "DspGraph.h"
#include "MixerBus.h"
#include "AudioTrack.h"

NativePluginRackEngine::NativePluginRackEngine(DspGraph* graph)
    : mGraph(graph) {
}

std::shared_ptr<PluginGraph> NativePluginRackEngine::getTrackGraph(int trackId) {
    if (mGraph) {
        if (trackId == -1 && mGraph->getMaster()) {
            return std::shared_ptr<PluginGraph>(&mGraph->getMaster()->getRack().getPluginGraph(), [](PluginGraph*){});
        }
        if (mGraph->getMixer()) {
            auto track = mGraph->getMixer()->getTrack(trackId);
            if (track) {
                return track->getPluginGraph();
            }
        }
    }
    return nullptr;
}

void NativePluginRackEngine::addInsertFx(int trackId, std::shared_ptr<FxNode> fx, RoutingType routing) {
    if (!fx) return;
    auto graph = getTrackGraph(trackId);
    if (graph) graph->addNode(fx, routing);
}

void NativePluginRackEngine::removeInsertFx(int trackId, int fxIndex) {
    auto graph = getTrackGraph(trackId);
    if (graph) graph->removeNode(fxIndex);
}

void NativePluginRackEngine::setBypass(int trackId, int fxIndex, bool bypassed) {
    auto graph = getTrackGraph(trackId);
    if (graph) graph->setBypass(fxIndex, bypassed);
}

void NativePluginRackEngine::reorderInsertFx(int trackId, int oldIndex, int newIndex) {
    auto graph = getTrackGraph(trackId);
    if (graph) graph->reorderNode(oldIndex, newIndex);
}

