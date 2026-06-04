#pragma once

#include "PluginInstance.h"
#include "MidiFxChain.h"
#include "SynthChain.h"
#include "PluginGraph.h"
#include <vector>
#include <memory>
#include <mutex>

class PluginRack {
public:
    PluginRack(MidiFxChain& midiFxChain, SynthChain& synthChain, PluginGraph& pluginGraph)
        : mMidiFxChain(midiFxChain), mSynthChain(synthChain), mPluginGraph(pluginGraph) {}

    void addPlugin(std::shared_ptr<PluginInstance> plugin) {
        mPlugins.push_back(plugin);
        
        switch (plugin->getType()) {
            case PluginType::Synth:
                if (auto synth = std::dynamic_pointer_cast<SynthNode>(plugin->getNode())) {
                    mSynthChain.addNode(synth);
                }
                break;
            case PluginType::Fx:
                if (auto fx = std::dynamic_pointer_cast<FxNode>(plugin->getNode())) {
                    mPluginGraph.addNode(fx);
                }
                break;
            case PluginType::MidiFx:
                if (auto midiFx = std::dynamic_pointer_cast<MidiFxNode>(plugin->getNode())) {
                    mMidiFxChain.addNode(midiFx);
                }
                break;
        }
    }

    void removePluginById(int pluginId) {
        auto it = std::find_if(mPlugins.begin(), mPlugins.end(), [pluginId](const std::shared_ptr<PluginInstance>& p) { return p->getId() == pluginId; });
        if (it != mPlugins.end()) {
            auto plugin = *it;
            switch (plugin->getType()) {
                case PluginType::Synth:
                    if (auto synth = std::dynamic_pointer_cast<SynthNode>(plugin->getNode())) {
                        mSynthChain.removeNode(synth);
                    }
                    break;
                case PluginType::Fx:
                    if (auto fx = std::dynamic_pointer_cast<FxNode>(plugin->getNode())) {
                        mPluginGraph.removeNode(fx);
                    }
                    break;
                case PluginType::MidiFx:
                    if (auto midiFx = std::dynamic_pointer_cast<MidiFxNode>(plugin->getNode())) {
                        mMidiFxChain.removeNode(midiFx);
                    }
                    break;
            }
            mPlugins.erase(it);
        }
    }

    // Set bypass state for a plugin by index/id
    void setPluginBypass(int id, bool bypassed) {
        if (id >= 0 && id < mPlugins.size()) {
            auto plugin = mPlugins[id];
            // Implement bypass correctly when supported
        }
    }

    // Move plugin inside its respective chain (reorder)
    void reorderPlugin(int id, int newIndex) {
        // Implement reordering logically across chains
    }

    PluginGraph& getPluginGraph() { return mPluginGraph; }

private:
    std::vector<std::shared_ptr<PluginInstance>> mPlugins;
    MidiFxChain& mMidiFxChain;
    SynthChain& mSynthChain;
    PluginGraph& mPluginGraph;
};
