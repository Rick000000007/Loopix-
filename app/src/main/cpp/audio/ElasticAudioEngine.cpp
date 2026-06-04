#include "ElasticAudioEngine.h"
#include "TimeStretchEngine.h"

// Helper to determine the effective source region given warp markers
void ElasticAudioEngine::getWarpSegment(const std::vector<WarpMarker>& markers, double sourceDurationBeats, double relativeTimelineBeat, double& outSourceStart, double& outSourceEnd, double& outTimelineStart, double& outTimelineEnd) {
    if (markers.empty()) {
        outSourceStart = 0.0;
        outSourceEnd = sourceDurationBeats;
        outTimelineStart = 0.0;
        outTimelineEnd = sourceDurationBeats;
        return;
    }
    
    // Find the markers that bracket the relative timeline beat
    WarpMarker left = {0.0, 0.0};
    WarpMarker right = {sourceDurationBeats, sourceDurationBeats};
    
    // In a real app we'd sort and bound properly, for now simple traversal
    for (const auto& m : markers) {
        if (m.targetBeats <= relativeTimelineBeat && m.targetBeats > left.targetBeats) {
            left = m;
        }
    }
    for (const auto& m : markers) {
        if (m.targetBeats > relativeTimelineBeat && m.targetBeats < right.targetBeats) {
            right = m;
        }
    }

    outSourceStart = left.sourceBeats;
    outSourceEnd = right.sourceBeats;
    outTimelineStart = left.targetBeats;
    outTimelineEnd = right.targetBeats;
}

// Pseudo-realtime elastic audio. Real implementation needs a persistent OLA processing state per region.
// This is a simplified linear interpolation for the stretch ratio derived from Warp Markers.
void ElasticAudioEngine::processElasticAudio(const AudioRegion& region, double currentTimelineBeat, double beatsToProcess, float* outLeft, float* outRight, int frames, double beatsPerSample) {
    if (!region.getAudioBuffer() || region.getAudioBuffer()->getNumFrames() == 0) return;
    
    auto markers = region.getWarpMarkers();
    
    // For each sample, we must find the source position
    float* srcL = region.getAudioBuffer()->getWritePointer(0);
    float* srcR = region.getAudioBuffer()->getWritePointer(1 % region.getAudioBuffer()->getNumChannels());
    int srcFrames = region.getAudioBuffer()->getNumFrames();
    double bufBeats = region.getDurationBeats(); // Assuming buffer length maps to region length for simplicty
    
    double relTimelineBase = currentTimelineBeat - region.getStartBeat();
    
    for (int i = 0; i < frames; ++i) {
        double relativeBeat = relTimelineBase + (i * beatsPerSample);
        
        double sStart, sEnd, tStart, tEnd;
        getWarpSegment(markers, bufBeats, relativeBeat, sStart, sEnd, tStart, tEnd);
        
        double stretchRatio = (sEnd - sStart) / (tEnd - tStart);
        double sourceBeat = sStart + (relativeBeat - tStart) * stretchRatio;
        
        // Add slip edit offset
        sourceBeat += region.getSourceStartBeat();
        
        // Convert source beat to sample index
        double normalizedPos = sourceBeat / bufBeats; // assumes bufBeats > 0 and represents the full buffer
        double samplePos = normalizedPos * srcFrames;
        
        int p0 = static_cast<int>(samplePos);
        int p1 = std::min(p0 + 1, srcFrames - 1);
        float frac = samplePos - p0;
        
        float vL = 0.0f, vR = 0.0f;
        if (p0 >= 0 && p0 < srcFrames) {
            vL = srcL[p0] + frac * (srcL[p1] - srcL[p0]);
            vR = srcR[p0] + frac * (srcR[p1] - srcR[p0]);
        }
        
        float gain = region.getGainAt(relativeBeat);
        
        outLeft[i] += vL * gain;
        outRight[i] += vR * gain;
    }
}
