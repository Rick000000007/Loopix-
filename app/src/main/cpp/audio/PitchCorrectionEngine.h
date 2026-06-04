#pragma once

#include "AudioRegion.h"
#include <vector>

enum class MusicalScale {
    Chromatic,
    Major,
    Minor,
    HarmonicMinor,
    PentatonicMajor,
    PentatonicMinor
};

class PitchCorrectionEngine {
public:
    PitchCorrectionEngine() = default;

    // Retunes an audio block dynamically based on the region's VocalNotes
    static void processPitchCorrection(const AudioRegion& region, double currentTimelineBeat, double beatsToProcess, float* outLeft, float* outRight, int frames, double sampleRate);
    
    // Helper to snap a frequency to the nearest note in a scale
    static float snapToScale(float pitchHz, MusicalScale scale, int keyRoot);
    
    // Helper to apply pitch shift to a buffer
    static void applyPitchShift(float* left, float* right, int frames, float shiftSemitones, float formantShiftSemitones = 0.0f);
};
