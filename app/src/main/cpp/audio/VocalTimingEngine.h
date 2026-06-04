#pragma once

#include "AudioRegion.h"
#include <vector>
#include <memory>

class VocalTimingEngine {
public:
    // Detect transients (syllables/consonants) in a vocal track
    static std::vector<double> detectTransients(std::shared_ptr<AudioBuffer> buffer, double sampleRate, double bpm);
    
    // Auto-align backing vocals to a lead vocal reference via dynamic time warping (DTW)
    static void alignVocals(AudioRegion& target, const AudioRegion& reference);
};
