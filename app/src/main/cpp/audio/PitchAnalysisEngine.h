#pragma once

#include "AudioBuffer.h"
#include "VocalNote.h"
#include <vector>
#include <memory>

class PitchAnalysisEngine {
public:
    // Analyzes a buffer and detects sequences of notes with pitch and duration
    static std::vector<VocalNote> analyzeVocalPitch(std::shared_ptr<AudioBuffer> buffer, double sampleRate, double bpm);
    
    // Estimates the fundamental frequency at a specific sample index
    static float estimateF0(const float* data, int numSamples, int sampleRate);
};
