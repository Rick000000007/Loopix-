#include "MidiLearnEngine.h"

void MidiLearnEngine::startLearning(const std::string& targetParamId) {
    std::lock_guard<std::mutex> lock(mMutex);
    mLearningParamId = targetParamId;
    mIsLearning = true;
}

void MidiLearnEngine::processMidiCC(int ccNumber, int value) {
    std::lock_guard<std::mutex> lock(mMutex);
    
    // Auto-map if learning
    if (mIsLearning && !mLearningParamId.empty()) {
        MidiMapping mapping;
        mapping.ccNumber = ccNumber;
        mapping.targetParamId = mLearningParamId;
        mMappings[ccNumber] = mapping;
        
        mIsLearning = false;
        mLearningParamId.clear();
    }
    
    // Execute active mappings
    auto it = mMappings.find(ccNumber);
    if (it != mMappings.end()) {
        float normalizedValue = static_cast<float>(value) / 127.0f; // 0 to 1
        float scaledValue = it->second.minValue + normalizedValue * (it->second.maxValue - it->second.minValue);
        
        if (mParamCallback) {
            mParamCallback(it->second.targetParamId, scaledValue);
        }
    }
}

bool MidiLearnEngine::isLearning() const {
    return mIsLearning;
}

void MidiLearnEngine::addMapping(int ccNumber, const std::string& targetParamId) {
    std::lock_guard<std::mutex> lock(mMutex);
    MidiMapping mapping;
    mapping.ccNumber = ccNumber;
    mapping.targetParamId = targetParamId;
    mMappings[ccNumber] = mapping;
}

void MidiLearnEngine::clearMappings() {
    std::lock_guard<std::mutex> lock(mMutex);
    mMappings.clear();
}

void MidiLearnEngine::setParameterUpdateCallback(std::function<void(const std::string&, float)> callback) {
    mParamCallback = callback;
}
