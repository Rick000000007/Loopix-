#pragma once

#include "DspContext.h"
#include "MidiEvent.h"
#include "RealtimeEventQueue.h"
#include <atomic>

// Thread-safe parameter wrapper for DSP use
struct AtomicParameter {
    std::atomic<float> value{0.0f};
    void set(float v) { value.store(v, std::memory_order_relaxed); }
    float get() const { return value.load(std::memory_order_relaxed); }
};

class DspNode {
public:
    virtual ~DspNode() = default;

    virtual void process(
        float* left,
        float* right,
        int32_t frames,
        DspContext& context
    ) = 0;
    
    virtual void prepare(int32_t sampleRate, int32_t bufferSize) {}
    virtual void processMidi(const MidiEvent& event) {}
    virtual void processEvent(const AudioEvent& event) {}
    virtual void reset() {}
};

