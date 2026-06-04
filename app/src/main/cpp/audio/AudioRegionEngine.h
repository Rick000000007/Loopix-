#pragma once

#include "AudioRegion.h"
#include <vector>
#include <memory>
#include <mutex>
#include <string>
#include <atomic>

// Manages all AudioRegions on a single track or global timeline
class AudioRegionEngine {
public:
    AudioRegionEngine() = default;

    void addRegion(std::shared_ptr<AudioRegion> region);
    void removeRegion(int index);
    void clearRegions();

    // Splitting a region into two at a specific beat
    bool splitRegion(int index, double splitBeat);

    // Merge adjacent regions. Returns true if successful
    bool mergeRegions(int index1, int index2);

    // Get a realtime-safe snapshot of regions
    std::vector<std::shared_ptr<AudioRegion>> getRegionsSnapshot() const;
    void setRegionsSnapshot(const std::vector<std::shared_ptr<AudioRegion>>& regions);

    // Crossfades
    void applyCrossfade(int leftRegionIndex, int rightRegionIndex, double overlapBeats, FadeType fadeType = FadeType::EqualPower);

    // Render audio based on timeline position
    void process(float* left, float* right, int32_t frames, const struct DspContext& context);

private:
    void updateSnapshot();
    mutable std::mutex mMutex;
    std::vector<std::shared_ptr<AudioRegion>> mRegions;
    std::atomic<std::vector<std::shared_ptr<AudioRegion>>*> mSnapshot{nullptr};
    std::vector<std::shared_ptr<std::vector<std::shared_ptr<AudioRegion>>>> mHistory;
};
