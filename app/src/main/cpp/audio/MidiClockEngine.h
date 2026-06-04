#pragma once

#include <atomic>
#include <mutex>
#include <functional>

// Forward decl
class NativeAudioEngine;

class MidiClockEngine {
public:
    MidiClockEngine(NativeAudioEngine* engine);
    
    // Called when external MIDI clock ticks arrive (24 PPQN)
    void processClockTick();
    void processClockStart();
    void processClockStop();
    void processClockContinue();
    
    // Mode toggles
    void setExternalSync(bool isExternal);
    bool isExternalSyncActive() const { return mExternalSync; }
    
    // Calculates BPM based on incoming clock ticks
    double getEstimatedBpm() const { return mEstimatedBpm.load(std::memory_order_relaxed); }

private:
    NativeAudioEngine* mEngine;
    bool mExternalSync = false;
    
    std::atomic<double> mEstimatedBpm{120.0};
    
    // Simple PLL or averaging for BPM estimation
    int mTickCounter = 0;
    long long mLastTickTimeNs = 0;
    long long mLastQuarterNoteNs = 0;
};
