#pragma once

#include <vector>
#include <unordered_map>
#include <mutex>
#include <atomic>
#include <string>
#include "TransportEngine.h"
#include "DspGraph.h"

#include "MidiClip.h"
#include "MidiEvent.h"

struct PerformanceClipData {
    int clipId;
    int trackId;
    bool isAudio;
    double lengthBeats;
    bool isLoop;
    bool isPlaying;
    bool isQueued;
    
    // For MIDI 
    std::shared_ptr<MidiClip> midiClip;
    
    // For Audio (not yet implemented)
    std::string path;
};

class NativePerformanceEngine {
public:
    NativePerformanceEngine(TransportEngine* transport, DspGraph* graph);
    
    void setQuantization(double beats);
    void addPerformanceMidiClip(int clipId, int trackId, double lengthBeats, std::shared_ptr<MidiClip> clip);
    void launchClip(int trackId, int clipId); // sets queued state
    void stopTrack(int trackId); // sets stop queued state
    void stopAllClips();
    
    // Called periodically (e.g. from AudioEngineCallback) to update scheduling based on current playhead
    void processQuantization(double currentBeat);
    
    // Generates MIDI events for active clips during this frame block
    void processEvents(double currentBeat, double beatsPerSample, int32_t frames, std::vector<MidiEvent>& outEvents);
    
    void process(float* left, float* right, int32_t frames, DspContext& context);

private:
    TransportEngine* mTransport;
    DspGraph* mGraph;
    
    std::atomic<double> mQuantization{4.0}; // 1 bar (4.0 beats)
    
    // active/queued logic
    std::mutex mMutex;
    std::unordered_map<int, PerformanceClipData> mClips; // all known clips
    
    // Track ID -> Active Clip ID (or -1 for none)
    std::unordered_map<int, int> mActiveClips;
    // Track ID -> Queued Clip ID (or -1 for STOP)
    std::unordered_map<int, int> mQueuedClips;
    
    double mLastProcessedBeat = 0.0;
};
