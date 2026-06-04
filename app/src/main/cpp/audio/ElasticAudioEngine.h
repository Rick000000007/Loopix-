#pragma once

#include "AudioRegion.h"
#include <vector>

class ElasticAudioEngine {
public:
    // Process audio buffer stretching based on WarpMarkers
    // Takes input buffer from an audio region and stretches it dynamically
    // outputBeats is the amount of timeline to fill
    static void processElasticAudio(const AudioRegion& region, double currentTimelineBeat, double beatsToProcess, float* outLeft, float* outRight, int frames, double beatsPerSample);
    
private:
    // Helper to find the active warp segment
    static void getWarpSegment(const std::vector<WarpMarker>& markers, double sourceDurationBeats, double relativeTimelineBeat, double& outSourceStart, double& outSourceEnd, double& outTimelineStart, double& outTimelineEnd);
};
