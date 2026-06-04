#pragma once

#include "AudioRegion.h"
#include <vector>
#include <memory>
#include <mutex>
#include <deque>

// Defines a complete snapshot of regions for a single track
struct TrackEditSnapshot {
    std::vector<std::shared_ptr<AudioRegion>> regions;
};

class AudioEditHistory {
public:
    AudioEditHistory(int maxUndos = 50) : mMaxUndos(maxUndos) {}

    // Save a new snapshot (e.g. after split, merge, slip)
    void pushState(const std::vector<std::shared_ptr<AudioRegion>>& state) {
        std::lock_guard<std::mutex> lock(mMutex);
        // Copy the regions so future edits don't mutate the historical state
        TrackEditSnapshot snap;
        for (const auto& r : state) {
            auto rCopy = std::make_shared<AudioRegion>(r->getAudioBuffer(), r->getStartBeat(), r->getDurationBeats());
            rCopy->setSourceStartBeat(r->getSourceStartBeat());
            rCopy->setClipGain(r->getClipGain());
            // copy warp markers
            for (auto w : r->getWarpMarkers()) rCopy->addWarpMarker(w.sourceBeats, w.targetBeats);
            rCopy->setFadeIn(r->getFadeInLength() /* needs getter */); // We'd need to extract fade type too but simplistic for now
            snap.regions.push_back(rCopy);
        }
        
        // Clear redo stack on new action
        mRedoStack.clear();
        
        mUndoStack.push_back(snap);
        if (mUndoStack.size() > mMaxUndos) {
            mUndoStack.pop_front();
        }
    }

    bool canUndo() const { return !mUndoStack.empty(); }
    bool canRedo() const { return !mRedoStack.empty(); }

    bool undo(std::vector<std::shared_ptr<AudioRegion>>& outCurrentState) {
        std::lock_guard<std::mutex> lock(mMutex);
        if (mUndoStack.empty()) return false;
        
        TrackEditSnapshot current;
        current.regions = outCurrentState; // push current to redo
        mRedoStack.push_back(current);

        auto prev = mUndoStack.back();
        mUndoStack.pop_back();
        
        outCurrentState = prev.regions;
        return true;
    }

    bool redo(std::vector<std::shared_ptr<AudioRegion>>& outCurrentState) {
        std::lock_guard<std::mutex> lock(mMutex);
        if (mRedoStack.empty()) return false;
        
        TrackEditSnapshot current;
        current.regions = outCurrentState;
        mUndoStack.push_back(current);
        
        auto next = mRedoStack.back();
        mRedoStack.pop_back();
        
        outCurrentState = next.regions;
        return true;
    }

private:
    std::mutex mMutex;
    int mMaxUndos;
    std::deque<TrackEditSnapshot> mUndoStack;
    std::deque<TrackEditSnapshot> mRedoStack;
};
