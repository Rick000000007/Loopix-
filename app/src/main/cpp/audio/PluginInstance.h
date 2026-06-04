#pragma once

#include "DspNode.h"
#include <memory>
#include <string>
#include <vector>

enum class PluginType {
    Synth,
    Fx,
    MidiFx
};

struct PluginState {
    std::vector<float> parameters;
    bool bypassed = false;
    std::string configData;
    // Routing data could go here
};

class PluginInstance {
public:
    PluginInstance(int id, PluginType type, std::shared_ptr<DspNode> node)
        : mId(id), mType(type), mNode(node) {}

    int getId() const { return mId; }
    PluginType getType() const { return mType; }
    std::shared_ptr<DspNode> getNode() const { return mNode; }

    void setBypass(bool bypass) { mState.bypassed = bypass; }
    bool isBypassed() const { return mState.bypassed; }

    void setActive(bool active) { mActive = active; }
    bool isActive() const { return mActive; }

    PluginState& getState() { return mState; }
    const PluginState& getState() const { return mState; }

private:
    int mId;
    PluginType mType;
    std::shared_ptr<DspNode> mNode;
    bool mActive = true;
    PluginState mState;
};
