#pragma once

#include <string>
#include <map>
#include <mutex>
#include <functional>

struct MidiMapping {
    int ccNumber = -1;
    std::string targetParamId; // E.g., "track_0_volume" or "plugin_1_param_2"
    float minValue = 0.0f;
    float maxValue = 1.0f;
};

class MidiLearnEngine {
public:
    MidiLearnEngine() = default;
    
    // Begin learning for a specific parameter
    void startLearning(const std::string& targetParamId);
    
    // Called when a CC message arrives
    void processMidiCC(int ccNumber, int value);
    
    // Returns true if currently learning
    bool isLearning() const;
    
    // Execute mappings
    void addMapping(int ccNumber, const std::string& targetParamId);
    void clearMappings();
    
    // Register a callback for parameter updates (so the engine can update the graph)
    void setParameterUpdateCallback(std::function<void(const std::string&, float)> callback);

private:
    std::mutex mMutex;
    bool mIsLearning = false;
    std::string mLearningParamId;
    std::map<int, MidiMapping> mMappings; // CC Number -> Mapping
    std::function<void(const std::string&, float)> mParamCallback;
};
