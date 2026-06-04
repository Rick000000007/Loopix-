#include "MixerBus.h"
#include <string.h>
#include <algorithm>

void MixerBus::prepare(int32_t sampleRate, int32_t bufferSize) {
    int32_t allocSize = std::max(bufferSize, 8192);
    mMixLeft.resize(allocSize, 0.0f);
    mMixRight.resize(allocSize, 0.0f);
    mSendScratchL.resize(allocSize, 0.0f);
    mSendScratchR.resize(allocSize, 0.0f);
    for (auto track : mTracks) {
        track->prepare(sampleRate, bufferSize);
    }
}

void MixerBus::process(float* left, float* right, int32_t frames, DspContext& context) {
    auto* snapshot = mTracksSnapshot.load(std::memory_order_acquire);
    if (!snapshot) return;

    memset(left, 0, frames * sizeof(float));
    memset(right, 0, frames * sizeof(float));
    
    bool hasSignal = false;
    float dbgL = 0.0f;

    // Clear all sidechains and mix inputs
    for (auto track : *snapshot) {
        track->clearMixInput(frames);
        track->clearSidechainInput(frames);
    }

    // Sort tracks by type without allocation
    mSortedCount = 0;
    for (auto track : *snapshot) {
        if (mSortedCount < 256) {
            mSortedTracksArray[mSortedCount++] = track;
        }
    }
    std::sort(mSortedTracksArray, mSortedTracksArray + mSortedCount, [](AudioTrack* a, AudioTrack* b) {
        return (int)a->getTrackType() < (int)b->getTrackType();
    });

    for (int i = 0; i < mSortedCount; ++i) {
        auto track = mSortedTracksArray[i];
        memset(mMixLeft.data(), 0, frames * sizeof(float));
        memset(mMixRight.data(), 0, frames * sizeof(float));
        
        track->process(mMixLeft.data(), mMixRight.data(), frames, context);
        
        // Process Sends
        {
            auto* sendsSnapshot = track->getSendsSnapshot();
            if (sendsSnapshot) {
                for (const auto& send : *sendsSnapshot) {
                    AudioTrack* targetBus = getTrack(send.targetTrackId);
                    if (targetBus) {
                        float lvl = send.sendLevel;
                        bool preFader = send.preFader;
                        bool isSidechain = send.isSidechain;
                        
                        const float* __restrict srcL = preFader ? track->getPreFaderLeft() : track->getPostFaderLeft();
                        const float* __restrict srcR = preFader ? track->getPreFaderRight() : track->getPostFaderRight();
                        float* __restrict sendOutL = mSendScratchL.data();
                        float* __restrict sendOutR = mSendScratchR.data();
                        
                        #pragma clang loop vectorize(enable) interleave(enable)
                        for (int i = 0; i < frames; ++i) {
                            sendOutL[i] = srcL[i] * lvl;
                            sendOutR[i] = srcR[i] * lvl;
                        }
                        if (isSidechain) {
                            targetBus->addSidechainInput(mSendScratchL.data(), mSendScratchR.data(), frames);
                        } else {
                            targetBus->addMixInput(mSendScratchL.data(), mSendScratchR.data(), frames);
                        }
                    }
                }
            }
        }
        
        // Process Direct Output (Master or Group)
        int targetId = track->getOutputTarget();
        if (targetId == -1) {
            // Master
            float* __restrict outL = left;
            float* __restrict outR = right;
            const float* __restrict mixL = mMixLeft.data();
            const float* __restrict mixR = mMixRight.data();
            #pragma clang loop vectorize(enable) interleave(enable)
            for (int i = 0; i < frames; ++i) {
                outL[i] += mixL[i];
                outR[i] += mixR[i];
            }
        } else {
            // Group Bus / Aux
            AudioTrack* targetBus = getTrack(targetId);
            if (targetBus) {
                targetBus->addMixInput(mMixLeft.data(), mMixRight.data(), frames);
            } else {
                // Fallback to master
                float* __restrict outL = left;
                float* __restrict outR = right;
                const float* __restrict mixL = mMixLeft.data();
                const float* __restrict mixR = mMixRight.data();
                #pragma clang loop vectorize(enable) interleave(enable)
                for (int i = 0; i < frames; ++i) {
                    outL[i] += mixL[i];
                    outR[i] += mixR[i];
                }
            }
        }
    }
}

void MixerBus::updateSnapshot() {
    auto next = std::make_shared<std::vector<AudioTrack*>>(mTracks);
    mHistory.push_back(next);
    if (mHistory.size() > 16) mHistory.erase(mHistory.begin());
    mTracksSnapshot.store(next.get(), std::memory_order_release);
}

void MixerBus::addTrack(AudioTrack* track) {
    mTracks.push_back(track);
    updateSnapshot();
}

AudioTrack* MixerBus::removeTrack(int trackId) {
    for (auto it = mTracks.begin(); it != mTracks.end(); ++it) {
        if ((*it)->getId() == trackId) {
            AudioTrack* track = *it;
            mTracks.erase(it);
            updateSnapshot();
            return track;
        }
    }
    return nullptr;
}

AudioTrack* MixerBus::getTrack(int trackId) {
    auto* snapshot = mTracksSnapshot.load(std::memory_order_acquire);
    if (!snapshot) return nullptr;
    for (auto track : *snapshot) {
        if (track->getId() == trackId) return track;
    }
    return nullptr;
}

std::vector<AudioTrack*> MixerBus::getTracksCopy() const {
    auto* snapshot = mTracksSnapshot.load(std::memory_order_acquire);
    if (snapshot) return *snapshot;
    return {};
}

void MixerBus::fillTrackLevels(std::vector<float>& levels) const {
    auto* snapshot = mTracksSnapshot.load(std::memory_order_acquire);
    if (!snapshot) return;
    for (auto* track : *snapshot) {
        if (track) {
            levels.push_back(static_cast<float>(track->getId()));
            levels.push_back(track->mPeakL.load(std::memory_order_relaxed));
            levels.push_back(track->mPeakR.load(std::memory_order_relaxed));
        }
    }
}
