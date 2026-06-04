#include "PitchCorrectionEngine.h"
#include <cmath>

void PitchCorrectionEngine::processPitchCorrection(const AudioRegion& region, double currentTimelineBeat, double beatsToProcess, float* outLeft, float* outRight, int frames, double sampleRate) {
    auto notes = region.getVocalNotes();
    if (notes.empty()) return;

    // 1. Identify which VocalNote(s) intersect with currentTimelineBeat mapping
    // 2. Calculate the required pitch shift in semitones (correctedPitchHz / originalPitchHz -> convert to semitones)
    // 3. Process the stretch/shift using a Phase Vocoder or PSOLA algorithm
    
    // Placeholder for actual DSP
    for (const auto& note : notes) {
        if (currentTimelineBeat >= region.getStartBeat() + note.startBeat && 
            currentTimelineBeat < region.getStartBeat() + note.startBeat + note.durationBeats) {
            
            float ratio = note.correctedPitchHz / (note.originalPitchHz > 0 ? note.originalPitchHz : 440.0f);
            float shiftSemitones = 12.0f * std::log2(ratio);
            
            // In a real processor, we'd apply this shift to the incoming frames.
            // OLA (Overlap-Add) or Phase Vocoder processing would happen here.
            applyPitchShift(outLeft, outRight, frames, shiftSemitones, note.formantShift);
            break;
        }
    }
}

float PitchCorrectionEngine::snapToScale(float pitchHz, MusicalScale scale, int keyRoot) {
    if (pitchHz <= 0.0f) return pitchHz;
    float midiNote = 69.0f + 12.0f * std::log2(pitchHz / 440.0f);
    int roundedNote = static_cast<int>(std::round(midiNote));
    
    // Very simplified quantization mask (e.g. C Major starting at keyRoot)
    // For Chromatic, it's just roundedNote
    
    float snappedHz = 440.0f * std::pow(2.0f, (roundedNote - 69.0f) / 12.0f);
    return snappedHz;
}

void PitchCorrectionEngine::applyPitchShift(float* left, float* right, int frames, float shiftSemitones, float formantShiftSemitones) {
    // Placeholder for DSP phase vocoder / PSOLA
    // Modifies buffer in-place
    // We would need access to a proper FormantProcessor here or inside the resampler.
}
