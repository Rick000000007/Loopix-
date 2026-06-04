#pragma once
#include "DspNode.h"
#include <vector>
#include <memory>
#include "MidiEvent.h"

// MidiFxNode processes MIDI events and can emit multiple MIDI events.
class MidiFxNode : public DspNode {
public:
    virtual ~MidiFxNode() = default;
    
    // Default DSP pass-through
    void process(float* left, float* right, int32_t frames, DspContext& context) override {}
    
    // For MIDI FX, we process input MIDI events and generate output MIDI events.
    virtual void processMidiBlock(const std::vector<MidiEvent>& inputEvents, std::vector<MidiEvent>& outputEvents) = 0;
};
