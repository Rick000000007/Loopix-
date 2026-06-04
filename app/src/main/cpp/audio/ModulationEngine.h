#pragma once
#include <vector>
#include <memory>
#include <cmath>
#include <atomic>

#ifndef M_PI
#define M_PI 3.14159265358979323846
#endif

// Modulation Source Types
enum class ModSourceType {
    LFO,
    Envelope,
    Macro,
    Velocity
};

class ModSource {
public:
    virtual ~ModSource() = default;
    virtual void process(int numFrames, double sampleRate, double currentBpm) = 0;
    virtual float getValue() const = 0;
};

class LfoModSource : public ModSource {
public:
    void process(int numFrames, double sampleRate, double currentBpm) override {
        // Simple Sine LFO
        double freq = mSyncToTempo ? (currentBpm / 60.0) * mRate : mRate;
        double phaseInc = (freq * 2.0 * M_PI) / sampleRate;
        
        mPhase += phaseInc * numFrames;
        while (mPhase >= 2.0 * M_PI) mPhase -= 2.0 * M_PI;
        
        mValue = static_cast<float>(sin(mPhase));
    }
    
    float getValue() const override { return mValue; }
    
    void setRate(float rate) { mRate = rate; }
    void setSync(bool sync) { mSyncToTempo = sync; }
    
private:
    float mRate = 1.0f; // Hz or Beat fraction
    bool mSyncToTempo = false;
    double mPhase = 0.0;
    float mValue = 0.0f;
};

class EnvelopeModSource : public ModSource {
public:
    void trigger() {
        mPhase = 0.0;
        mActive = true;
    }
    
    void release() {
        // Start release phase
    }
    
    void process(int numFrames, double sampleRate, double currentBpm) override {
        if (!mActive) return;
        // Simple A/D env
        double envLengthSamples = (mDecay / 1000.0) * sampleRate;
        mPhase += numFrames;
        
        if (mPhase > envLengthSamples) {
            mValue = 0.0f;
            mActive = false;
        } else {
            mValue = static_cast<float>(1.0 - (mPhase / envLengthSamples));
        }
    }
    
    float getValue() const override { return mValue; }
    
    void setDecay(float decayMs) { mDecay = decayMs; }
    
private:
    float mDecay = 500.0f;
    double mPhase = 0.0;
    float mValue = 0.0f;
    bool mActive = false;
};

struct ModRouting {
    int sourceId;
    int targetParamId; // E.g., Filter Cutoff, Pitch, etc.
    float depth;
};

class ModulationEngine {
public:
    int addLfo() {
        int id = nextId++;
        sources[id] = std::make_unique<LfoModSource>();
        return id;
    }
    
    int addEnvelope() {
        int id = nextId++;
        sources[id] = std::make_unique<EnvelopeModSource>();
        return id;
    }
    
    void addRouting(int sourceId, int targetParamId, float depth) {
        routings.push_back({sourceId, targetParamId, depth});
    }
    
    void process(int numFrames, double sampleRate, double currentBpm) {
        for (auto& pair : sources) {
            pair.second->process(numFrames, sampleRate, currentBpm);
        }
    }
    
    float getModulationOffset(int targetParamId) const {
        float offset = 0.0f;
        for (const auto& r : routings) {
            if (r.targetParamId == targetParamId) {
                auto it = sources.find(r.sourceId);
                if (it != sources.end()) {
                    offset += it->second->getValue() * r.depth;
                }
            }
        }
        return offset;
    }

private:
    int nextId = 1;
    std::unordered_map<int, std::unique_ptr<ModSource>> sources;
    std::vector<ModRouting> routings;
};
