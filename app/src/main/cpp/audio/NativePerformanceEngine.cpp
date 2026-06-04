#include "NativePerformanceEngine.h"
#include <cmath>

NativePerformanceEngine::NativePerformanceEngine(TransportEngine* transport, DspGraph* graph)
    : mTransport(transport), mGraph(graph) {
}

void NativePerformanceEngine::setQuantization(double beats) {
    mQuantization.store(beats, std::memory_order_relaxed);
}

void NativePerformanceEngine::addPerformanceMidiClip(int clipId, int trackId, double lengthBeats, std::shared_ptr<MidiClip> clip) {
    std::lock_guard<std::mutex> lock(mMutex);
    PerformanceClipData data;
    data.clipId = clipId;
    data.trackId = trackId;
    data.isAudio = false;
    data.lengthBeats = lengthBeats;
    data.isLoop = true;
    data.isPlaying = false;
    data.isQueued = false;
    data.midiClip = clip;
    mClips[clipId] = data;
}

void NativePerformanceEngine::launchClip(int trackId, int clipId) {
    std::lock_guard<std::mutex> lock(mMutex);
    double q = mQuantization.load(std::memory_order_relaxed);
    if (q <= 0.0 || !mTransport->isPlaying()) {
        // Launch immediately
        mActiveClips[trackId] = clipId;
        mQueuedClips.erase(trackId);
        if (!mTransport->isPlaying()) {
            mTransport->play();
        }
    } else {
        mQueuedClips[trackId] = clipId;
    }
}

void NativePerformanceEngine::stopTrack(int trackId) {
    std::lock_guard<std::mutex> lock(mMutex);
    double q = mQuantization.load(std::memory_order_relaxed);
    if (q <= 0.0 || !mTransport->isPlaying()) {
        mActiveClips.erase(trackId);
        mQueuedClips.erase(trackId);
    } else {
        mQueuedClips[trackId] = -1; // -1 means stop
    }
}

void NativePerformanceEngine::stopAllClips() {
    std::lock_guard<std::mutex> lock(mMutex);
    mQueuedClips.clear();
    mActiveClips.clear();
}

void NativePerformanceEngine::processQuantization(double currentBeat) {
    std::lock_guard<std::mutex> lock(mMutex);
    double q = mQuantization.load(std::memory_order_relaxed);
    if (q <= 0) return;
    
    // Check if we crossed a quantization boundary
    // Find the previous and next boundary
    double nextBound = std::ceil(mLastProcessedBeat / q) * q;
    if (nextBound == mLastProcessedBeat) nextBound += q; // if exactly on boundary, next is +q
    
    // If current beat has reached or crossed nextBound, trigger queue
    if (mLastProcessedBeat < nextBound && currentBeat >= nextBound - 0.05) { // tiny lookahead window
        // Flush queue
        for (const auto& pair : mQueuedClips) {
            if (pair.second == -1) {
                mActiveClips.erase(pair.first);
            } else {
                mActiveClips[pair.first] = pair.second;
            }
        }
        mQueuedClips.clear();
    }
    
    mLastProcessedBeat = currentBeat;
}

void NativePerformanceEngine::processEvents(double currentBeat, double beatsPerSample, int32_t frames, std::vector<MidiEvent>& outEvents) {
    if (!mTransport->isPlaying()) return;
    
    std::lock_guard<std::mutex> lock(mMutex);
    double blockEnd = currentBeat + (beatsPerSample * frames);
    
    for (const auto& pair : mActiveClips) {
        int trackId = pair.first;
        int clipId = pair.second;
        
        auto it = mClips.find(clipId);
        if (it != mClips.end()) {
            auto& clipData = it->second;
            if (!clipData.isAudio && clipData.midiClip) {
                // Determine loop boundaries
                double clipLen = clipData.lengthBeats;
                if (clipLen <= 0.0) continue;
                
                // Map current playhead to clip's local time (assuming it started at 0.0 or wraps nicely)
                // For a true session view, we track the engine's absolute beat and modulo by 'clipLen'
                double localBeatStart = std::fmod(currentBeat, clipLen);
                double localBeatEnd = localBeatStart + (blockEnd - currentBeat);
                
                // Check wrapped
                bool wraps = localBeatEnd > clipLen;
                
                for (const auto& schedEv : clipData.midiClip->getEvents()) {
                    double evStart = schedEv.startBeat; // relative to 0
                    double evEnd = schedEv.endBeat;
                    
                    auto emitOn = [&]() {
                        MidiEvent ev;
                        ev.type = MidiEventType::NoteOn;
                        ev.note = schedEv.note;
                        ev.velocity = schedEv.velocity;
                        ev.trackId = trackId;
                        outEvents.push_back(ev);
                    };
                    
                    auto emitOff = [&]() {
                        MidiEvent ev;
                        ev.type = MidiEventType::NoteOff;
                        ev.note = schedEv.note;
                        ev.velocity = 0.0f;
                        ev.trackId = trackId;
                        outEvents.push_back(ev);
                    };
                    
                    if (evStart >= localBeatStart && evStart < localBeatEnd) emitOn();
                    if (evEnd >= localBeatStart && evEnd < localBeatEnd) emitOff();
                    
                    if (wraps) {
                        double wrappedEnd = localBeatEnd - clipLen;
                        if (evStart >= 0.0 && evStart < wrappedEnd) emitOn();
                        if (evEnd >= 0.0 && evEnd < wrappedEnd) emitOff();
                    }
                }
            }
        }
    }
}

void NativePerformanceEngine::process(float* left, float* right, int32_t frames, DspContext& context) {
    // In a real scenario, this would read audio data for mActiveClips and mix them into the graph tracks.
    // For now, this hooks into the DspGraph logic to keep track of timing.
}
