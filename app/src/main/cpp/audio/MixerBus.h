#pragma once

#include "DspNode.h"
#include "AudioTrack.h"
#include <vector>
#include <atomic>
#include <memory>

class MixerBus : public DspNode {
public:
    void prepare(int32_t sampleRate, int32_t bufferSize) override;
    void process(float* left, float* right, int32_t frames, DspContext& context) override;
    
    void addTrack(AudioTrack* track);
    AudioTrack* removeTrack(int trackId);
    AudioTrack* getTrack(int trackId);
    
    std::vector<AudioTrack*> getTracksCopy() const;
    void fillTrackLevels(std::vector<float>& levels) const;

private:
    void updateSnapshot();
    
    std::vector<AudioTrack*> mTracks; // Manager Thread only
    AudioTrack* mSortedTracksArray[256];
    int mSortedCount = 0;
    
    std::atomic<std::vector<AudioTrack*>*> mTracksSnapshot{nullptr};
    std::vector<std::shared_ptr<std::vector<AudioTrack*>>> mHistory;
    std::vector<float> mMixLeft;
    std::vector<float> mMixRight;
    std::vector<float> mSendScratchL;
    std::vector<float> mSendScratchR;
};
