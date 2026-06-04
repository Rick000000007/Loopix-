#include "MidiClockEngine.h"
#include "NativeAudioEngine.h"
#include <chrono>

MidiClockEngine::MidiClockEngine(NativeAudioEngine* engine) : mEngine(engine) {
}

void MidiClockEngine::setExternalSync(bool isExternal) {
    mExternalSync = isExternal;
}

void MidiClockEngine::processClockTick() {
    if (!mExternalSync) return;
    
    // Calculate timestamp for current tick
    auto now = std::chrono::high_resolution_clock::now();
    long long nowNs = std::chrono::duration_cast<std::chrono::nanoseconds>(now.time_since_epoch()).count();
    
    // Very simplistic 24 PPQN BPM estimator
    if (mLastTickTimeNs > 0) {
        mTickCounter++;
        if (mTickCounter >= 24) {
            long long durationNs = nowNs - mLastQuarterNoteNs;
            if (durationNs > 0 && mLastQuarterNoteNs > 0) {
                double bpm = 60.0 / (durationNs / 1e9);
                // Smoothing
                double current = mEstimatedBpm.load(std::memory_order_relaxed);
                mEstimatedBpm.store(current * 0.8 + bpm * 0.2, std::memory_order_relaxed);
            }
            mLastQuarterNoteNs = nowNs;
            mTickCounter = 0;
        }
    } else {
        mLastQuarterNoteNs = nowNs;
    }
    mLastTickTimeNs = nowNs;
}

void MidiClockEngine::processClockStart() {
    if (mExternalSync) {
        mTickCounter = 0;
        mLastTickTimeNs = 0;
        mLastQuarterNoteNs = 0;
        mEngine->play(); // Trigger DAW play
    }
}

void MidiClockEngine::processClockStop() {
    if (mExternalSync) {
        mEngine->stopPlayback();
    }
}

void MidiClockEngine::processClockContinue() {
    if (mExternalSync) {
        mEngine->play();
    }
}
